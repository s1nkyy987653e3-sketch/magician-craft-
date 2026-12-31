package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillTreeTest {
    @Test
    void rootIsAutomaticallyUnlocked() {
        assertTrue(SkillTree.isUnlocked(SkillNode.ROOT, Set.of()));
        assertFalse(SkillTree.canUnlock(SkillNode.ROOT, Set.of(), 100));
    }

    @Test
    void prerequisitesAndVariableCostsAreEnforced() {
        Set<String> unlocked = new HashSet<>();
        unlocked.add(SkillTree.ROOT_ID);

        assertTrue(SkillTree.canUnlock(SkillNode.MANA_ROOT, unlocked, 0));
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));

        unlocked.add(SkillNode.MANA_ROOT.getId());
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 0));
        assertTrue(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));

        unlocked.add(SkillNode.MANA_MAX_1.getId());
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_2, unlocked, 1));
        assertTrue(SkillTree.canUnlock(SkillNode.MANA_MAX_2, unlocked, 2));
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));
        assertFalse(SkillTree.canUnlock("not_a_skill", unlocked, 100));
    }

    @Test
    void nbtRoundTripPreservesStateAndRepairsMissingRoot() {
        SkillDataImpl original = new SkillDataImpl();
        original.addPoints(7);
        original.unlock(SkillNode.CHAR_SPEED.getId());
        original.setMiningAbilitySelection(2);

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(7, loaded.getSkillPoints());
        assertTrue(loaded.isUnlocked(SkillNode.CHAR_SPEED.getId()));
        assertTrue(loaded.isUnlocked(SkillTree.ROOT_ID));
        assertEquals(2, loaded.getMiningAbilitySelection());

        loaded.deserializeNBT(new CompoundTag());
        assertEquals(0, loaded.getSkillPoints());
        assertTrue(loaded.isUnlocked(SkillTree.ROOT_ID));
    }

    @Test
    void oldSaveIdsAreCanonicalized() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        for (String id : new String[] {
                "mining_speed", "combat_fist_5", "combat_levitation_5",
                "combat_slam_5", "combat_incineration_5", "combat_damage",
                "combat_abilities_1", "char_speed", "char_jump", "char_abilities_1"}) {
            ids.add(StringTag.valueOf(id));
        }
        tag.put("UnlockedSkills", ids);
        data.deserializeNBT(tag);

        assertTrue(data.isUnlocked("mining_speed_1"));
        assertTrue(data.isUnlocked("combat_fist_4"));
        assertTrue(data.isUnlocked("combat_levitation_4"));
        assertTrue(data.isUnlocked("combat_slam_4"));
        assertTrue(data.isUnlocked("combat_incineration_4"));
        assertTrue(data.isUnlocked("combat_fist_1"));
        assertTrue(data.isUnlocked("char_speed_1"));
        assertTrue(data.isUnlocked("char_jump_1"));
        assertTrue(data.isUnlocked("char_perks_1"));
        assertTrue(data.isUnlocked("combat_root"));
        assertTrue(data.isUnlocked("mining_root"));
        assertTrue(data.isUnlocked("char_root"));
        assertFalse(data.getUnlockedSkills().contains("mining_speed"));
        assertFalse(data.getUnlockedSkills().contains("combat_fist_5"));
    }

    @Test
    void legacyFlightDoesNotGrantTheNewDoubleJumpTier() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("char_flight"));
        tag.put("UnlockedSkills", ids);
        data.deserializeNBT(tag);
        assertTrue(data.isUnlocked("char_flight"));
        assertFalse(data.isUnlocked("char_double_jump_2"));
    }

    @Test
    void legacyArsenalNodeMigratesToExplicitChain() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("mining_abilities_4"));
        tag.put("UnlockedSkills", ids);
        data.deserializeNBT(tag);
        assertEquals(2, data.getTelekinesisTier());
        assertTrue(data.isUnlocked("mining_quarry"));
        assertTrue(data.isUnlocked("mining_arsenal"));
        assertFalse(data.isUnlocked("mining_megalith"));
        assertFalse(data.getUnlockedSkills().contains("mining_abilities_4"));
    }

    @Test
    void tierChecksAcceptLegacyAliasesWithoutTreatingThemAsCanonicalIds() {
        assertTrue(SkillTree.isUnlocked(SkillNode.MINING_SPEED_1, Set.of("mining_speed")));
        assertTrue(SkillTree.isUnlocked(SkillNode.COMBAT_FIST_4, Set.of("combat_fist_5")));
        assertFalse(SkillTree.isUnlocked(SkillNode.MINING_SPEED_2, Set.of("mining_speed")));
    }

    @Test
    void minimalistGridHasExactCoordinatesColorsAndCosts() {
        assertNode(SkillNode.ROOT, 0, 0, 0xFFD700, 0);
        assertNode(SkillNode.MANA_ROOT, 0, -66, 0xFF8C00, 0);
        assertNode(SkillNode.CHAR_ROOT, 0, 66, 0xFF8C00, 0);
        assertNode(SkillNode.COMBAT_ROOT, -66, 0, 0xFF8C00, 0);
        assertNode(SkillNode.MINING_ROOT, 66, 0, 0xFF8C00, 0);
        assertNode(SkillNode.MINING_ARCHITECTURE, 66, 66, 0x5C6BC0, 3);

        assertChain(new SkillNode[] {
                SkillNode.MANA_MAX_1, SkillNode.MANA_MAX_2, SkillNode.MANA_MAX_3,
                SkillNode.MANA_MAX_4, SkillNode.MANA_MAX_5}, new int[][] {
                {-22, -88}, {-22, -110}, {-22, -132}, {-22, -154}, {-22, -176}}, 0x2E7D32);
        assertChain(new SkillNode[] {
                SkillNode.MANA_REGEN_1, SkillNode.MANA_REGEN_2, SkillNode.MANA_REGEN_3,
                SkillNode.MANA_REGEN_4, SkillNode.MANA_REGEN_5}, new int[][] {
                {22, -88}, {22, -110}, {22, -132}, {22, -154}, {22, -176}}, 0x00838F);
        assertChain(new SkillNode[] {
                SkillNode.MANA_SHIELD_1, SkillNode.MANA_SHIELD_2, SkillNode.MANA_SHIELD_3},
                new int[][] {{44, -88}, {44, -110}, {44, -132}}, 0x00BCD4);

        assertChain(new SkillNode[] {
                SkillNode.CHAR_SPEED_1, SkillNode.CHAR_SPEED_2, SkillNode.CHAR_SPEED_3},
                new int[][] {{-22, 88}, {-22, 110}, {-22, 132}}, 0x8E24AA);
        assertNode(SkillNode.CHAR_DASH, 22, 88, 0xFFF176, 1);
        assertNode(SkillNode.CHAR_SOFT_LANDING, 22, 110, 0xFFF176, 2);
        assertNode(SkillNode.CHAR_DOUBLE_JUMP, 22, 132, 0xFFF176, 3);
        assertNode(SkillNode.CHAR_DOUBLE_JUMP_2, 22, 154, 0xFFF176, 4);
        assertNode(SkillNode.CHAR_FLIGHT, 22, 176, 0xFFF176, 4);

        assertCombatChain(SkillNode.COMBAT_FIST_1, SkillNode.COMBAT_FIST_2,
                SkillNode.COMBAT_FIST_3, SkillNode.COMBAT_FIST_4, -33, 0xC62828);
        assertCombatChain(SkillNode.COMBAT_LEVITATION_1, SkillNode.COMBAT_LEVITATION_2,
                SkillNode.COMBAT_LEVITATION_3, SkillNode.COMBAT_LEVITATION_4, -11, 0x7CB342);
        assertCombatChain(SkillNode.COMBAT_SLAM_1, SkillNode.COMBAT_SLAM_2,
                SkillNode.COMBAT_SLAM_3, SkillNode.COMBAT_SLAM_4, 11, 0x4FC3F7);
        assertCombatChain(SkillNode.COMBAT_INCINERATION_1, SkillNode.COMBAT_INCINERATION_2,
                SkillNode.COMBAT_INCINERATION_3, SkillNode.COMBAT_INCINERATION_4, 33, 0x795548);

        assertNode(SkillNode.COMBAT_MANA_BLADE, -88, 55, 0x00BCD4, 2);
        assertNode(SkillNode.COMBAT_FROST_NOVA, -110, 55, 0x64B5F6, 3);
        assertEquals(SkillNode.COMBAT_MANA_BLADE.getId(), SkillNode.COMBAT_FROST_NOVA.getParentId());

        assertChain(new SkillNode[] {
                SkillNode.MINING_SPEED_1, SkillNode.MINING_SPEED_2,
                SkillNode.MINING_SPEED_3, SkillNode.MINING_SPEED_4}, new int[][] {
                {88, -22}, {110, -22}, {132, -22}, {154, -22}}, 0x9FA8DA);
        assertNode(SkillNode.MINING_BRUTE_FORCE, 66, 44, 0xEF6C00, 1);
        assertNode(SkillNode.MINING_TITAN_SLAM, 88, 44, 0xEF6C00, 1);
        assertNode(SkillNode.MINING_RAPID_FISTS, 110, 44, 0xEF6C00, 4);
        assertNode(SkillNode.MINING_QUARRY, 88, 0, 0x00838F, 2);
        assertNode(SkillNode.MINING_ARSENAL, 110, 0, 0x00838F, 10);
        assertNode(SkillNode.MINING_MEGALITH, 132, 0, 0xFFB300, 10);
        assertEquals(1, SkillNode.MINING_QUARRY.getTier());
        assertEquals(2, SkillNode.MINING_ARSENAL.getTier());
        assertEquals(0, SkillNode.MINING_MEGALITH.getTier());
        assertEquals(1, SkillNode.MINING_MEGALITH_1.getTier());
        assertEquals(2, SkillNode.MINING_MEGALITH_2.getTier());
        assertEquals(10, SkillNode.MINING_ARSENAL.getCost(99));

        Set<String> quarryUnlocked = new HashSet<>(Set.of(
                SkillTree.ROOT_ID, SkillNode.MINING_ROOT.getId(), SkillNode.MINING_QUARRY.getId()));
        assertTrue(SkillTree.canUnlock(SkillNode.MINING_ARSENAL, quarryUnlocked, 10));
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_ARSENAL, quarryUnlocked, 9));
        quarryUnlocked.add(SkillNode.MINING_ARSENAL.getId());
        assertTrue(SkillTree.canUnlock(SkillNode.MINING_MEGALITH, quarryUnlocked, 10));
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_MEGALITH,
                Set.of(SkillTree.ROOT_ID, SkillNode.MINING_ROOT.getId(),
                        SkillNode.MINING_QUARRY.getId()), 100));
        assertChain(new SkillNode[] {
                SkillNode.MINING_HARDNESS_1, SkillNode.MINING_HARDNESS_2,
                SkillNode.MINING_HARDNESS_3, SkillNode.MINING_HARDNESS_4}, new int[][] {
                {88, 22}, {110, 22}, {132, 22}, {154, 22}}, 0xD7CCC8);

        assertEquals(63, SkillNode.all().size());
        assertEquals(1, SkillNode.all().stream().filter(node -> node == SkillNode.MANA_SHIELD).count());
        assertEquals(1, SkillNode.all().stream().filter(node -> node == SkillNode.TELEKINESIS).count());
        assertTrue(SkillNode.all().stream().noneMatch(node -> node == SkillNode.MANA_SHIELD_1
                || node == SkillNode.MANA_SHIELD_2 || node == SkillNode.MANA_SHIELD_3
                || node == SkillNode.MINING_QUARRY || node == SkillNode.MINING_ARSENAL));
        assertTrue(SkillNode.all().stream().noneMatch(node -> node.getX() == 154 && node.getY() == 0));
        assertEquals(1, SkillNode.MANA_MAX_1.getCost());
        assertEquals(2, SkillNode.MANA_MAX_2.getCost());
        assertEquals(3, SkillNode.MANA_MAX_3.getCost());
        assertEquals(4, SkillNode.MANA_MAX_4.getCost());
        assertEquals(5, SkillNode.MANA_MAX_5.getCost());
        assertEquals(5, SkillNode.COMBAT_INCINERATION_4.getCost());
        assertEquals(5, SkillNode.MINING_HARDNESS_4.getCost());
    }

    @Test
    void gridPositionsAreUniqueAndCombatHasTwentyOneNodes() {
        Set<String> positions = new HashSet<>();
        int combatNodes = 0;
        for (SkillNode node : SkillNode.all()) {
            assertTrue(positions.add(node.getX() + "," + node.getY()), node.getId());
            if (node.getCategory() == SkillCategory.COMBAT && node != SkillNode.COMBAT_ROOT) {
                combatNodes++;
            }
        }
        assertEquals(21, combatNodes);
        assertEquals(4, SkillNode.COMBAT_LEVITATION_4.getTier());
        assertEquals(0, SkillNode.COMBAT_ROOT.getTier());
    }

    @Test
    void magicStanceDefaultsPersistsAndCopies() {
        SkillDataImpl original = new SkillDataImpl();
        assertEquals(MagicStance.MINING, original.getMagicStance());
        original.setMagicStance(MagicStance.COMBAT);

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(MagicStance.COMBAT, loaded.getMagicStance());
        SkillDataImpl copied = new SkillDataImpl();
        copied.copyFrom(loaded);
        assertEquals(MagicStance.COMBAT, copied.getMagicStance());

        loaded.deserializeNBT(new CompoundTag());
        assertEquals(MagicStance.MINING, loaded.getMagicStance());
    }

    @Test
    void radialLayoutsAndExplicitTierRoundTrip() {
        SkillDataImpl original = new SkillDataImpl();
        original.unlock("mining_arsenal");
        List<String> miningWheel = new ArrayList<>(original.getRadialWheel(MagicStance.MINING));
        miningWheel.set(0, "");
        miningWheel.set(7, "rapid_fists");
        original.setRadialWheel(MagicStance.MINING, miningWheel);
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(2, loaded.getTelekinesisTier());
        assertEquals(miningWheel, loaded.getRadialWheel(MagicStance.MINING));
        assertEquals(original.getRadialWheel(MagicStance.COMBAT),
                loaded.getRadialWheel(MagicStance.COMBAT));
    }

    @Test
    void characterAbilitiesHaveSeparateProgressionNodes() {
        assertEquals("char_dash", SkillNode.CHAR_DASH.getId());
        assertEquals("char_soft_landing", SkillNode.CHAR_SOFT_LANDING.getId());
        assertEquals("char_double_jump", SkillNode.CHAR_DOUBLE_JUMP.getId());
        assertEquals("char_double_jump_2", SkillNode.CHAR_DOUBLE_JUMP_2.getId());
        assertEquals("char_flight", SkillNode.CHAR_FLIGHT.getId());
        assertEquals(SkillNode.CHAR_ROOT, SkillNode.CHAR_DASH.getParent());
        assertEquals(SkillNode.CHAR_DASH, SkillNode.CHAR_SOFT_LANDING.getParent());
        assertEquals(SkillNode.CHAR_SOFT_LANDING, SkillNode.CHAR_DOUBLE_JUMP.getParent());
        assertEquals(SkillNode.CHAR_DOUBLE_JUMP, SkillNode.CHAR_DOUBLE_JUMP_2.getParent());
        assertEquals(SkillNode.CHAR_DOUBLE_JUMP_2, SkillNode.CHAR_FLIGHT.getParent());
        assertEquals(1, SkillNode.CHAR_DASH.getCost());
        assertEquals(2, SkillNode.CHAR_SOFT_LANDING.getCost());
        assertEquals(3, SkillNode.CHAR_DOUBLE_JUMP.getCost());
        assertEquals(4, SkillNode.CHAR_DOUBLE_JUMP_2.getCost());
        assertEquals(4, SkillNode.CHAR_FLIGHT.getCost());
        assertEquals(RadialAbility.DASH, RadialAbility.byId("dash"));
        assertEquals(RadialAbility.DOUBLE_JUMP, RadialAbility.byId("double_jump"));
        assertEquals(RadialAbility.FLIGHT, RadialAbility.byId("flight"));
    }

    @Test
    void manaShieldTiersHaveExplicitCostsAndParentChain() {
        assertEquals(5, SkillNode.MANA_SHIELD_1.getCost());
        assertEquals(10, SkillNode.MANA_SHIELD_2.getCost());
        assertEquals(15, SkillNode.MANA_SHIELD_3.getCost());
        assertEquals(SkillNode.MANA_ROOT, SkillNode.MANA_SHIELD_1.getParent());
        assertEquals(SkillNode.MANA_SHIELD_1, SkillNode.MANA_SHIELD_2.getParent());
        assertEquals(SkillNode.MANA_SHIELD_2, SkillNode.MANA_SHIELD_3.getParent());
        assertEquals(1, SkillNode.MANA_SHIELD_1.getTier());
        assertEquals(2, SkillNode.MANA_SHIELD_2.getTier());
        assertEquals(3, SkillNode.MANA_SHIELD_3.getTier());
    }

    @Test
    void progressiveVisibilityDoesNotDependOnPurchasablePoints() {
        Set<String> unlocked = new HashSet<>(Set.of(SkillTree.ROOT_ID, SkillNode.CHAR_ROOT.getId()));
        assertTrue(SkillTree.isVisible(SkillNode.ROOT, unlocked, 0));
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DASH, unlocked, 0));
        assertFalse(SkillTree.canUnlock(SkillNode.CHAR_DASH, unlocked, 0));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_SOFT_LANDING, unlocked, 100));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_DOUBLE_JUMP, unlocked, 100));

        unlocked.add(SkillNode.CHAR_DASH.getId());
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DASH, unlocked, 0));
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_SOFT_LANDING, unlocked, 0));
        assertFalse(SkillTree.canUnlock(SkillNode.CHAR_SOFT_LANDING, unlocked, 1));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_DOUBLE_JUMP, unlocked, 100));

        unlocked.add(SkillNode.CHAR_SOFT_LANDING.getId());
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DOUBLE_JUMP, unlocked, 0));
        assertFalse(SkillTree.canUnlock(SkillNode.CHAR_DOUBLE_JUMP, unlocked, 2));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_FLIGHT, unlocked, 100));
    }

    @Test
    void purchasingParentImmediatelyRevealsOnlyDirectChildren() {
        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(SkillNode.CHAR_DASH.getCost());
        data.unlock(SkillNode.CHAR_ROOT.getId());
        Set<String> unlocked = new HashSet<>(data.getUnlockedSkills());
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DASH, unlocked, 0));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_SOFT_LANDING, unlocked, 0));
        assertTrue(SkillTree.canUnlock(SkillNode.CHAR_DASH, unlocked,
                data.getSkillPoints()));

        assertTrue(SkillManager.purchase(data, SkillNode.CHAR_DASH));
        unlocked = new HashSet<>(data.getUnlockedSkills());
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DASH, unlocked, 0));
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_SOFT_LANDING, unlocked, 0));
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_SPEED_1, unlocked, 0));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_DOUBLE_JUMP, unlocked, 0));
        assertEquals(0, data.getSkillPoints());
    }

    @Test
    void lockedParentHidesEntireDescendantSubtree() {
        Set<String> unlocked = Set.of(SkillTree.ROOT_ID);
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_ROOT, unlocked));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_DASH, unlocked));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_SOFT_LANDING, unlocked));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_DOUBLE_JUMP, unlocked));
        assertFalse(SkillTree.isVisible(SkillNode.CHAR_FLIGHT, unlocked));
    }

    @Test
    void savedTierCannotGrantExplicitNodes() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("mining_quarry"));
        tag.put("UnlockedSkills", ids);
        tag.putInt("TelekinesisTier", 3);
        data.deserializeNBT(tag);
        assertEquals(1, data.getTelekinesisTier());
        assertTrue(data.isUnlocked("mining_quarry"));
        assertFalse(data.isUnlocked("mining_arsenal"));
        assertFalse(data.isUnlocked("mining_megalith"));
    }

    @Test
    void physicalKeybindsAreUniqueBoundedAndPersistent() {
        SkillDataImpl data = new SkillDataImpl();
        data.setAbilityKeybind("dash", 65);
        data.setAbilityKeybind("flight", 65);
        assertEquals(0, data.getAbilityKeybinds().getOrDefault("dash", 0));
        assertEquals(65, data.getAbilityKeybinds().getOrDefault("flight", 0));
        data.setAbilityKeybind("flight", 65536);
        assertEquals(65, data.getAbilityKeybinds().getOrDefault("flight", 0));
        data.setAbilityKeybind("flight", -1);
        assertEquals(65, data.getAbilityKeybinds().getOrDefault("flight", 0));
        data.setAbilityKeybind("flight", 0);
        assertEquals(0, data.getAbilityKeybinds().getOrDefault("flight", 0));
        data.setAbilityKeybind("dash", 32);
        data.setAbilityKeybind("double_jump", 32);
        assertEquals(0, data.getAbilityKeybinds().getOrDefault("dash", 0));
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(data.serializeNBT());
        assertEquals(data.getAbilityKeybinds(), loaded.getAbilityKeybinds());
    }

    @Test
    void cloneCopyDoesNotAliasMutableState() {
        SkillDataImpl original = new SkillDataImpl();
        original.addPoints(3);
        original.unlock(SkillNode.COMBAT_ROOT.getId());
        SkillDataImpl copy = new SkillDataImpl();
        copy.copyFrom(original);

        original.addPoints(2);
        assertEquals(3, copy.getSkillPoints());
        assertTrue(copy.isUnlocked(SkillNode.COMBAT_ROOT.getId()));
    }

    @Test
    void canonicalHubsAndLegacyAliasesResolveToTheSameNodes() {
        assertEquals(SkillNode.MANA_ROOT, SkillNode.byId("mana_hub"));
        assertEquals(SkillNode.MINING_ROOT, SkillNode.byId("mining_hub"));
        assertEquals(SkillNode.CHAR_ROOT, SkillNode.byId("character_hub"));
        assertEquals(SkillNode.COMBAT_ROOT, SkillNode.byId("combat_hub"));
        assertEquals(SkillNode.CHAR_DASH, SkillNode.byId("char_abilities_1"));
        assertEquals(SkillNode.COMBAT_ROOT, SkillNode.byId("combat_abilities_1"));
        assertEquals(SkillNode.MINING_TITAN_SLAM, SkillNode.byId("mining_abilities_1"));
        assertEquals(SkillNode.MINING_QUARRY, SkillNode.byId("mining_abilities_2"));
        assertEquals(SkillNode.MINING_RAPID_FISTS, SkillNode.byId("mining_abilities_3"));
        assertEquals(SkillNode.MINING_ARSENAL, SkillNode.byId("mining_abilities_4"));
        assertTrue(SkillTree.isVisible(SkillNode.CHAR_DASH,
                Set.of("character_hub"), 0));
        assertTrue(SkillTree.isVisible(SkillNode.MINING_ARSENAL,
                Set.of("mining_root", "mining_abilities_2"), 0));
    }

    @Test
    void resetClearsUnlocksAndRefundsPurchasedNodeCosts() {
        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(3);
        data.unlock(SkillNode.MANA_ROOT.getId());
        data.spendPoints(SkillNode.MANA_MAX_1.getCost());
        data.unlock(SkillNode.MANA_MAX_1.getId());
        data.spendPoints(SkillNode.MANA_MAX_2.getCost());
        data.unlock(SkillNode.MANA_MAX_2.getId());
        assertEquals(0, data.getSkillPoints());

        assertEquals(3, data.resetSkills());
        assertEquals(3, data.getSkillPoints());
        assertTrue(data.isUnlocked(SkillTree.ROOT_ID));
        assertFalse(data.isUnlocked(SkillNode.MANA_ROOT.getId()));
        assertFalse(data.isUnlocked(SkillNode.MANA_MAX_1.getId()));
        assertEquals(0, data.getTelekinesisTier());
    }

    @Test
    void consolidatedNodesPurchaseSequentialLevelsAndRejectMaxedUpgrades() {
        SkillDataImpl shield = new SkillDataImpl();
        shield.addPoints(100);
        shield.unlock("mana_root");
        assertTrue(SkillManager.purchase(shield, SkillNode.MANA_SHIELD));
        assertEquals(1, shield.getSkillLevel("mana_shield"));
        assertEquals(95, shield.getSkillPoints());
        assertTrue(SkillManager.purchase(shield, SkillNode.MANA_SHIELD));
        assertEquals(2, shield.getSkillLevel("mana_shield"));
        assertEquals(85, shield.getSkillPoints());
        assertTrue(SkillManager.purchase(shield, SkillNode.MANA_SHIELD));
        assertEquals(3, shield.getSkillLevel("mana_shield"));
        assertEquals(70, shield.getSkillPoints());
        assertFalse(SkillManager.purchase(shield, SkillNode.MANA_SHIELD));
        assertEquals(70, shield.getSkillPoints());

        SkillDataImpl mining = new SkillDataImpl();
        mining.addPoints(100);
        mining.unlock("mining_root");
        assertTrue(SkillManager.purchase(mining, SkillNode.TELEKINESIS));
        assertEquals(1, mining.getSkillLevel("mining_telekinesis"));
        assertEquals(98, mining.getSkillPoints());
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_MEGALITH, mining));
        assertTrue(SkillManager.purchase(mining, SkillNode.TELEKINESIS));
        assertEquals(2, mining.getSkillLevel("mining_telekinesis"));
        assertEquals(88, mining.getSkillPoints());
        assertTrue(SkillTree.canUnlock(SkillNode.MINING_MEGALITH, mining));
        assertTrue(SkillManager.purchase(mining, SkillNode.MINING_MEGALITH));
        assertTrue(mining.isUnlocked("mining_megalith"));
        assertEquals(78, mining.getSkillPoints());
    }

    @Test
    void megalithSetSnapshotRequiresTelekinesisLevelTwo() {
        Set<String> unlocked = new HashSet<>(Set.of(
                SkillTree.ROOT_ID, "mining_root", "mining_telekinesis"));
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_MEGALITH, unlocked, 100,
                Map.of("mining_telekinesis", 1)));
        assertTrue(SkillTree.canUnlock(SkillNode.MINING_MEGALITH, unlocked, 100,
                Map.of("mining_telekinesis", 2)));
    }

    @Test
    void consolidatedLevelsSurviveNbtAndLegacyIdsMigrateWithoutDuplicates() {
        SkillDataImpl original = new SkillDataImpl();
        original.unlock("mana_shield");
        original.unlock("mana_shield");
        original.unlock("mining_telekinesis");
        original.unlock("mining_telekinesis");
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(2, loaded.getSkillLevel("mana_shield"));
        assertEquals(2, loaded.getSkillLevel("mining_telekinesis"));
        assertTrue(loaded.getUnlockedSkills().contains("mana_shield"));
        assertTrue(loaded.getUnlockedSkills().contains("mining_telekinesis"));
        assertFalse(loaded.getUnlockedSkills().contains("mana_shield_1"));
        assertFalse(loaded.getUnlockedSkills().contains("mining_quarry"));

        CompoundTag legacy = new CompoundTag();
        ListTag ids = new ListTag();
        for (String id : new String[] {"mana_shield_1", "mana_shield_2",
                "mining_quarry", "mining_arsenal"}) {
            ids.add(StringTag.valueOf(id));
        }
        legacy.put("UnlockedSkills", ids);
        SkillDataImpl migrated = new SkillDataImpl();
        migrated.deserializeNBT(legacy);
        assertEquals(2, migrated.getSkillLevel("mana_shield"));
        assertEquals(2, migrated.getSkillLevel("mining_telekinesis"));
        assertFalse(migrated.isUnlocked("mana_shield_3"));
        assertFalse(migrated.isUnlocked("mining_megalith"));
        assertFalse(migrated.getUnlockedSkills().contains("mana_shield_2"));
        assertFalse(migrated.getUnlockedSkills().contains("mining_arsenal"));
    }

    private static void assertCombatChain(SkillNode first, SkillNode second, SkillNode third,
                                          SkillNode fourth, int y, int color) {
        assertNode(first, -88, y, color, 1);
        assertNode(second, -110, y, color, 2);
        assertNode(third, -132, y, color, 3);
        int ultimateCost = first == SkillNode.COMBAT_INCINERATION_1 ? 5 : 4;
        assertNode(fourth, -154, y, color, ultimateCost);
    }

    private static void assertChain(SkillNode[] nodes, int[][] positions, int color) {
        assertEquals(positions.length, nodes.length);
        for (int i = 0; i < nodes.length; i++) {
            assertEquals(color, nodes[i].getColor(), nodes[i].getId());
            assertEquals(positions[i][0], nodes[i].getX(), nodes[i].getId());
            assertEquals(positions[i][1], nodes[i].getY(), nodes[i].getId());
        }
    }

    private static void assertNode(SkillNode node, int x, int y, int color, int cost) {
        assertEquals(x, node.getX(), node.getId());
        assertEquals(y, node.getY(), node.getId());
        assertEquals(x, node.getGridX(), node.getId());
        assertEquals(y, node.getGridY(), node.getId());
        assertEquals(color, node.getColor(), node.getId());
        assertEquals(cost, node.getCost(), node.getId());
    }
}
