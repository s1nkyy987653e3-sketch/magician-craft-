package magiciancraft.invasion;

import magiciancraft.entity.VoidFlyer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Aerial pursuit and dive-bomb attack against players on elevated supports. */
public final class VoidFlyerDiveGoal extends Goal {
    private static final double TARGET_RANGE = 32.0D;
    private static final int DIVE_TICKS = 20;
    private final VoidFlyer mob;
    private ServerPlayer target;
    private int diveTicks;
    private boolean hit;
    private long nextAllowedTick;

    public VoidFlyerDiveGoal(VoidFlyer mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!valid() || mob.level().getGameTime() < nextAllowedTick) {
            return false;
        }
        return findTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return valid() && target != null && target.isAlive()
                && (diveTicks > 0 || mob.distanceToSqr(target) <= TARGET_RANGE * TARGET_RANGE);
    }

    @Override
    public void start() {
        target = findTarget();
        diveTicks = 0;
        hit = false;
        if (target != null) {
            mob.setTarget(target);
        }
    }

    @Override
    public void tick() {
        if (target == null || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (diveTicks <= 0) {
            if (mob.distanceToSqr(target) <= 144.0D) {
                diveTicks = DIVE_TICKS;
                hit = false;
            } else {
                mob.getNavigation().moveTo(target, 1.25D);
                return;
            }
        }
        Vec3 destination = target.getEyePosition();
        Vec3 direction = destination.subtract(mob.position());
        if (direction.lengthSqr() > 0.001D) {
            direction = direction.normalize();
            mob.setDeltaMovement(direction.scale(0.72D));
            mob.hasImpulse = true;
        }
        mob.getLookControl().setLookAt(target);
        level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 0.2D, mob.getZ(),
                3, 0.18D, 0.12D, 0.18D, 0.01D);
        diveTicks--;
        if (!hit && mob.distanceToSqr(target) < 6.25D) {
            hit = true;
            target.hurt(level.damageSources().mobAttack(mob), 6.0F);
            Vec3 away = target.position().subtract(mob.position());
            if (away.lengthSqr() < 0.01D) {
                away = new Vec3(1.0D, 0.0D, 0.0D);
            }
            away = away.normalize();
            target.push(away.x * 0.85D, 0.42D, away.z * 0.85D);
            target.setDeltaMovement(target.getDeltaMovement().add(away.x * 0.35D,
                    0.18D, away.z * 0.35D));
        }
        if (diveTicks == 0) {
            nextAllowedTick = level.getGameTime() + 50L;
        }
    }

    @Override
    public void stop() {
        target = null;
        diveTicks = 0;
        mob.getNavigation().stop();
    }

    private boolean valid() {
        return mob.isAlive() && !mob.isRemoved() && mob.level() instanceof ServerLevel
                && NightInvasionManager.isCorrupted(mob);
    }

    private ServerPlayer findTarget() {
        if (!valid()) {
            return null;
        }
        ServerLevel level = (ServerLevel) mob.level();
        if (mob.getTarget() instanceof ServerPlayer player && isElevated(level, player)
                && mob.distanceToSqr(player) <= TARGET_RANGE * TARGET_RANGE) {
            return player;
        }
        ServerPlayer nearest = null;
        double best = TARGET_RANGE * TARGET_RANGE;
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                mob.getBoundingBox().inflate(TARGET_RANGE),
                player -> isElevated(level, player) && !player.isSpectator())) {
            double distance = mob.distanceToSqr(player);
            if (distance <= best) {
                nearest = player;
                best = distance;
            }
        }
        return nearest;
    }

    private static boolean isElevated(ServerLevel level, ServerPlayer player) {
        if (!player.isAlive() || player.isRemoved() || !player.onGround()) {
            return false;
        }
        BlockPos feet = player.blockPosition();
        for (int i = 1; i <= 32; i++) {
            BlockPos below = feet.below(i);
            if (below.getY() < level.getMinBuildHeight()) {
                break;
            }
            if (level.getBlockState(below).isSolidRender(level, below)) {
                return PillarPoundGoal.isElevated(player.getBlockY() - (below.getY() + 1.0D));
            }
        }
        return false;
    }
}
