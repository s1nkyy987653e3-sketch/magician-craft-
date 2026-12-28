package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
    void legacyArsenalNodeMigratesToUnifiedTierTwo() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("mining_abilities_4"));
        tag.put("UnlockedSkills", ids);
        data.deserializeNBT(tag);
        assertEquals(2, data.getTelekinesisTier());
        assertTrue(data.isUnlocked("mining_abilities_2"));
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

        assertChain(new SkillNode[] {
                SkillNode.MANA_MAX_1, SkillNode.MANA_MAX_2, SkillNode.MANA_MAX_3,
                SkillNode.MANA_MAX_4, SkillNode.MANA_MAX_5}, new int[][] {
                {-22, -88}, {-22, -110}, {-22, -132}, {-22, -154}, {-22, -176}}, 0x2E7D32);
        assertChain(new SkillNode[] {
                SkillNode.MANA_REGEN_1, SkillNode.MANA_REGEN_2, SkillNode.MANA_REGEN_3,
                SkillNode.MANA_REGEN_4, SkillNode.MANA_REGEN_5}, new int[][] {
                {22, -88}, {22, -110}, {22, -132}, {22, -154}, {22, -176}}, 0x00838F);

        assertChain(new SkillNode[] {
                SkillNode.CHAR_SPEED_1, SkillNode.CHAR_SPEED_2, SkillNode.CHAR_SPEED_3},
                new int[][] {{-22, 88}, {-22, 110}, {-22, 132}}, 0x8E24AA);
        assertChain(new SkillNode[] {
                SkillNode.CHAR_JUMP_1, SkillNode.CHAR_JUMP_2, SkillNode.CHAR_JUMP_3},
                new int[][] {{0, 88}, {0, 110}, {0, 132}}, 0x424242);
        assertChain(new SkillNode[] {
                SkillNode.CHAR_PERKS_1, SkillNode.CHAR_PERKS_2, SkillNode.CHAR_PERKS_3},
                new int[][] {{22, 88}, {22, 110}, {22, 132}}, 0xFFF176);

        assertCombatChain(SkillNode.COMBAT_FIST_1, SkillNode.COMBAT_FIST_2,
                SkillNode.COMBAT_FIST_3, SkillNode.COMBAT_FIST_4, -33, 0xC62828);
        assertCombatChain(SkillNode.COMBAT_LEVITATION_1, SkillNode.COMBAT_LEVITATION_2,
                SkillNode.COMBAT_LEVITATION_3, SkillNode.COMBAT_LEVITATION_4, -11, 0x7CB342);
        assertCombatChain(SkillNode.COMBAT_SLAM_1, SkillNode.COMBAT_SLAM_2,
                SkillNode.COMBAT_SLAM_3, SkillNode.COMBAT_SLAM_4, 11, 0x4FC3F7);
        assertCombatChain(SkillNode.COMBAT_INCINERATION_1, SkillNode.COMBAT_INCINERATION_2,
                SkillNode.COMBAT_INCINERATION_3, SkillNode.COMBAT_INCINERATION_4, 33, 0x795548);

        assertChain(new SkillNode[] {
                SkillNode.MINING_SPEED_1, SkillNode.MINING_SPEED_2,
                SkillNode.MINING_SPEED_3, SkillNode.MINING_SPEED_4}, new int[][] {
                {88, -22}, {110, -22}, {132, -22}, {154, -22}}, 0x9FA8DA);
        assertNode(SkillNode.MINING_ABILITIES_1, 88, 0, 0x00838F, 1);
        assertNode(SkillNode.MINING_ABILITIES_2, 110, 0, 0x00838F, 2);
        assertNode(SkillNode.MINING_ABILITIES_3, 132, 0, 0x00838F, 4);
        assertEquals(1, SkillNode.MINING_ABILITIES_2.getTier());
        assertEquals(10, SkillNode.MINING_ABILITIES_2.getCost(1));
        Set<String> tierOne = new HashSet<>(Set.of(
                SkillTree.ROOT_ID, SkillNode.MINING_ROOT.getId(),
                SkillNode.MINING_ABILITIES_1.getId(), SkillNode.MINING_ABILITIES_2.getId()));
        assertTrue(SkillTree.canUnlock(SkillNode.MINING_ABILITIES_2, tierOne, 10, 1));
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_ABILITIES_2, tierOne, 9, 1));
        assertFalse(SkillTree.canUnlock(SkillNode.MINING_ABILITIES_2, tierOne, 10, 2));
        assertChain(new SkillNode[] {
                SkillNode.MINING_HARDNESS_1, SkillNode.MINING_HARDNESS_2,
                SkillNode.MINING_HARDNESS_3, SkillNode.MINING_HARDNESS_4}, new int[][] {
                {88, 22}, {110, 22}, {132, 22}, {154, 22}}, 0xD7CCC8);

        assertEquals(51, SkillNode.all().size());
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
    void gridPositionsAreUniqueAndCombatHasSixteenNodes() {
        Set<String> positions = new HashSet<>();
        int combatNodes = 0;
        for (SkillNode node : SkillNode.all()) {
            assertTrue(positions.add(node.getX() + "," + node.getY()), node.getId());
            if (node.getCategory() == SkillCategory.COMBAT && node != SkillNode.COMBAT_ROOT) {
                combatNodes++;
            }
        }
        assertEquals(16, combatNodes);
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
    void radialLayoutsAndUnifiedTierRoundTrip() {
        SkillDataImpl original = new SkillDataImpl();
        original.setTelekinesisTier(2);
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
