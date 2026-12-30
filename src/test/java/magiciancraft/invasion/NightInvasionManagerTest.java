package magiciancraft.invasion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NightInvasionManagerTest {
    @Test
    void dayOneIsPeacefulAndOnlyMidnightStartsLaterNights() {
        assertEquals(1L, NightInvasionManager.nightForDayTime(18000L));
        assertFalse(NightInvasionManager.shouldTrigger(18000L));
        assertFalse(NightInvasionManager.shouldTrigger(0L));
        assertFalse(NightInvasionManager.shouldTrigger(19000L));

        assertEquals(2L, NightInvasionManager.nightForDayTime(42000L));
        assertTrue(NightInvasionManager.shouldTrigger(42000L));
        assertFalse(NightInvasionManager.shouldTrigger(42001L));
        assertTrue(NightInvasionManager.shouldTrigger(66000L));
    }

    @Test
    void wavesAndRewardsScaleProgressively() {
        int nightTwo = NightInvasionManager.mobCountForNight(2);
        int nightThree = NightInvasionManager.mobCountForNight(3);
        assertTrue(nightThree > nightTwo);
        assertTrue(NightInvasionManager.healthScaleForNight(3)
                > NightInvasionManager.healthScaleForNight(2));
        assertTrue(NightInvasionManager.bonusXpForNight(3)
                > NightInvasionManager.bonusXpForNight(2));
        assertEquals(16.0D, NightInvasionManager.MIN_SPAWN_RADIUS);
        assertEquals(24.0D, NightInvasionManager.MAX_SPAWN_RADIUS);
    }

    @Test
    void pillarShapeChecksRejectBroadTerrainAndShortColumns() {
        assertTrue(AntiPillarGoal.isNarrowFootprint(1));
        assertTrue(AntiPillarGoal.isNarrowFootprint(4));
        assertFalse(AntiPillarGoal.isNarrowFootprint(9));
        assertFalse(AntiPillarGoal.hasMinimumColumnHeight(2));
        assertTrue(AntiPillarGoal.hasMinimumColumnHeight(3));
        assertEquals(20, AntiPillarGoal.WINDUP_TICKS);
    }
}
