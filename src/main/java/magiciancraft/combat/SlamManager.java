package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side two-phase Slam sequence with deterministic cleanup. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class SlamManager {
    public static final int DURATION_TICKS = 16;
    private static final int UPWARD_TICKS = 6;
    /** Three blocks of upward travel before the tracked downward phase. */
    private static final double LAUNCH_HEIGHT = 3.0D;
    private static final double LAUNCH_VELOCITY = LAUNCH_HEIGHT / UPWARD_TICKS;
    private static final Map<UUID, SlamState> ACTIVE = new ConcurrentHashMap<>();

    private SlamManager() {
    }

    /** Tosses the target upward three blocks and starts its tracked downward phase. */
    public static boolean apply(ServerPlayer owner, LivingEntity target) {
        return apply(owner, target, 1.0F);
    }

    public static boolean apply(ServerPlayer owner, LivingEntity target, float triggeringDamage) {
        if (owner == null || target == null || !target.isAlive() || target.isRemoved()
                || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        if (BossProtection.isBoss(target)) {
            return BossProtection.applyCritical(owner, target,
                    level.damageSources().playerAttack(owner), triggeringDamage);
        }
        UUID targetId = target.getUUID();
        SlamState previous = ACTIVE.remove(targetId);
        if (previous != null) {
            restore(previous);
        }
        boolean originalNoGravity = target.isNoGravity();
        // Clear ground contact without adding a visible teleport of a full block.
        double launchStartY = target.getY();
        target.teleportTo(target.getX(), launchStartY + 0.05D, target.getZ());
        target.setOnGround(false);
        // No gravity during the short upward phase makes the launch height
        // deterministic instead of depending on each mob's gravity attribute.
        target.setNoGravity(true);
        target.setDeltaMovement(new Vec3(0.0D, LAUNCH_VELOCITY, 0.0D));
        target.hurtMarked = true;
        target.fallDistance = 0.0F;
        ACTIVE.put(targetId, new SlamState(owner.getUUID(), targetId, level,
                originalNoGravity, launchStartY, triggeringDamage));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                target.getX(), target.getY() + 0.5D, target.getZ(),
                12, 0.3D, 0.3D, 0.3D, 0.06D);
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (SlamState state : List.copyOf(ACTIVE.values())) {
            if (ACTIVE.get(state.targetId) != state) {
                continue;
            }
            LivingEntity target = currentTarget(state);
            ServerPlayer owner = currentOwner(state);
            if (!isValid(state, target, owner)) {
                cancel(state);
                continue;
            }
            state.remainingTicks--;
            if (state.phase == Phase.UPWARD && state.remainingTicks <= DURATION_TICKS - UPWARD_TICKS) {
                // Correct the complete upward phase to the requested apex. This
                // avoids mob-specific gravity or movement changing the height.
                double desiredY = state.launchStartY + LAUNCH_HEIGHT;
                target.teleportTo(target.getX(), desiredY, target.getZ());
                state.phase = Phase.DOWNWARD;
                target.setOnGround(false);
                target.setNoGravity(false);
                target.setDeltaMovement(new Vec3(0.0D, -1.5D, 0.0D));
                target.hurtMarked = true;
                target.fallDistance = 0.0F;
            }
            if (state.phase == Phase.DOWNWARD) {
                state.downwardTicks++;
                if ((state.downwardTicks >= 2 && target.onGround()) || state.remainingTicks <= 0) {
                    impact(state);
                }
            }
        }
    }

    private static ServerPlayer currentOwner(SlamState state) {
        return state.level.getPlayerByUUID(state.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static LivingEntity currentTarget(SlamState state) {
        Entity entity = state.level.getEntity(state.targetId);
        return entity instanceof LivingEntity living ? living : null;
    }

    private static boolean isValid(SlamState state, LivingEntity target, ServerPlayer owner) {
        return target != null && target.isAlive() && !target.isRemoved() && target.level() == state.level
                && owner != null && owner.isAlive() && !owner.isRemoved() && owner.level() == state.level;
    }

    private static void impact(SlamState state) {
        if (!ACTIVE.remove(state.targetId, state)) {
            return;
        }
        LivingEntity target = currentTarget(state);
        ServerPlayer owner = currentOwner(state);
        if (target == null) {
            return;
        }
        target.setDeltaMovement(Vec3.ZERO);
        target.setNoGravity(state.originalNoGravity);
        target.fallDistance = 0.0F;
        if (owner == null) {
            CombatEngagementManager.clear(target);
            return;
        }
        DamageSource source = state.level.damageSources().playerAttack(owner);
        if (BossProtection.isBoss(target)) {
            // Defense in depth for an already-active Slam: never deal the
            // normal fatal damage to a boss, even if its tags changed mid-flight.
            BossProtection.applyCritical(owner, target, source, state.triggeringDamage);
        } else {
            CombatVisuals.slamImpact(owner, target);
            float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
            CombatAbilityEvents.runWithoutProcs(owner, () -> target.hurt(source, fatalDamage));
            if (target.isAlive()) {
                target.kill();
            }
        }
        if (target.isAlive() && !target.isRemoved()) {
            CombatEngagementManager.endAbility(target, state.ownerId);
        } else {
            CombatEngagementManager.clear(target);
        }
    }

    private static void cancel(SlamState state) {
        if (ACTIVE.remove(state.targetId, state)) {
            restore(state);
            LivingEntity target = currentTarget(state);
            if (target != null) {
                CombatEngagementManager.endAbility(target, state.ownerId);
            }
        }
    }

    private static void restore(SlamState state) {
        LivingEntity target = currentTarget(state);
        if (target != null && target.isAlive() && !target.isRemoved()) {
            target.setNoGravity(state.originalNoGravity);
            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0.0F;
        }
    }

    @SubscribeEvent
    public static void entityDied(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
        SlamState state = ACTIVE.remove(target.getUUID());
        if (state != null) {
            restore(state);
            CombatEngagementManager.clear(target);
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity target) {
            SlamState state = ACTIVE.remove(target.getUUID());
            if (state != null) {
                restore(state);
            }
        }
    }

    @SubscribeEvent
    public static void playerCloned(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer oldPlayer) {
            cancelOwned(oldPlayer);
            cancelTarget(oldPlayer.getUUID());
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
            cancelTarget(owner.getUUID());
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        for (SlamState state : ACTIVE.values()) {
            restore(state);
        }
        ACTIVE.clear();
    }

    private static void cancelOwned(ServerPlayer owner) {
        for (SlamState state : List.copyOf(ACTIVE.values())) {
            if (state.ownerId.equals(owner.getUUID())) {
                cancel(state);
            }
        }
    }

    private static void cancelTarget(UUID targetId) {
        SlamState state = ACTIVE.get(targetId);
        if (state != null) {
            cancel(state);
        }
    }

    private enum Phase {
        UPWARD,
        DOWNWARD
    }

    private static final class SlamState {
        private final UUID ownerId;
        private final UUID targetId;
        private final ServerLevel level;
        private final boolean originalNoGravity;
        private final double launchStartY;
        private final float triggeringDamage;
        private int remainingTicks = DURATION_TICKS;
        private int downwardTicks;
        private Phase phase = Phase.UPWARD;

        private SlamState(UUID ownerId, UUID targetId, ServerLevel level,
                          boolean originalNoGravity, double launchStartY, float triggeringDamage) {
            this.ownerId = ownerId;
            this.targetId = targetId;
            this.level = level;
            this.originalNoGravity = originalNoGravity;
            this.launchStartY = launchStartY;
            this.triggeringDamage = triggeringDamage;
        }
    }
}
