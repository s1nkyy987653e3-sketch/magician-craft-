package magiciancraft.mining;

import magiciancraft.PureMagicianEvents;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Central server-side authorization for player and ability block extraction. */
public final class MiningManager {
    private MiningManager() {
    }

    /** Position-less compatibility overload for Forge harvest callbacks. */
    public static boolean canPlayerMineBlock(ServerPlayer player, BlockState state) {
        return canPlayerMineBlock(player, state, player == null ? null : player.level(), null);
    }

    /** Requested position-aware API; all normal and ability breaks use this gate. */
    public static boolean canPlayerMineBlock(ServerPlayer player, BlockState state,
                                             Level level, BlockPos pos) {
        if (player == null || state == null || state.isAir()
                || MiningSkills.isUnbreakable(state, level, pos)
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        int tier = MiningSkills.hardnessTier(data);
        return pos != null && level != null
                ? MiningSkills.canHarvestEmptyHand(state, tier, level, pos)
                : MiningSkills.canHarvestEmptyHand(state, tier);
    }

    /** @deprecated use {@link #canPlayerMineBlock(ServerPlayer, BlockState, Level, BlockPos)}. */
    @Deprecated
    public static boolean canPlayerMineBlock(ServerPlayer player, Level level, BlockPos pos,
                                             BlockState state) {
        return canPlayerMineBlock(player, state, level, pos);
    }
}
