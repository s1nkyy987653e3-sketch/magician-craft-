package magiciancraft.rune;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuneRulesTest {
    @Test
    void tacticalRuneThresholdsMatchTheSpecification() {
        assertEquals(16.0F, RuneRules.BLAST_DAMAGE);
        assertEquals(100, RuneRules.BINDING_DURATION_TICKS);
        assertEquals(2, RuneRules.BINDING_ADJACENT_LIMIT);
        assertEquals(160, RuneRules.EXHAUSTION_DURATION_TICKS);
        assertEquals(1, RuneRules.SECOND_EFFECT_AMPLIFIER);
        assertEquals(1.5F, RuneRules.VULNERABILITY_MAGIC_MULTIPLIER);
    }

    @Test
    void vulnerabilityOnlyAmplifiesMagicDamage() {
        assertEquals(24.0F, RuneRules.magicDamageAfterVulnerability(16.0F, true, true));
        assertEquals(16.0F, RuneRules.magicDamageAfterVulnerability(16.0F, false, true));
        assertEquals(16.0F, RuneRules.magicDamageAfterVulnerability(16.0F, true, false));
        assertEquals(0.0F, RuneRules.magicDamageAfterVulnerability(-1.0F, true, true));
    }

    @Test
    void bomberFuseCloudAndRandomCountsStayInBounds() {
        assertEquals(16, RuneRules.PLAGUE_FUSE_TICKS);
        assertEquals(4.0F, RuneRules.PLAGUE_CLOUD_RADIUS);
        assertEquals(120, RuneRules.PLAGUE_CLOUD_DURATION_TICKS);
        assertEquals(2, RuneRules.boundedCount(2, 4, 0));
        assertEquals(3, RuneRules.boundedCount(2, 4, 1));
        assertEquals(4, RuneRules.boundedCount(2, 4, 99));
        assertEquals(1, RuneRules.boundedCount(1, 2, 0));
        assertEquals(2, RuneRules.boundedCount(1, 2, 1));
        assertTrue(RuneRules.fuseProgress(0, 1.0F) >= 1.0F);
        assertFalse(RuneRules.fuseProgress(16, 0.0F) > 0.0F);
    }
}
