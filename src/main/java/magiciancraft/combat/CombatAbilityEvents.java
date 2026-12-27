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
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server-side, mana-gated combat upgrades and critical ability branches. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class CombatAbilityEvents {
    private static final int MAX_TIER = 5;
    private static final float[] FIST_BONUS = {0.0F, 3.0F, 6.0F, 9.0F, 12.0F, 15.0F};
    private static final int[] LEVITATION_DURATION = {0, 1, 3, 5, 7, 10};
    private static final float[] LEVITATION_DAMAGE = {0.0F, 1.0F, 3.0F, 5.0F, 7.0F, 10.0F};
    private static final float[] LEVITATION_CHANCE = {0.0F, 0.20F, 0.25F, 0.30F, 0.35F, 0.40F};
    private static final float[] SLAM_CHANCE = {0.0F, 0.20F, 0.35F, 0.50F, 0.70F, 0.90F};
    private static final float[] INCINERATION_CHANCE = {0.0F, 0.02F, 0.10F, 0.30F, 0.60F, 0.90F};

    /* Prevents ability-caused hurt events from recursively triggering abilities. */
    private static final Set<UUID> PROCESSING = new HashSet<>();

    private CombatAbilityEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void livingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof LivingEntity target)
                || !target.isAlive() || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || !isMeleeHit(event, player) || PROCESSING.contains(player.getUUID())) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isManaActive()) {
            return;
        }

        PROCESSING.add(player.getUUID());
        try {
            applyFistBonus(event, player, data);
            if (target.isAlive()) {
                applyAbilities(player, target, data);
            }
        } finally {
            PROCESSING.remove(player.getUUID());
        }
    }

    private static boolean isMeleeHit(LivingHurtEvent event, ServerPlayer player) {
        DamageSource source = event.getSource();
        return source.getDirectEntity() == player || source.is(DamageTypes.PLAYER_ATTACK);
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

    private static void applyAbilities(ServerPlayer player, LivingEntity target, SkillData data) {
        int levitationTier = SkillTiers.highestTier(data, "combat_levitation", MAX_TIER);
        int slamTier = SkillTiers.highestTier(data, "combat_slam", MAX_TIER);
        int incinerationTier = SkillTiers.highestTier(data, "combat_incineration", MAX_TIER);
        boolean canUseKineticCrits = !(target instanceof Player);
        boolean cycleReady = levitationTier > 0 && slamTier == MAX_TIER
                && incinerationTier == MAX_TIER && canUseKineticCrits
                && !SuspensionManager.isBlacklisted(target);

        if (cycleReady) {
            int cycle = Math.floorMod(data.getCritCycle(), 3);
            boolean triggered;
            if (cycle == 0) {
                triggered = tryLevitation(player, target, data, levitationTier);
            } else if (cycle == 1) {
                triggered = trySlam(player, target, data, slamTier);
            } else {
                triggered = tryIncineration(player, target, data, incinerationTier);
            }
            if (triggered) {
                data.setCritCycle((cycle + 1) % 3);
            }
            return;
        }

        if (levitationTier > 0 && !SuspensionManager.isBlacklisted(target)
                && player.getRandom().nextFloat() < LEVITATION_CHANCE[levitationTier]
                && tryLevitation(player, target, data, levitationTier)) {
            return;
        }
        if (canUseKineticCrits && slamTier > 0
                && player.getRandom().nextFloat() < SLAM_CHANCE[slamTier]
                && trySlam(player, target, data, slamTier)) {
            return;
        }
        if (canUseKineticCrits && incinerationTier > 0
                && player.getRandom().nextFloat() < INCINERATION_CHANCE[incinerationTier]) {
            tryIncineration(player, target, data, incinerationTier);
        }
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
        if (tier <= 0 || target instanceof Player || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        float cost = 8.0F + tier * 2.0F;
        if (!ManaManager.tryConsume(player, data, cost)) {
            return false;
        }

        target.teleportTo(target.getX(), target.getY() + 1.0D, target.getZ());
        target.setNoGravity(false);
        target.setDeltaMovement(new Vec3(0.0D, -1.5D, 0.0D));
        target.fallDistance = 0.0F;
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 0.5D, target.getZ(),
                18, 0.35D, 0.35D, 0.35D, 0.08D);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.8F, 1.2F);
        DamageSource source = level.damageSources().playerAttack(player);
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        runWithoutProcs(player, () -> target.hurt(source, fatalDamage));
        if (target.isAlive()) {
            target.kill();
        }
        return true;
    }

    private static boolean tryIncineration(ServerPlayer player, LivingEntity target,
                                           SkillData data, int tier) {
        if (tier <= 0 || target instanceof Player || !(target.level() instanceof ServerLevel level)) {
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
        level.playSound(null, target.blockPosition(), SoundEvents.BLOCK_LAVA_EXTINGUISH,
                SoundSource.HOSTILE, 1.0F, 0.8F);
        level.playSound(null, target.blockPosition(), SoundEvents.BLOCK_FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 0.8F, 0.7F);
        DamageSource source = level.damageSources().onFire();
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        runWithoutProcs(player, () -> target.hurt(source, fatalDamage));
        if (target.isAlive()) {
            target.kill();
        }
        return true;
    }

    /** Runs ability damage without recursively starting another ability proc. */
    public static void runWithoutProcs(ServerPlayer player, Runnable action) {
        boolean alreadyProcessing = PROCESSING.contains(player.getUUID());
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
