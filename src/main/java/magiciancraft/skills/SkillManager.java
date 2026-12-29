package magiciancraft.skills;

import magiciancraft.combat.ManaShieldManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;

/** Authoritative skill unlock and QA progression operations. */
public final class SkillManager {
    private SkillManager() {
    }

    public static boolean unlock(ServerPlayer player, String id) {
        SkillNode node = SkillNode.canonicalNode(id);
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (!purchase(data, node)) {
            return false;
        }

        refreshAndSync(player, data);
        return true;
    }

    /** Validates and performs the point transaction without player side effects. */
    static boolean purchase(SkillData data, SkillNode node) {
        if (node == null || data == null) {
            return false;
        }
        node = SkillNode.canonicalNode(node.getId());
        if (node == null || !SkillTree.canUnlock(node, data)) {
            return false;
        }
        int cost = SkillTree.getCost(node, data);
        data.spendPoints(cost);
        if (node.isMultiLevel()) {
            data.setSkillLevel(node.getId(), SkillTree.getNextLevel(node, data));
        } else {
            data.unlock(node.getId());
        }
        return true;
    }

    /** Grants every node for QA without charging or removing the current balance. */
    public static int unlockAll(ServerPlayer player) {
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            return -1;
        }
        data.unlockAll();
        refreshAndSync(player, data);
        return SkillNode.all().size();
    }

    /** Resets non-root unlocks and returns the refund, or -1 if data is unavailable. */
    public static int reset(ServerPlayer player) {
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            return -1;
        }
        int refund = data.resetSkills();
        refreshAndSync(player, data);
        return refund;
    }

    private static void refreshAndSync(ServerPlayer player, SkillData data) {
        ManaManager.recalculateStats(data);
        SkillModifiers.applyAll(player, data);
        ManaShieldManager.refresh(player, data);
        SkillNetwork.sync(player, data);
        SkillNetwork.syncMana(player, data, true);
    }
}
