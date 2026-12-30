package magiciancraft.skills;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiamondCatalystTest {
    @Test
    void catalystPricesBelongToTheRequestedLevelOnly() {
        assertEquals(1, SkillTree.getDiamondCost(SkillNode.CHAR_FLIGHT, 0));
        assertEquals(0, SkillTree.getDiamondCost(SkillNode.CHAR_FLIGHT, 1));

        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MINING_MEGALITH, 0));
        assertEquals(2, SkillTree.getDiamondCost(SkillNode.MINING_MEGALITH, 1));
        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MINING_MEGALITH, 2));

        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MANA_SHIELD, 1));
        assertEquals(1, SkillTree.getDiamondCost(SkillNode.MANA_SHIELD, 2));
        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MANA_SHIELD, 3));
        assertEquals(1, SkillTree.getDiamondCost(SkillNode.MANA_MEDITATION, 2));
        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MANA_MEDITATION, 3));
    }

    @Test
    void missingDiamondsDoNotSpendPointsOrAdvanceTheSkill() {
        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(100);
        data.unlock(SkillNode.MANA_ROOT.getId());

        // The first two shield levels have no catalyst requirement.
        assertTrue(SkillManager.purchase(data, SkillNode.MANA_SHIELD, 0));
        assertTrue(SkillManager.purchase(data, SkillNode.MANA_SHIELD, 0));
        assertEquals(2, data.getSkillLevel(SkillNode.MANA_SHIELD.getId()));
        int pointsBeforeFailedPurchase = data.getSkillPoints();

        assertFalse(SkillManager.purchase(data, SkillNode.MANA_SHIELD, 0));
        assertEquals(pointsBeforeFailedPurchase, data.getSkillPoints());
        assertEquals(2, data.getSkillLevel(SkillNode.MANA_SHIELD.getId()));

        assertTrue(SkillManager.purchase(data, SkillNode.MANA_SHIELD, 1));
        assertEquals(3, data.getSkillLevel(SkillNode.MANA_SHIELD.getId()));
        assertEquals(pointsBeforeFailedPurchase - 15, data.getSkillPoints());
        assertEquals(0, SkillTree.getDiamondCost(SkillNode.MANA_SHIELD, data));
    }

    @Test
    void snapshotAvailabilityIncludesDiamonds() {
        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(100);
        data.unlock(SkillNode.MANA_ROOT.getId());
        data.unlock(SkillNode.MANA_SHIELD.getId());
        data.unlock(SkillNode.MANA_SHIELD.getId());

        assertFalse(SkillTree.canUnlock(SkillNode.MANA_SHIELD,
                data.getUnlockedSkills(), data.getSkillPoints(), data.getSkillLevels(), 0));
        assertTrue(SkillTree.canUnlock(SkillNode.MANA_SHIELD,
                data.getUnlockedSkills(), data.getSkillPoints(), data.getSkillLevels(), 1));
    }
}
