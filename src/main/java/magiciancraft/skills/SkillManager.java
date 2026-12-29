package magiciancraft.skills;

import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;

/** Authoritative skill unlock operation. */
public final class SkillManager {
    private SkillManager() {
    }

    public static boolean unlock(ServerPlayer player, String id) {
        SkillNode node = SkillNode.byId(id);
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (node == null || data == null || !SkillTree.canUnlock(node, data)) {
            return false;
        }

        int cost = node.getCost();

        data.spendPoints(cost);
        data.unlock(node.getId());
        ManaManager.recalculateStats(data);
        SkillModifiers.applyAll(player, data);
        SkillNetwork.sync(player, data);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }
}
