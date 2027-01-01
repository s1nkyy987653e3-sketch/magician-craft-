package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.mana.ManaManager;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
    private static final float[] FIST_BONUS = {0.0F, 3.0F, 6.0F, 9.0F, 15.0F};
    private static final int[] LEVITATION_DURATION = {0, 1, 3, 5, 10};
    private static final float[] LEVITATION_DAMAGE = {0.0F, 1.0F, 3.0F, 5.0F, 10.0F};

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
                        && tryRollAbility(player, target, data, event.getAmount())) {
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

    private static boolean tryRollAbility(ServerPlayer player, LivingEntity target, SkillData data,
                                          float triggeringDamage) {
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
        return triggerAbility(player, target, data, selected, tier, triggeringDamage);
    }

    private static boolean triggerAbility(ServerPlayer player, LivingEntity target, SkillData data,
                                          CombatAbilityCycle.Ability selected, int tier,
                                          float triggeringDamage) {
        int durationTicks = switch (selected) {
            case LEVITATION -> LEVITATION_DURATION[tier] * 20;
            case SLAM -> SlamManager.DURATION_TICKS;
            case INCINERATION -> 1;
        };
        if (!CombatEngagementManager.beginAbility(target, player.getUUID(), durationTicks)) {
            return false;
        }

        boolean applied = switch (selected) {
            case LEVITATION -> tryLevitation(player, target, data, tier);
            case SLAM -> trySlam(player, target, data, tier, triggeringDamage);
            case INCINERATION -> tryIncineration(player, target, data, tier, triggeringDamage);
        };
        if (!applied) {
            CombatEngagementManager.failAbility(target, player.getUUID());
            return false;
        }
        if (BossProtection.isBoss(target)
                && selected == CombatAbilityCycle.Ability.INCINERATION) {
            // A surviving boss must not remain inside the normal ability
            // invulnerability window after its critical replacement hit.
            if (target.isAlive() && !target.isRemoved()) {
                CombatEngagementManager.endAbility(target, player.getUUID());
            } else {
                CombatEngagementManager.clear(target);
            }
        }
        data.setCritCycle(CombatAbilityCycle.next(selected));
        notifyProc(player, selected);
        return true;
    }

    private static void notifyProc(ServerPlayer player, CombatAbilityCycle.Ability selected) {
        switch (selected) {
            case LEVITATION -> player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.proc_levitation").withStyle(ChatFormatting.AQUA), true);
            case SLAM -> player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.proc_slam").withStyle(ChatFormatting.GOLD), true);
            case INCINERATION -> player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.proc_incineration")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
        }
    }

    private static void applyFistBonus(LivingHurtEvent event, ServerPlayer player, SkillData data) {
        if (!player.getMainHandItem().isEmpty() || event.getAmount() <= 0.0F) {
            return;
        }
        int tier = SkillTiers.highestTier(data, "combat_fist", MAX_TIER);
        if (tier <= 0 || !ManaManager.tryConsume(player, data, 2.0F)) {
            return;
        }
        // The bonus itself is capped at 15 HP (7.5 hearts) at tier four.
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
                                   SkillData data, int tier, float triggeringDamage) {
        if (tier <= 0 || !(target.level() instanceof ServerLevel)) {
            return false;
        }
        float cost = 8.0F + tier * 2.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }
        return SlamManager.apply(player, target, triggeringDamage);
    }

    private static boolean tryIncineration(ServerPlayer player, LivingEntity target,
                                           SkillData data, int tier, float triggeringDamage) {
        if (tier <= 0 || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        float cost = 12.0F + tier * 4.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }

        CombatVisuals.incineration(player, target);
        if (BossProtection.isBoss(target)) {
            return BossProtection.applyCritical(player, target,
                    level.damageSources().playerAttack(player), triggeringDamage);
        }
        // Keep the fire damage type but attribute the causing entity to the
        // caster; a null direct entity keeps this from being treated as melee.
        DamageSource source = new DamageSource(level.damageSources().onFire().typeHolder(), player);
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        runWithoutProcs(player, () -> target.hurt(source, fatalDamage));
        if (target.isAlive()) {
            target.kill();
        }
        return true;
    }

    /** Direct, target-based activation used by the Combat radial wheel. */
    public static boolean activateRadial(ServerPlayer player, SkillData data, RadialAbility ability) {
        if (player == null || data == null || ability == null
                || ability.getStance() != magiciancraft.skills.MagicStance.COMBAT
                || data.getMagicStance() != magiciancraft.skills.MagicStance.COMBAT
                || !ability.isUnlocked(data) || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || !data.isManaActive()) {
            return false;
        }
        LivingEntity target = findRadialTarget(player);
        if (target == null) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.combat_no_target"), true);
            return false;
        }
        if (CombatEngagementManager.getState(target) != CombatEngagementManager.State.NEUTRAL) {
            return false;
        }
        int tier = switch (ability) {
            case LEVITATION -> SkillTiers.highestTier(data, "combat_levitation", MAX_TIER);
            case SLAM -> SkillTiers.highestTier(data, "combat_slam", MAX_TIER);
            case INCINERATION -> SkillTiers.highestTier(data, "combat_incineration", MAX_TIER);
            default -> 0;
        };
        if (tier <= 0) {
            return false;
        }
        float cost = switch (ability) {
            case LEVITATION -> 6.0F + tier * 2.0F;
            case SLAM -> 8.0F + tier * 2.0F;
            case INCINERATION -> 12.0F + tier * 4.0F;
            default -> Float.MAX_VALUE;
        };
        if (data.getCurrentMana() < cost) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        int duration = switch (ability) {
            case LEVITATION -> LEVITATION_DURATION[tier] * 20;
            case SLAM -> SlamManager.DURATION_TICKS;
            case INCINERATION -> 1;
            default -> 1;
        };
        if (!CombatEngagementManager.beginAbility(target, player.getUUID(), duration)) {
            return false;
        }
        boolean applied;
        try {
            applied = switch (ability) {
                case LEVITATION -> tryLevitation(player, target, data, tier);
                case SLAM -> trySlam(player, target, data, tier, 1.0F);
                case INCINERATION -> tryIncineration(player, target, data, tier, 1.0F);
                default -> false;
            };
        } catch (RuntimeException exception) {
            CombatEngagementManager.failAbility(target, player.getUUID());
            throw exception;
        }
        if (!applied) {
            CombatEngagementManager.failAbility(target, player.getUUID());
            return false;
        }
        if (BossProtection.isBoss(target) && ability == RadialAbility.INCINERATION) {
            if (target.isAlive() && !target.isRemoved()) {
                CombatEngagementManager.endAbility(target, player.getUUID());
            } else {
                CombatEngagementManager.clear(target);
            }
        }
        CombatAbilityCycle.Ability proc = switch (ability) {
            case LEVITATION -> CombatAbilityCycle.Ability.LEVITATION;
            case SLAM -> CombatAbilityCycle.Ability.SLAM;
            case INCINERATION -> CombatAbilityCycle.Ability.INCINERATION;
            default -> null;
        };
        if (proc != null) {
            notifyProc(player, proc);
        }
        return true;
    }

    private static LivingEntity findRadialTarget(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(look.scale(32.0D));
        HitResult blockHit = player.pick(32.0D, 0.0F, false);
        double closest = blockHit.getType() == HitResult.Type.BLOCK
                ? from.distanceToSqr(blockHit.getLocation()) : 32.0D * 32.0D;
        AABB search = new AABB(
                Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z),
                Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z))
                .inflate(1.0D);
        LivingEntity best = null;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, search,
                entity -> entity.isAlive() && !entity.getUUID().equals(player.getUUID()))) {
            var hit = target.getBoundingBox().clip(from, to);
            if (hit.isPresent()) {
                double distance = from.distanceToSqr(hit.get());
                if (distance < closest) {
                    closest = distance;
                    best = target;
                }
            }
        }
        return best;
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
