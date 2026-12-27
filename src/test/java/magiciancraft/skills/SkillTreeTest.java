package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
    void organicLayoutHasUniquePositionsAndTierMetadata() {
        Set<String> positions = new HashSet<>();
        for (SkillNode node : SkillNode.all()) {
            assertTrue(positions.add(node.getGridX() + "," + node.getGridY()), node.getId());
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
}
