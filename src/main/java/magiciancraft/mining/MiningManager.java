package magiciancraft.mining;

import magiciancraft.PureMagicianEvents;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Central server-side authorization for player and ability block extraction. */
public final class MiningManager {
    private MiningManager() {
    }

    /**
     * Returns whether the player may extract {@code state} with the current
     * bare-hand hardness progression. Banned tools never bypass this check.
     * Protection events and block-specific breakability are checked separately
     * by {@link MiningBreak}.
     */
    public static boolean canPlayerMineBlock(ServerPlayer player, BlockState state) {
        if (player == null || state == null || state.isAir()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        return MiningSkills.canHarvestEmptyHand(state, MiningSkills.hardnessTier(data));
    }
}
