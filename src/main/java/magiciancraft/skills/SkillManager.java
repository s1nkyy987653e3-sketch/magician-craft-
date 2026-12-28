package magiciancraft.skills;

import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;

/** Authoritative skill unlock and sequential-upgrade operation. */
public final class SkillManager {
    private SkillManager() {
    }

    public static boolean unlock(ServerPlayer player, String id) {
        SkillNode node = SkillNode.byId(id);
        if (node == null) {
            return false;
        }
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (data == null || !SkillTree.canUnlock(node, data)) {
            return false;
        }

        int currentTier = node == SkillNode.MINING_ABILITIES_2 ? data.getTelekinesisTier() : 0;
        if (node == SkillNode.MINING_ABILITIES_2 && currentTier == 0
                && data.isUnlocked(node.getId())) {
            currentTier = 1;
        }
        int cost = node.getCost(currentTier);
        data.spendPoints(cost);
        if (node == SkillNode.MINING_ABILITIES_2) {
            if (currentTier == 0) {
                data.unlock(node.getId());
            } else {
                data.setTelekinesisTier(2);
            }
        } else {
            data.unlock(node.getId());
        }
        ManaManager.recalculateStats(data);
        SkillModifiers.applyAll(player, data);
        SkillNetwork.sync(player, data);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }
}
