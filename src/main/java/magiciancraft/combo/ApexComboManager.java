package magiciancraft.combo;

import magiciancraft.combat.BossProtection;
import magiciancraft.entity.MagicianItems;
import magiciancraft.invasion.NightInvasionManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillDataImpl;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Server-authoritative Apex purchases, activation validation, and target selection. */
public final class ApexComboManager {
    /** The only registered Void Heart item accepted by the purchase transaction. */
    public static final String VOID_HEART_ID = "magiciancraft:void_heart";
    public static final String REGISTERED_VOID_HEART_ID = VOID_HEART_ID;
    public static final int DIAMOND_COST = 3;
    public static final double TARGET_RADIUS = 16.0D;
    public static final int SEQUENCE_TICKS = ApexSequenceRules.SEQUENCE_TICKS;
    public static final int FAILSAFE_TICKS = ApexSequenceRules.FAILSAFE_TICKS;

    private ApexComboManager() {
    }

    public static boolean isApexNode(SkillNode node) {
        return node != null && node.isApex();
    }

    public static ApexElement getApexElement(SkillNode node) {
        if (node == SkillNode.APEX_WIND_SQUALL) {
            return ApexElement.WIND;
        }
        if (node == SkillNode.APEX_WATER_MAELSTROM) {
            return ApexElement.WATER;
        }
        if (node == SkillNode.APEX_VOID_COLLAPSE) {
            return ApexElement.VOID;
        }
        return ApexElement.NONE;
    }

    /** Performs the complete item and attunement transaction on the server thread. */
    public static boolean unlock(ServerPlayer player, SkillNode node) {
        if (player == null || !isApexNode(node) || !(player.level() instanceof ServerLevel)) {
            return false;
        }
        SkillData skills = SkillCapabilities.get(player).orElse(null);
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (skills == null || combo == null) {
            return false;
        }
        ApexElement element = getApexElement(node);
        if (element == ApexElement.NONE) {
            return false;
        }
        ApexElement current = combo.getUnlockedApexElement();
        int apexCount = SkillTree.countApexUnlocks(skills.getUnlockedSkills());
        if (current != ApexElement.NONE && !skills.isUnlocked(current.getNodeId())) {
            if (apexCount != 0) {
                // A different or ambiguous skill snapshot is a conflict, not a
                // request to silently move the permanent attunement.
                rejectExclusive(player);
                return false;
            }
            combo.clearApexElement();
        }
        if (combo.getUnlockedApexElement() != ApexElement.NONE || skills.isUnlocked(node.getId())
                || hasOtherApexUnlock(skills, node)) {
            rejectExclusive(player);
            return false;
        }

        int diamonds = countItems(player, stack -> stack.is(Items.DIAMOND));
        int hearts = countItems(player, ApexComboManager::isVoidHeart);
        if (hearts < 1) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.apex_heart_required"), true);
            return false;
        }
        if (diamonds < DIAMOND_COST) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.apex_diamonds_required", DIAMOND_COST), true);
            return false;
        }
        if (!SkillTree.canUnlock(node, skills, diamonds)) {
            return false;
        }

        // All checks and the complete transaction run on the server thread. Keep
        // a rollback snapshot so a failed skill/capability update cannot consume
        // the heart or diamonds and leave a partially attuned player.
        SkillData skillsBefore = new SkillDataImpl();
        skillsBefore.copyFrom(skills);
        ComboData comboBefore = new ComboDataImpl();
        comboBefore.copyFrom(combo);
        List<ItemStack> inventoryBefore = snapshotInventory(player);
        List<ItemStack> craftingBefore = snapshot(player.inventoryMenu.getCraftSlots());
        try {
            if (!consume(player, ApexComboManager::isVoidHeart, 1)
                    || !consume(player, stack -> stack.is(Items.DIAMOND), DIAMOND_COST)) {
                rollbackPurchase(player, skills, skillsBefore, combo, comboBefore,
                        inventoryBefore, craftingBefore);
                return false;
            }
            skills.unlock(node.getId());
            if (!combo.unlockApexElement(element) || !skills.isUnlocked(node.getId())
                    || combo.getUnlockedApexElement() != element) {
                rollbackPurchase(player, skills, skillsBefore, combo, comboBefore,
                        inventoryBefore, craftingBefore);
                player.displayClientMessage(Component.translatable(
                        "message.magiciancraft.apex_exclusive"), true);
                return false;
            }
        } catch (RuntimeException exception) {
            rollbackPurchase(player, skills, skillsBefore, combo, comboBefore,
                    inventoryBefore, craftingBefore);
            throw exception;
        }
        player.inventoryMenu.broadcastChanges();
        SkillNetwork.sync(player, skills);
        SkillNetwork.syncMana(player, skills, true);
        SkillNetwork.syncCombo(player, combo);
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.apex_unlocked", Component.translatable(element.getTitleKey()))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        return true;
    }

    private static boolean hasOtherApexUnlock(SkillData skills, SkillNode requested) {
        for (String id : skills.getUnlockedSkills()) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isApex() && node != requested) {
                return true;
            }
        }
        return false;
    }

    private static void rejectExclusive(ServerPlayer player) {
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.apex_exclusive").withStyle(ChatFormatting.RED), true);
    }

    /** Migrates a persisted single Apex skill unlock into the combo capability. */
    public static void reconcileAttunement(ServerPlayer player) {
        if (player == null) {
            return;
        }
        SkillData skills = SkillCapabilities.get(player).orElse(null);
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (skills == null || combo == null) {
            return;
        }
        ApexElement current = combo.getUnlockedApexElement();
        int apexCount = SkillTree.countApexUnlocks(skills.getUnlockedSkills());
        ApexElement unlocked = apexCount == 1 ? getOnlyApexElement(skills) : ApexElement.NONE;
        if (apexCount > 1) {
            // Never choose whichever corrupt entry happened to be visited first.
            combo.clearApexElement();
        } else if (unlocked == ApexElement.NONE) {
            // A combo attunement without its skill unlock is stale.
            combo.clearApexElement();
        } else if (current != ApexElement.NONE && current != unlocked) {
            // Conflicting valid-looking snapshots must not cause a silent
            // element switch. Activation rejects this mismatch as well.
            SkillNetwork.syncCombo(player, combo);
            return;
        } else if (current == ApexElement.NONE) {
            combo.unlockApexElement(unlocked);
        }
        SkillNetwork.syncCombo(player, combo);
    }

    private static ApexElement getOnlyApexElement(SkillData skills) {
        ApexElement found = ApexElement.NONE;
        int count = 0;
        for (String id : skills.getUnlockedSkills()) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isApex()) {
                count++;
                found = getApexElement(node);
            }
        }
        return count == 1 ? found : ApexElement.NONE;
    }

    /** Validates and starts a combo; no charge or unlock state is client-controlled. */
    public static boolean activate(ServerPlayer player, SkillData skills, ComboData combo,
                                   int keyCode) {
        if (player == null || skills == null || combo == null
                || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || keyCode <= 0
                || skills.getAbilityKeybinds().getOrDefault(ApexComboKeybinds.ID, 0) != keyCode
                || combo.getUnlockedApexElement() == ApexElement.NONE
                || SkillTree.countApexUnlocks(skills.getUnlockedSkills()) != 1
                || getOnlyApexElement(skills) != combo.getUnlockedApexElement()
                || !skills.isUnlocked(combo.getUnlockedApexElement().getNodeId())
                || combo.getCharge() < ComboRules.MAX_CHARGE
                || ApexComboSequence.isActive(player.getUUID())) {
            return false;
        }
        ApexElement element = combo.getUnlockedApexElement();
        List<LivingEntity> targets = findTargets(player);
        if (!ApexComboSequence.start(player, element, targets)) {
            return false;
        }
        combo.setCharge(0.0F);
        combo.setTicksSinceSpellDamage(0);
        SkillNetwork.syncCombo(player, combo);
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.apex_activated", Component.translatable(element.getTitleKey()))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        return true;
    }

    /** Selects hostile living entities inside a spherical, not merely box-shaped, radius. */
    public static List<LivingEntity> findTargets(ServerPlayer player) {
        List<LivingEntity> result = new ArrayList<>();
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return result;
        }
        double radiusSqr = TARGET_RADIUS * TARGET_RADIUS;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(TARGET_RADIUS), entity ->
                        entity != player && entity.isAlive() && !entity.isRemoved()
                                && isHostile(entity)
                                && player.position().distanceToSqr(entity.position()) <= radiusSqr)) {
            result.add(entity);
        }
        return result;
    }

    public static boolean isHostile(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (entity instanceof Enemy || entity.getTags().contains("Enemy")
                || entity.getTags().contains("enemy")
                || entity.getPersistentData().getBoolean("Enemy")
                || BossProtection.isBoss(entity)) {
            return true;
        }
        if (entity instanceof Mob mob) {
            return mob.getType().getCategory() == MobCategory.MONSTER
                    || NightInvasionManager.isCorrupted(mob);
        }
        return false;
    }

    public static boolean isVoidHeart(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(MagicianItems.VOID_HEART.get());
    }

    private static int countItems(ServerPlayer player, Predicate<ItemStack> predicate) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && predicate.test(stack)) {
                count += stack.getCount();
            }
        }
        Container craftingSlots = player.inventoryMenu.getCraftSlots();
        for (int slot = 0; slot < craftingSlots.getContainerSize(); slot++) {
            ItemStack stack = craftingSlots.getItem(slot);
            if (!stack.isEmpty() && predicate.test(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static boolean consume(ServerPlayer player, Predicate<ItemStack> predicate, int amount) {
        int remaining = amount;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && remaining > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty() || !predicate.test(stack)) {
                continue;
            }
            int removed = Math.min(remaining, stack.getCount());
            stack.shrink(removed);
            remaining -= removed;
        }
        Container craftingSlots = player.inventoryMenu.getCraftSlots();
        for (int slot = 0; slot < craftingSlots.getContainerSize() && remaining > 0; slot++) {
            ItemStack stack = craftingSlots.getItem(slot);
            if (stack.isEmpty() || !predicate.test(stack)) {
                continue;
            }
            int removed = Math.min(remaining, stack.getCount());
            stack.shrink(removed);
            remaining -= removed;
        }
        return remaining == 0;
    }

    private static List<ItemStack> snapshotInventory(ServerPlayer player) {
        List<ItemStack> result = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            result.add(player.getInventory().getItem(slot).copy());
        }
        return result;
    }

    private static List<ItemStack> snapshot(Container stacks) {
        List<ItemStack> result = new ArrayList<>();
        for (int slot = 0; slot < stacks.getContainerSize(); slot++) {
            result.add(stacks.getItem(slot).copy());
        }
        return result;
    }

    private static void rollbackPurchase(ServerPlayer player, SkillData skills,
                                         SkillData skillsBefore, ComboData combo,
                                         ComboData comboBefore, List<ItemStack> inventoryBefore,
                                         List<ItemStack> craftingBefore) {
        skills.copyFrom(skillsBefore);
        combo.copyFrom(comboBefore);
        for (int slot = 0; slot < inventoryBefore.size(); slot++) {
            player.getInventory().setItem(slot, inventoryBefore.get(slot).copy());
        }
        Container craftingSlots = player.inventoryMenu.getCraftSlots();
        for (int slot = 0; slot < craftingSlots.getContainerSize() && slot < craftingBefore.size(); slot++) {
            craftingSlots.setItem(slot, craftingBefore.get(slot).copy());
        }
        player.inventoryMenu.broadcastChanges();
    }
}
