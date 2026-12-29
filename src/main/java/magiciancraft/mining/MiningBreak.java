package magiciancraft.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeHooks;

/**
 * Server-side block removal used by active mining abilities.
 *
 * <p>The Forge break hook is deliberately used instead of directly setting air:
 * protection and claim mods listening to {@code BlockEvent.BreakEvent} therefore
 * get the same opportunity to cancel an ability break as they get for a normal
 * player break. Drops and experience are emitted only after that hook accepts
 * the break.</p>
 */
public final class MiningBreak {
    private static final ThreadLocal<String> ABILITY_BREAKER = new ThreadLocal<>();

    private MiningBreak() {
    }

    /** True while this thread is processing an ability-initiated break. */
    public static boolean isAbilityBreak(ServerPlayer player) {
        return player != null && player.getUUID().toString().equals(ABILITY_BREAKER.get());
    }

    /**
     * Breaks one block with normal loot and experience, or removes it without
     * drops when {@code drop} is false (used to lift a block for telekinesis).
     * Bedrock, fluids, air, and unbreakable blocks are never removed.
     */
    public static boolean breakBlock(ServerPlayer player, BlockPos pos, boolean drop) {
        if (player == null || pos == null || !(player.level() instanceof ServerLevel level)
                || player.isSpectator() || !player.mayBuild()) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!canAbilityBreak(player, pos, state)) {
            // Every ability removal, including Quarry extraction, passes through
            // the same hardness-tier and banned-tool authorization check.
            return false;
        }

        String previous = ABILITY_BREAKER.get();
        ABILITY_BREAKER.set(player.getUUID().toString());
        try {
            int experience = ForgeHooks.onBlockBreakEvent(level,
                    player.gameMode.getGameModeForPlayer(), player, pos);
            if (experience < 0) {
                return false;
            }

            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (!level.removeBlock(pos, false)) {
                return false;
            }
            if (drop) {
                // Drop only after successful removal, so a rejected removal can
                // never leave loot behind while the original block remains intact.
                Block.dropResources(state, level, pos, blockEntity, player, player.getMainHandItem(), false);
            }
            if (drop && experience > 0) {
                state.getBlock().popExperience(level, pos, experience);
            }
            level.levelEvent(2001, pos, Block.getId(state));
            return true;
        } finally {
            if (previous == null) {
                ABILITY_BREAKER.remove();
            } else {
                ABILITY_BREAKER.set(previous);
            }
        }
    }

    /** Checks block physics, protection prerequisites, and the player's mining tier. */
    public static boolean canAbilityBreak(ServerPlayer player, BlockPos pos, BlockState state) {
        if (player == null || !(player.level() instanceof ServerLevel level)
                || !isBreakable(level, pos, state)) {
            return false;
        }
        return MiningManager.canPlayerMineBlock(player, state, level, pos);
    }

    /** Checks the non-event conditions shared by all ability targeting code. */
    public static boolean isBreakable(ServerLevel level, BlockPos pos, BlockState state) {
        return state != null && !state.isAir() && !MiningSkills.isUnbreakable(state, level, pos)
                && state.getFluidState().isEmpty()
                && state.getDestroySpeed(level, pos) >= 0.0F;
    }
}
