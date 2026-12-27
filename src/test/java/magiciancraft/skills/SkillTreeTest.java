package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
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
    void prerequisitesAndCostAreEnforced() {
        Set<String> unlocked = new HashSet<>();
        unlocked.add(SkillTree.ROOT_ID);

        assertTrue(SkillTree.canUnlock(SkillNode.MANA_ROOT, unlocked, 0));
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));

        unlocked.add(SkillNode.MANA_ROOT.getId());
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 0));
        assertTrue(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));

        unlocked.add(SkillNode.MANA_MAX_1.getId());
        assertTrue(SkillTree.canUnlock(SkillNode.MANA_MAX_2, unlocked, 1));
        assertFalse(SkillTree.canUnlock(SkillNode.MANA_MAX_1, unlocked, 1));
        assertFalse(SkillTree.canUnlock("not_a_skill", unlocked, 100));
    }

    @Test
    void nbtRoundTripPreservesStateAndRepairsMissingRoot() {
        SkillDataImpl original = new SkillDataImpl();
        original.addPoints(7);
        original.unlock(SkillNode.CHAR_SPEED.getId());

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(7, loaded.getSkillPoints());
        assertTrue(loaded.isUnlocked(SkillNode.CHAR_SPEED.getId()));
        assertTrue(loaded.isUnlocked(SkillTree.ROOT_ID));

        loaded.deserializeNBT(new CompoundTag());
        assertEquals(0, loaded.getSkillPoints());
        assertTrue(loaded.isUnlocked(SkillTree.ROOT_ID));
    }

    @Test
    void sketchLayoutHasExactCoordinatesAndColors() {
        assertNode(SkillNode.ROOT, 0, 0, 0xFFD700);
        assertNode(SkillNode.COMBAT_ROOT, -80, 5, 0xFF8C00);
        assertNode(SkillNode.MANA_ROOT, 80, -40, 0xFF8C00);
        assertNode(SkillNode.CHAR_ROOT, -15, 70, 0xFF8C00);
        assertNode(SkillNode.MINING_ROOT, 100, 10, 0xFF8C00);

        assertChain(new SkillNode[] {
                SkillNode.COMBAT_FIST_1, SkillNode.COMBAT_FIST_2, SkillNode.COMBAT_FIST_3,
                SkillNode.COMBAT_FIST_4, SkillNode.COMBAT_FIST_5}, new int[][] {
                {-120, -25}, {-145, -55}, {-165, -85}, {-200, -100}, {-210, -140}}, 0xC62828);
        assertChain(new SkillNode[] {
                SkillNode.COMBAT_LEVITATION_1, SkillNode.COMBAT_LEVITATION_2, SkillNode.COMBAT_LEVITATION_3,
                SkillNode.COMBAT_LEVITATION_4, SkillNode.COMBAT_LEVITATION_5}, new int[][] {
                {-130, -10}, {-170, -10}, {-205, -25}, {-240, -35}, {-270, -45}}, 0x7CB342);
        assertChain(new SkillNode[] {
                SkillNode.COMBAT_SLAM_1, SkillNode.COMBAT_SLAM_2, SkillNode.COMBAT_SLAM_3,
                SkillNode.COMBAT_SLAM_4, SkillNode.COMBAT_SLAM_5}, new int[][] {
                {-115, 35}, {-145, 70}, {-175, 100}, {-195, 140}, {-210, 175}}, 0x4FC3F7);
        assertChain(new SkillNode[] {
                SkillNode.COMBAT_INCINERATION_1, SkillNode.COMBAT_INCINERATION_2, SkillNode.COMBAT_INCINERATION_3,
                SkillNode.COMBAT_INCINERATION_4, SkillNode.COMBAT_INCINERATION_5}, new int[][] {
                {-95, 50}, {-100, 95}, {-110, 140}, {-125, 180}, {-130, 225}}, 0x795548);

        assertChain(new SkillNode[] {
                SkillNode.MANA_MAX_1, SkillNode.MANA_MAX_2, SkillNode.MANA_MAX_3,
                SkillNode.MANA_MAX_4, SkillNode.MANA_MAX_5}, new int[][] {
                {70, -85}, {60, -125}, {55, -170}, {45, -210}, {55, -255}}, 0x2E7D32);
        assertChain(new SkillNode[] {
                SkillNode.MANA_REGEN_1, SkillNode.MANA_REGEN_2, SkillNode.MANA_REGEN_3,
                SkillNode.MANA_REGEN_4, SkillNode.MANA_REGEN_5}, new int[][] {
                {120, -65}, {145, -95}, {160, -140}, {185, -180}, {205, -220}}, 0x00838F);

        assertNode(SkillNode.CHAR_SPEED, -45, 105, 0x8E24AA);
        assertNode(SkillNode.CHAR_JUMP, -15, 125, 0x424242);
        assertNode(SkillNode.CHAR_ABILITIES_1, 20, 100, 0xFFF176);

        // The three existing mining nodes fill the upper offshoot in order.
        assertNode(SkillNode.MINING_SPEED, 130, -5, 0x9FA8DA);
        assertNode(SkillNode.MINING_ABILITIES_1, 155, -20, 0x9FA8DA);
        assertNode(SkillNode.MINING_HARDNESS_1, 180, -20, 0x9FA8DA);
    }

    @Test
    void sketchLayoutHasUniquePositionsAndTierMetadata() {
        Set<String> positions = new HashSet<>();
        for (SkillNode node : SkillNode.all()) {
            assertTrue(positions.add(node.getX() + "," + node.getY()), node.getId());
        }
        assertEquals(5, SkillNode.COMBAT_LEVITATION_5.getTier());
        assertEquals(0, SkillNode.COMBAT_ROOT.getTier());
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

    private static void assertChain(SkillNode[] nodes, int[][] positions, int color) {
        assertEquals(positions.length, nodes.length);
        for (int i = 0; i < nodes.length; i++) {
            assertNode(nodes[i], positions[i][0], positions[i][1], color);
        }
    }

    private static void assertNode(SkillNode node, int x, int y, int color) {
        assertEquals(x, node.getX(), node.getId());
        assertEquals(y, node.getY(), node.getId());
        assertEquals(x, node.getGridX(), node.getId());
        assertEquals(y, node.getGridY(), node.getId());
        assertEquals(color, node.getColor(), node.getId());
    }
}
