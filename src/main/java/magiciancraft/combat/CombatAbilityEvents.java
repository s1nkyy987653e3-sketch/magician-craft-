package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.mana.ManaManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillTiers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side engagement rules, mana-gated combat upgrades, and magic abilities. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class CombatAbilityEvents {
    private static final int MAX_TIER = CombatProcChances.MAX_TIER;
    private static final float[] FIST_BONUS = {0.0F, 3.0F, 6.0F, 9.0F, 12.0F, 15.0F};
    private static final int[] LEVITATION_DURATION = {0, 1, 3, 5, 7, 10};
    private static final float[] LEVITATION_DAMAGE = {0.0F, 1.0F, 3.0F, 5.0F, 7.0F, 10.0F};

    /* Ability damage must pass through the invulnerability checks without recursing. */
    private static final Set<UUID> PROCESSING = ConcurrentHashMap.newKeySet();

    private CombatAbilityEvents() {
    }

    /** Prevents a new player attack from starting while the target is in an ability. */
    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (!event.isCanceled() && event.getTarget() instanceof LivingEntity target
                && CombatEngagementManager.isInAbility(target)) {
            event.setCanceled(true);
        }
    }

    /** Covers direct damage calls which do not pass through AttackEntityEvent. */
    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void livingAttack(LivingAttackEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof Player player)
                || isProcessing(player)) {
            return;
        }
        if (CombatEngagementManager.isInAbility(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Best-effort collision prevention through the Forge knockback hook. */
    @SubscribeEvent
    public static void livingKnockBack(LivingKnockBackEvent event) {
        if (CombatEngagementManager.isInAbility(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void livingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (event.isCanceled() || !target.isAlive()
                || !(event.getSource().getEntity() instanceof Player player) || isProcessing(player)) {
            return;
        }
        if (CombatEngagementManager.isInAbility(target)) {
            event.setCanceled(true);
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !isMeleeHit(event, serverPlayer)) {
            return;
        }
        handleMeleeHit(event, serverPlayer, target);
    }

    private static void handleMeleeHit(LivingHurtEvent event, ServerPlayer player, LivingEntity target) {
        CombatEngagementManager.State state = CombatEngagementManager.getState(target);
        if (state == CombatEngagementManager.State.IN_ABILITY) {
            event.setCanceled(true);
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        PROCESSING.add(player.getUUID());
        try {
            if (state == CombatEngagementManager.State.NEUTRAL) {
                if (data != null && data.isManaActive() && data.getCurrentMana() > 0.0F
                        && tryRollAbility(player, target, data)) {
                    // The magic replaces the regular hit and starts the invulnerability window.
                    event.setCanceled(true);
                    return;
                }
                if (!CombatEngagementManager.lockMelee(target)
                        && CombatEngagementManager.isInAbility(target)) {
                    event.setCanceled(true);
                    return;
                }
            }

            // Fist mastery is a passive melee enhancement, not one of the three proc abilities.
            if (data != null && data.isManaActive()) {
                applyFistBonus(event, player, data);
            }
        } finally {
            PROCESSING.remove(player.getUUID());
        }
    }

    private static boolean isMeleeHit(LivingHurtEvent event, ServerPlayer player) {
        DamageSource source = event.getSource();
        return source.getDirectEntity() == player || source.is(DamageTypes.PLAYER_ATTACK);
    }

    private static boolean tryRollAbility(ServerPlayer player, LivingEntity target, SkillData data) {
        int levitationTier = SkillTiers.highestTier(data, "combat_levitation", MAX_TIER);
        int slamTier = SkillTiers.highestTier(data, "combat_slam", MAX_TIER);
        int incinerationTier = SkillTiers.highestTier(data, "combat_incineration", MAX_TIER);
        EnumSet<CombatAbilityCycle.Ability> eligible = EnumSet.noneOf(CombatAbilityCycle.Ability.class);
        if (levitationTier > 0 && !SuspensionManager.isBlacklisted(target)) {
            eligible.add(CombatAbilityCycle.Ability.LEVITATION);
        }
        if (slamTier > 0) {
            eligible.add(CombatAbilityCycle.Ability.SLAM);
        }
        if (incinerationTier > 0) {
            eligible.add(CombatAbilityCycle.Ability.INCINERATION);
        }

        CombatAbilityCycle.Ability selected = CombatAbilityCycle.select(data.getCritCycle(), eligible);
        if (selected == null) {
            return false;
        }
        int tier = switch (selected) {
            case LEVITATION -> levitationTier;
            case SLAM -> slamTier;
            case INCINERATION -> incinerationTier;
        };
        float chance = CombatProcChances.chance(selected, tier);
        if (chance <= 0.0F || player.getRandom().nextFloat() >= chance) {
            return false;
        }
        return triggerAbility(player, target, data, selected, tier);
    }

    private static boolean triggerAbility(ServerPlayer player, LivingEntity target, SkillData data,
                                          CombatAbilityCycle.Ability selected, int tier) {
        int durationTicks = switch (selected) {
            case LEVITATION -> LEVITATION_DURATION[tier] * 20;
            case SLAM, INCINERATION -> 1;
        };
        if (!CombatEngagementManager.beginAbility(target, player.getUUID(), durationTicks)) {
            return false;
        }

        boolean applied = switch (selected) {
            case LEVITATION -> tryLevitation(player, target, data, tier);
            case SLAM -> trySlam(player, target, data, tier);
            case INCINERATION -> tryIncineration(player, target, data, tier);
        };
        if (!applied) {
            CombatEngagementManager.failAbility(target, player.getUUID());
            return false;
        }
        data.setCritCycle(CombatAbilityCycle.next(selected));
        return true;
    }

    private static void applyFistBonus(LivingHurtEvent event, ServerPlayer player, SkillData data) {
        if (!player.getMainHandItem().isEmpty() || event.getAmount() <= 0.0F) {
            return;
        }
        int tier = SkillTiers.highestTier(data, "combat_fist", MAX_TIER);
        if (tier <= 0 || !ManaManager.tryConsume(player, data, 2.0F)) {
            return;
        }
        // The bonus itself is capped at 15 HP (7.5 hearts) at tier five.
        event.setAmount(event.getAmount() + FIST_BONUS[tier]);
    }

    private static boolean tryLevitation(ServerPlayer player, LivingEntity target,
                                         SkillData data, int tier) {
        if (tier <= 0 || SuspensionManager.isBlacklisted(target)
                || !(target.level() instanceof ServerLevel)) {
            return false;
        }
        float cost = 6.0F + tier * 2.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }
        return SuspensionManager.apply(player, target, LEVITATION_DURATION[tier], LEVITATION_DAMAGE[tier]);
    }

    private static boolean trySlam(ServerPlayer player, LivingEntity target,
                                   SkillData data, int tier) {
        if (tier <= 0 || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        float cost = 8.0F + tier * 2.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }

        boolean originalNoGravity = target.isNoGravity();
        target.teleportTo(target.getX(), target.getY() + 1.0D, target.getZ());
        target.setNoGravity(false);
        target.setDeltaMovement(new Vec3(0.0D, 1.0D, 0.0D));
        target.fallDistance = 0.0F;
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 0.5D, target.getZ(),
                18, 0.35D, 0.35D, 0.35D, 0.08D);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.8F, 1.2F);
        DamageSource source = level.damageSources().playerAttack(player);
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        try {
            target.setDeltaMovement(new Vec3(0.0D, -1.5D, 0.0D));
            runWithoutProcs(player, () -> target.hurt(source, fatalDamage));
            if (target.isAlive()) {
                target.kill();
            }
        } finally {
            target.setNoGravity(originalNoGravity);
        }
        return true;
    }

    private static boolean tryIncineration(ServerPlayer player, LivingEntity target,
                                           SkillData data, int tier) {
        if (tier <= 0 || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        float cost = 12.0F + tier * 4.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }

        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.5D;
        double z = target.getZ();
        level.sendParticles(ParticleTypes.LAVA, x, y, z, 24, 0.35D, 0.5D, 0.35D, 0.05D);
        level.sendParticles(ParticleTypes.FLAME, x, y, z, 30, 0.35D, 0.5D, 0.35D, 0.08D);
        level.sendParticles(ParticleTypes.SMOKE, x, y, z, 20, 0.35D, 0.5D, 0.35D, 0.03D);
        level.playSound(null, target.blockPosition(), SoundEvents.LAVA_EXTINGUISH,
                SoundSource.HOSTILE, 1.0F, 0.8F);
        level.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 0.8F, 0.7F);
        DamageSource source = level.damageSources().onFire();
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        runWithoutProcs(player, () -> target.hurt(source, fatalDamage));
        if (target.isAlive()) {
            target.kill();
        }
        return true;
    }

    public static boolean isProcessing(Player player) {
        return player != null && PROCESSING.contains(player.getUUID());
    }

    /** Runs ability damage without recursively starting another ability proc. */
    public static void runWithoutProcs(ServerPlayer player, Runnable action) {
        boolean alreadyProcessing = isProcessing(player);
        PROCESSING.add(player.getUUID());
        try {
            action.run();
        } finally {
            if (!alreadyProcessing) {
                PROCESSING.remove(player.getUUID());
            }
        }
    }
}
