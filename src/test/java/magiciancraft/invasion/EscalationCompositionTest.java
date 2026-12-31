package magiciancraft.invasion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EscalationCompositionTest {
    @Test
    void nightThreeAddsJuggernautsAndNightFourAddsFlyerPacks() {
        assertEquals(0, NightInvasionManager.juggernautCountForNight(2));
        assertEquals(1, NightInvasionManager.juggernautCountForNight(3));
        assertEquals(2, NightInvasionManager.juggernautCountForNight(5));
        assertEquals(0, NightInvasionManager.voidFlyerPackCountForNight(3));
        assertEquals(1, NightInvasionManager.voidFlyerPackCountForNight(4));
        assertEquals(2, NightInvasionManager.voidFlyerPackCountForNight(6));
    }

    @Test
    void flyerPacksContainTwoOrThreeAndPillarPoundUsesThirtyTickWarning() {
        assertEquals(0, NightInvasionManager.voidFlyerPackSize(3, 1));
        assertEquals(2, NightInvasionManager.voidFlyerPackSize(4, 0));
        assertEquals(3, NightInvasionManager.voidFlyerPackSize(4, 1));
        assertTrue(PillarPoundGoal.WINDUP_TICKS == 30);
        assertTrue(PillarPoundGoal.isElevated(3.01D));
        assertFalse(PillarPoundGoal.isElevated(3.0D));
        assertTrue(PillarPoundGoal.hasBottomBlocks(3));
        assertFalse(PillarPoundGoal.hasBottomBlocks(2));
    }
}
