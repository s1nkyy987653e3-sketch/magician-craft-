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
        if (node == null) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !SkillTree.canUnlock(node, data.getUnlockedSkills(), data.getSkillPoints())) {
            return false;
        }

        data.spendPoints(node.getCost());
        data.unlock(node.getId());
        ManaManager.recalculateStats(data);
        SkillModifiers.applyAll(player, data);
        SkillNetwork.sync(player, data);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }
}
