package magiciancraft.invasion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NightInvasionManagerTest {
    @Test
    void dayOneIsPeacefulAndOnlyMidnightStartsLaterNights() {
        assertEquals(1, NightInvasionManager.nightForDayTime(18000L));
        assertFalse(NightInvasionManager.shouldTrigger(18000L));
        assertFalse(NightInvasionManager.shouldTrigger(0L));
        assertFalse(NightInvasionManager.shouldTrigger(19000L));

        assertEquals(2, NightInvasionManager.nightForDayTime(42000L));
        assertTrue(NightInvasionManager.shouldTrigger(42000L));
        assertFalse(NightInvasionManager.shouldTrigger(42001L));
        assertTrue(NightInvasionManager.shouldTrigger(66000L));
    }

    @Test
    void wavesAndRewardsScaleProgressively() {
        int nightTwo = NightInvasionManager.mobCountForNight(2);
        int nightThree = NightInvasionManager.mobCountForNight(3);
        assertTrue(nightThree > nightTwo);
        assertEquals(1.0F, NightInvasionManager.healthScaleForNight(2));
        assertEquals(1.0F, NightInvasionManager.healthScaleForNight(3));
        assertTrue(NightInvasionManager.healthScaleForNight(8)
                > NightInvasionManager.healthScaleForNight(7));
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

    @Test
    void waveCountUsesClarifiedMultiplicationFormulaAndRounds() {
        assertEquals(6, NightInvasionManager.mobCountForNight(2));
        assertEquals(9, NightInvasionManager.mobCountForNight(4));
        assertEquals(16, NightInvasionManager.mobCountForNight(10));
        assertEquals(64, NightInvasionManager.mobCountForNight(50));
    }

    @Test
    void midnightNightsRunContinuouslyThroughFiftyOnly() {
        assertTrue(NightInvasionManager.shouldTrigger(24000L + NightInvasionManager.MIDNIGHT));
        assertTrue(NightInvasionManager.shouldTrigger(49L * 24000L + NightInvasionManager.MIDNIGHT));
        assertFalse(NightInvasionManager.shouldTrigger(50L * 24000L + NightInvasionManager.MIDNIGHT));
        assertFalse(NightInvasionManager.shouldTrigger(24000L + NightInvasionManager.MIDNIGHT + 1L));
        assertEquals(1, NightInvasionManager.nightForDayTime(0L));
        assertEquals(50, NightInvasionManager.nightForDayTime(49L * 24000L));
        assertEquals(51, NightInvasionManager.nightForDayTime(50L * 24000L));
    }

    @Test
    void healthAndDamageIncreaseTwoPointFivePercentOnlyAfterNightSeven() {
        for (long night : new long[] {1, 2, 7}) {
            assertEquals(1.0F, NightInvasionManager.healthScaleForNight(night));
            assertEquals(1.0F, NightInvasionManager.damageScaleForNight(night));
        }
        assertEquals(1.025F, NightInvasionManager.healthScaleForNight(8));
        assertEquals(1.025F, NightInvasionManager.damageScaleForNight(8));
        assertEquals(2.075F, NightInvasionManager.healthScaleForNight(50), 0.0001F);
        assertEquals(2.075F, NightInvasionManager.damageScaleForNight(50), 0.0001F);
    }

    @Test
    void bossMilestonesEndAtNightFortyNineWithoutStoppingLaterWaves() {
        int[] nights = {7, 14, 21, 28, 35, 42, 49};
        for (int tier = 0; tier < nights.length; tier++) {
            assertTrue(NightInvasionManager.isBossNight(nights[tier]));
            assertEquals(tier, NightInvasionManager.bossTierForNight(nights[tier]));
            assertEquals(250 + tier * 75, NightInvasionManager.bossHealthForNight(nights[tier]));
        }
        assertFalse(NightInvasionManager.isBossNight(50));
        assertTrue(NightInvasionManager.shouldTrigger(49L * 24000L + NightInvasionManager.MIDNIGHT));
        assertFalse(NightInvasionManager.shouldTrigger(50L * 24000L + NightInvasionManager.MIDNIGHT));
    }

    @Test
    void nightEightAndNineRosterExpansionUsesBoundedRandomRolls() {
        assertEquals(0, NightInvasionManager.plagueBomberCountForNight(7, 2));
        assertEquals(2, NightInvasionManager.plagueBomberCountForNight(8, 0));
        assertEquals(4, NightInvasionManager.plagueBomberCountForNight(8, 2));
        assertEquals(0, NightInvasionManager.voidSorcererCountForNight(8, 1));
        assertEquals(1, NightInvasionManager.voidSorcererCountForNight(9, 0));
        assertEquals(2, NightInvasionManager.voidSorcererCountForNight(9, 1));
        assertEquals(2, NightInvasionManager.sorcererShardCount(0));
        assertEquals(3, NightInvasionManager.sorcererShardCount(1));
    }

    @Test
    void highTierRosterContainsSnatchersAndExistingEscalationTypes() {
        assertTrue(NightInvasionManager.isHighTierNight(7));
        assertTrue(NightInvasionManager.voidSnatcherCountForNight(7) > 0);
        assertTrue(NightInvasionManager.isHighTierNight(8));
        assertTrue(NightInvasionManager.voidSnatcherCountForNight(8) > 0);
        assertTrue(NightInvasionManager.voidFlyerPackCountForNight(8) > 0);
        assertTrue(NightInvasionManager.juggernautCountForNight(8) > 0);
    }
}
