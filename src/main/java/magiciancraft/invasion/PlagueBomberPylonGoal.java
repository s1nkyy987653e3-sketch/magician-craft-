package magiciancraft.invasion;

import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.pylon.PylonBlockEntity;
import magiciancraft.pylon.PylonNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Bomber-only priority attack against active pylon infrastructure within 14 blocks. */
public final class PlagueBomberPylonGoal extends Goal {
    private static final int ATTACK_INTERVAL_TICKS = 20;
    private static final int PYLON_DAMAGE = 4;
    private final PlagueBomberEntity bomber;
    private BlockPos target;
    private int attackTimer;

    public PlagueBomberPylonGoal(PlagueBomberEntity bomber) {
        this.bomber = bomber;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(bomber.level() instanceof ServerLevel level) || !bomber.isAlive()
                || bomber.isRemoved()) {
            target = null;
            return false;
        }
        target = PylonNetwork.findNearestActive(level, bomber.blockPosition(),
                PlagueBomberEntity.PYLON_TARGET_RANGE);
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (target == null || !(bomber.level() instanceof ServerLevel level)
                || !PylonNetwork.isActive(level, target)
                || !(level.getBlockEntity(target) instanceof PylonBlockEntity)
                || bomber.distanceToSqr(target.getX() + 0.5D, target.getY() + 0.5D,
                target.getZ() + 0.5D) > PlagueBomberEntity.PYLON_TARGET_RANGE
                * PlagueBomberEntity.PYLON_TARGET_RANGE) {
            return false;
        }
        return bomber.isAlive() && !bomber.isRemoved();
    }

    @Override
    public void start() {
        attackTimer = 0;
        bomber.setTarget(null);
    }

    @Override
    public void tick() {
        if (target == null || !(bomber.level() instanceof ServerLevel level)
                || !(level.getBlockEntity(target) instanceof PylonBlockEntity pylon)) {
            return;
        }
        bomber.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D,
                target.getZ() + 0.5D);
        double distance = bomber.distanceToSqr(target.getX() + 0.5D,
                target.getY() + 0.5D, target.getZ() + 0.5D);
        if (distance > 4.0D) {
            bomber.getNavigation().moveTo(target.getX() + 0.5D, target.getY() + 0.5D,
                    target.getZ() + 0.5D, 1.0D);
        } else {
            bomber.getNavigation().stop();
            if (--attackTimer <= 0) {
                pylon.damage(PYLON_DAMAGE);
                attackTimer = ATTACK_INTERVAL_TICKS;
            }
        }
    }

    @Override
    public void stop() {
        target = null;
        bomber.getNavigation().stop();
    }
}
