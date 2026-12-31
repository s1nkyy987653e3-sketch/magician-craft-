package magiciancraft.pylon;

import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Makes corrupted mobs attack a nearby active Iron Pylon before players. */
public final class PylonAttackGoal extends Goal {
    private static final double RANGE = 14.0D;
    private final Mob mob;
    private BlockPos target;
    private int attackTimer;

    public PylonAttackGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(mob.level() instanceof ServerLevel level)
                || !NightInvasionManager.isCorrupted(mob) || !mob.isAlive()) {
            target = null;
            return false;
        }
        target = PylonNetwork.findNearestIron(level, mob.blockPosition(), RANGE);
        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        attackTimer = 0;
        mob.setTarget(null);
    }

    @Override
    public void tick() {
        if (target == null || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        if (!PylonNetwork.isActive(level, target)
                || !(level.getBlockEntity(target) instanceof PylonBlockEntity pylon)) {
            target = null;
            mob.getNavigation().stop();
            return;
        }
        mob.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D,
                target.getZ() + 0.5D);
        double distance = mob.distanceToSqr(target.getX() + 0.5D,
                target.getY() + 0.5D, target.getZ() + 0.5D);
        if (distance > 4.0D) {
            mob.getNavigation().moveTo(target.getX() + 0.5D, target.getY() + 0.5D,
                    target.getZ() + 0.5D, 1.0D);
        } else {
            mob.getNavigation().stop();
            if (--attackTimer <= 0) {
                pylon.damage(4);
                attackTimer = 20;
            }
        }
    }

    @Override
    public void stop() {
        target = null;
        mob.getNavigation().stop();
    }
}
