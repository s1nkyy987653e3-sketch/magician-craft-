package magiciancraft.mining;

import magiciancraft.PureMagicianEvents;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Central server-side authorization for player and ability block extraction. */
public final class MiningManager {
    private MiningManager() {
    }

    /**
     * Returns whether the player may extract {@code state} with the current
     * hardness progression. Banned tools never bypass this check.
     *
     * <p>This overload is for Forge callbacks which do not expose a block
     * position. Position-aware callers should use the overload below so fragile
     * blocks can use their actual destroy speed.</p>
     */
    public static boolean canPlayerMineBlock(ServerPlayer player, BlockState state) {
        return canPlayerMineBlock(player, player == null ? null : player.level(), null, state);
    }

    /**
     * Returns whether the player may extract a block at {@code pos}.
     *
     * <p>Tier 0 is intentionally permissive: every breakable block whose
     * destroy speed is at most 0.25 is available from the start, as are the
     * common landscape surfaces and wood tags. Negative hardness remains
     * unbreakable, and banned tools never bypass the check.</p>
     */
    public static boolean canPlayerMineBlock(ServerPlayer player, Level level, BlockPos pos,
                                             BlockState state) {
        if (player == null || state == null || state.isAir() || state.is(Blocks.BEDROCK)
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        if (level != null && pos != null) {
            float destroySpeed = state.getDestroySpeed(level, pos);
            if (!Float.isFinite(destroySpeed) || destroySpeed < 0.0F) {
                return false;
            }
            if (MiningSkills.isFragileDestroySpeed(destroySpeed)) {
                return true;
            }
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        return MiningSkills.canHarvestEmptyHand(state, MiningSkills.hardnessTier(data), level, pos);
    }
}
