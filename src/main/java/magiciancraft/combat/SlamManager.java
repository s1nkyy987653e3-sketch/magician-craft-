package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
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
        if (owner == null || target == null || !target.isAlive() || target.isRemoved()
                || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        UUID id = target.getUUID();
        SlamState previous = ACTIVE.remove(id);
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
        ACTIVE.put(id, new SlamState(owner, target, level, originalNoGravity, launchStartY));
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
            UUID id = state.target.getUUID();
            if (ACTIVE.get(id) != state) {
                continue;
            }
            if (!isValid(state)) {
                cancel(state);
                continue;
            }
            state.remainingTicks--;
            if (state.phase == Phase.UPWARD && state.remainingTicks <= DURATION_TICKS - UPWARD_TICKS) {
                // Different mob movement implementations must not change the
                // requested 2.5–3.5 block apex. Correct only large deviations.
                double desiredY = state.launchStartY + LAUNCH_HEIGHT;
                if (Math.abs(state.target.getY() - desiredY) > 0.5D) {
                    state.target.teleportTo(state.target.getX(), desiredY, state.target.getZ());
                }
                state.phase = Phase.DOWNWARD;
                state.target.setOnGround(false);
                state.target.setNoGravity(false);
                state.target.setDeltaMovement(new Vec3(0.0D, -1.5D, 0.0D));
                state.target.hurtMarked = true;
                state.target.fallDistance = 0.0F;
            }
            if (state.phase == Phase.DOWNWARD) {
                state.downwardTicks++;
                if ((state.downwardTicks >= 2 && state.target.onGround()) || state.remainingTicks <= 0) {
                    impact(state);
                }
            }
        }
    }

    private static boolean isValid(SlamState state) {
        LivingEntity target = state.target;
        return target.isAlive() && !target.isRemoved() && target.level() == state.level
                && state.owner.isAlive() && !state.owner.isRemoved() && state.owner.level() == state.level;
    }

    private static void impact(SlamState state) {
        UUID id = state.target.getUUID();
        if (!ACTIVE.remove(id, state)) {
            return;
        }
        LivingEntity target = state.target;
        target.setDeltaMovement(Vec3.ZERO);
        target.setNoGravity(state.originalNoGravity);
        target.fallDistance = 0.0F;
        CombatVisuals.slamImpact(state.owner, target);
        DamageSource source = state.level.damageSources().playerAttack(state.owner);
        float fatalDamage = Math.max(20.0F, target.getHealth() + target.getAbsorptionAmount() + 1.0F);
        CombatAbilityEvents.runWithoutProcs(state.owner, () -> target.hurt(source, fatalDamage));
        if (target.isAlive()) {
            target.kill();
        }
        if (target.isAlive() && !target.isRemoved()) {
            CombatEngagementManager.endAbility(target, state.owner.getUUID());
        } else {
            CombatEngagementManager.clear(target);
        }
    }

    private static void cancel(SlamState state) {
        if (ACTIVE.remove(state.target.getUUID(), state)) {
            restore(state);
            CombatEngagementManager.endAbility(state.target, state.owner.getUUID());
        }
    }

    private static void restore(SlamState state) {
        LivingEntity target = state.target;
        if (target.isAlive() && !target.isRemoved()) {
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
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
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
            if (state.owner.getUUID().equals(owner.getUUID())) {
                cancel(state);
            }
        }
    }

    private enum Phase {
        UPWARD,
        DOWNWARD
    }

    private static final class SlamState {
        private final ServerPlayer owner;
        private final LivingEntity target;
        private final ServerLevel level;
        private final boolean originalNoGravity;
        private final double launchStartY;
        private int remainingTicks = DURATION_TICKS;
        private int downwardTicks;
        private Phase phase = Phase.UPWARD;

        private SlamState(ServerPlayer owner, LivingEntity target, ServerLevel level,
                          boolean originalNoGravity, double launchStartY) {
            this.owner = owner;
            this.target = target;
            this.level = level;
            this.originalNoGravity = originalNoGravity;
            this.launchStartY = launchStartY;
        }
    }
}
