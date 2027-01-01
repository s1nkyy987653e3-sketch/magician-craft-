package magiciancraft.skills;

import magiciancraft.combat.ManaShieldManager;
import magiciancraft.combo.ApexComboManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Authoritative skill unlock and QA progression operations. */
public final class SkillManager {
    private SkillManager() {
    }

    public static boolean unlock(ServerPlayer player, String id) {
        if (player == null) {
            return false;
        }
        SkillNode node = SkillNode.canonicalNode(id);
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (node == null || data == null) {
            return false;
        }
        if (node.isApex()) {
            return ApexComboManager.unlock(player, node);
        }

        // The packet never supplies a currency amount: both inventories are
        // checked here on the server main thread, immediately before purchase.
        int requiredDiamonds = SkillTree.getDiamondCost(node, data);
        int availableDiamonds = player.getInventory().countItem(Items.DIAMOND);
        if (availableDiamonds < requiredDiamonds) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.diamonds_required", requiredDiamonds,
                    availableDiamonds), true);
            return false;
        }
        if (!purchase(data, node, availableDiamonds)) {
            return false;
        }
        if (requiredDiamonds > 0) {
            // Spend only after the complete skill purchase has succeeded. The
            // crafting slots are included so recipe-output diamonds cannot be
            // duplicated by this inventory-wide transaction.
            player.getInventory().clearOrCountMatchingItems(
                    p -> p.is(Items.DIAMOND), requiredDiamonds,
                    player.inventoryMenu.getCraftSlots());
            player.inventoryMenu.broadcastChanges();
        }

        refreshAndSync(player, data);
        return true;
    }

    /** Points-only compatibility helper for progression commands and old tests. */
    static boolean purchase(SkillData data, SkillNode node) {
        return purchase(data, node, Integer.MAX_VALUE);
    }

    /** Validates and performs a transaction without player side effects. */
    static boolean purchase(SkillData data, SkillNode node, int availableDiamonds) {
        if (node == null || data == null) {
            return false;
        }
        node = SkillNode.canonicalNode(node.getId());
        // Apex attunement has a separate item transaction and must never be
        // granted through the ordinary points/diamond purchase helper.
        if (node == null || node.isApex()
                || !SkillTree.canUnlock(node, data, availableDiamonds)) {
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
        ApexComboManager.reconcileAttunement(player);
        SkillNetwork.sync(player, data);
        SkillNetwork.syncMana(player, data, true);
    }
}
