package magiciancraft.invasion;

import magiciancraft.entity.VoidSorcererEntity;
import magiciancraft.pylon.PylonNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Keeps the caster in a 12–16 block standoff and backs away when approached. */
public final class VoidSorcererBacklineGoal extends Goal {
    private static final double SEARCH_RANGE = 24.0D;
    private final VoidSorcererEntity sorcerer;

    public VoidSorcererBacklineGoal(VoidSorcererEntity sorcerer) {
        this.sorcerer = sorcerer;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!valid()) {
            return false;
        }
        Vec3 threat = findThreat();
        if (threat == null) {
            return false;
        }
        double distance = distanceTo(threat);
        return distance < VoidSorcererEntity.MIN_STANDOFF_DISTANCE
                || distance > VoidSorcererEntity.MAX_STANDOFF_DISTANCE;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        sorcerer.getNavigation().stop();
    }

    @Override
    public void tick() {
        Vec3 threat = findThreat();
        if (threat == null || !valid()) {
            sorcerer.getNavigation().stop();
            return;
        }
        sorcerer.getLookControl().setLookAt(threat.x, threat.y, threat.z);
        double distance = distanceTo(threat);
        if (distance >= VoidSorcererEntity.MIN_STANDOFF_DISTANCE
                && distance <= VoidSorcererEntity.MAX_STANDOFF_DISTANCE) {
            sorcerer.getNavigation().stop();
            return;
        }
        Vec3 toward = threat.subtract(sorcerer.position());
        if (toward.lengthSqr() < 1.0E-6D) {
            toward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            toward = toward.normalize();
        }
        double direction = distance < VoidSorcererEntity.MIN_STANDOFF_DISTANCE ? -1.0D : 1.0D;
        Vec3 destination = sorcerer.position().add(toward.scale(2.0D * direction));
        sorcerer.getNavigation().moveTo(destination.x, sorcerer.getY(), destination.z, 1.0D);
    }

    @Override
    public void stop() {
        sorcerer.getNavigation().stop();
    }

    private boolean valid() {
        return sorcerer.isAlive() && !sorcerer.isRemoved()
                && sorcerer.level() instanceof ServerLevel;
    }

    private double distanceTo(Vec3 threat) {
        return Math.sqrt(sorcerer.position().distanceToSqr(threat));
    }

    private Vec3 findThreat() {
        if (!(sorcerer.level() instanceof ServerLevel level)) {
            return null;
        }
        Vec3 best = null;
        double bestDistance = SEARCH_RANGE * SEARCH_RANGE;
        for (Player player : level.getEntitiesOfClass(Player.class,
                sorcerer.getBoundingBox().inflate(SEARCH_RANGE),
                candidate -> candidate.isAlive() && !candidate.isSpectator())) {
            double distance = sorcerer.distanceToSqr(player);
            if (distance <= bestDistance) {
                best = player.position();
                bestDistance = distance;
            }
        }
        BlockPos pylon = PylonNetwork.findNearestActive(level, sorcerer.blockPosition(), SEARCH_RANGE);
        if (pylon != null) {
            Vec3 center = Vec3.atCenterOf(pylon);
            double distance = sorcerer.position().distanceToSqr(center);
            if (distance <= bestDistance) {
                best = center;
            }
        }
        return best;
    }
}
