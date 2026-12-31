package magiciancraft.invasion;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** Night 3+ Juggernaut attack which warns, then breaks a narrow pillar. */
public final class PillarPoundGoal extends Goal {
    public static final int WINDUP_TICKS = 30;
    public static final double ELEVATION_REQUIRED = 3.0D;
    private static final int MAX_COLUMN_HEIGHT = 12;
    private final magiciancraft.entity.SeismicJuggernaut mob;
    private ServerPlayer target;
    private List<BlockPos> column = List.of();
    private int windup;
    private boolean warningSent;
    private boolean pounded;
    private long nextAllowedTick;

    public PillarPoundGoal(magiciancraft.entity.SeismicJuggernaut mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (mob.level().getGameTime() < nextAllowedTick || !valid()) {
            return false;
        }
        return findTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !pounded && valid() && target != null
                && (windup > 0 || AntiPillarGoal.isPillaring(target, mob));
    }

    @Override
    public void start() {
        target = findTarget();
        windup = 0;
        warningSent = false;
        pounded = false;
        if (target == null) {
            column = List.of();
        }
    }

    @Override
    public void tick() {
        if (target == null || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (!AntiPillarGoal.isPillaring(target, mob)) {
            stop();
            return;
        }
        if (windup > 0) {
            spawnWarning(level);
            windup--;
            if (windup == 0) {
                pound(level);
                pounded = true;
                nextAllowedTick = level.getGameTime() + 100L;
            }
            return;
        }
        if (column.isEmpty()) {
            column = findColumn(level, target.blockPosition().below());
        }
        if (column.isEmpty()) {
            stop();
            return;
        }
        BlockPos base = column.get(0);
        double distance = mob.distanceToSqr(base.getX() + 0.5D,
                base.getY() + 0.5D, base.getZ() + 0.5D);
        if (distance > 9.0D) {
            mob.getNavigation().moveTo(base.getX() + 0.5D, base.getY(),
                    base.getZ() + 0.5D, 1.15D);
        } else {
            mob.getNavigation().stop();
            windup = WINDUP_TICKS;
            if (!warningSent) {
                warningSent = true;
                level.playSound(null, base, SoundEvents.GENERIC_EXPLODE,
                        SoundSource.HOSTILE, 1.0F, 0.55F);
                target.displayClientMessage(Component.translatable(
                        "message.magiciancraft.pillar_pound_warning"), true);
            }
        }
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        target = null;
        column = List.of();
        windup = 0;
        warningSent = false;
    }

    private boolean valid() {
        return mob.isAlive() && !mob.isRemoved()
                && mob.level() instanceof ServerLevel;
    }

    private ServerPlayer findTarget() {
        if (!valid() || !(mob.getTarget() instanceof ServerPlayer player)
                || !AntiPillarGoal.isPillaring(player, mob)
                || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        List<BlockPos> found = findColumn(level, player.blockPosition().below());
        if (found.size() < 3) {
            return null;
        }
        target = player;
        column = found;
        return player;
    }

    private static List<BlockPos> findColumn(ServerLevel level, BlockPos support) {
        if (!isSolid(level, support)) {
            return List.of();
        }
        List<BlockPos> result = new ArrayList<>();
        // Walk down from the player's support, then reverse the order. Callers
        // use index zero as the pillar base and the first three entries as the
        // blocks to shatter; keeping the top as index zero breaks that contract.
        for (int i = 0; i < MAX_COLUMN_HEIGHT; i++) {
            BlockPos pos = support.below(i);
            if (!isSolid(level, pos)) {
                break;
            }
            result.add(0, pos.immutable());
        }
        return result;
    }

    private static boolean isSolid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isSolidRender(level, pos);
    }

    private void spawnWarning(ServerLevel level) {
        BlockPos base = column.isEmpty() ? target.blockPosition().below() : column.get(0);
        for (int i = 0; i < 5; i++) {
            level.sendParticles(ParticleTypes.CLOUD,
                    base.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 1.8D,
                    base.getY() + 0.2D + level.random.nextDouble(),
                    base.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 1.8D,
                    1, 0.15D, 0.15D, 0.15D, 0.01D);
        }
    }

    private void pound(ServerLevel level) {
        if (column.size() < 3) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            BlockPos pos = column.get(i);
            BlockState state = level.getBlockState(pos);
            for (ItemStack drop : Block.getDrops(state, level, pos, level.getBlockEntity(pos))) {
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5D,
                        pos.getY() + 0.5D, pos.getZ() + 0.5D, drop));
            }
            level.removeBlock(pos, false);
        }
        // The unsupported remainder collapses with its normal block drops.
        for (int i = 3; i < column.size(); i++) {
            BlockPos pos = column.get(i);
            if (isSolid(level, pos)) {
                level.destroyBlock(pos, true);
            }
        }
        level.playSound(null, column.get(0), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 1.0F, 0.45F);
    }

    /** Checks whether a grounded player is standing on a pillar or raised platform. */
    public static boolean isElevatedPlayer(ServerLevel level, ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isRemoved()
                || player.isSpectator() || !player.onGround() || player.level() != level) {
            return false;
        }
        BlockPos support = player.blockPosition().below();
        if (!isSolid(level, support)) {
            BlockPos atFeet = BlockPos.containing(player.getX(), player.getY() - 0.05D,
                    player.getZ());
            support = isSolid(level, atFeet) ? atFeet : null;
        }
        if (support == null) {
            return false;
        }
        int columnHeight = 0;
        for (int i = 0; i < MAX_COLUMN_HEIGHT; i++) {
            BlockPos pos = support.below(i);
            if (!isSolid(level, pos)) {
                break;
            }
            columnHeight++;
        }
        if (columnHeight >= 3) {
            return true;
        }
        // A one- or two-block platform can still be more than three blocks
        // above the surrounding terrain. Sample nearby columns rather than
        // measuring from the immediate support, which would always be zero.
        int playerY = player.getBlockY();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                        support.getX() + dx, support.getZ() + dz);
                if (playerY > groundY + ELEVATION_REQUIRED) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isElevated(double elevation) {
        return elevation > ELEVATION_REQUIRED;
    }

    public static boolean hasBottomBlocks(int height) {
        return height >= 3;
    }
}
