package magiciancraft.combo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApexSequenceRulesTest {
    @Test
    void elementalVolleysHaveExactCountsAndDamageTotals() {
        assertEquals(7, ApexSequenceRules.volleyCount(ApexElement.WIND));
        assertEquals(4.0F, ApexSequenceRules.volleyDamage(ApexElement.WIND));
        assertEquals(28.0F, ApexSequenceRules.totalVolleyDamage(ApexElement.WIND));
        assertEquals(30.0F, ApexSequenceRules.totalVolleyDamage(ApexElement.WATER));
        assertEquals(36.0F, ApexSequenceRules.totalVolleyDamage(ApexElement.VOID));
        assertEquals(30.0F, ApexSequenceRules.finalDamage(ApexElement.WIND));
        assertEquals(32.0F, ApexSequenceRules.finalDamage(ApexElement.WATER));
        assertEquals(35.0F, ApexSequenceRules.finalDamage(ApexElement.VOID));
    }

    @Test
    void volleyTicksDoNotDriftOrOverlapTheFinale() {
        for (int age = ApexSequenceRules.VOLLEY_START_TICK;
             age < ApexSequenceRules.FINAL_TICK; age++) {
            assertEquals(age == 20 || age == 25 || age == 30 || age == 35 || age == 40
                            || age == 45 || age == 50,
                    ApexSequenceRules.isVolleyTick(ApexElement.WIND, age));
            assertEquals(age == 20 || age == 26 || age == 32 || age == 38 || age == 44
                            || age == 50,
                    ApexSequenceRules.isVolleyTick(ApexElement.WATER, age));
            assertEquals(age == 20 || age == 25 || age == 30 || age == 35 || age == 40
                            || age == 45,
                    ApexSequenceRules.isVolleyTick(ApexElement.VOID, age));
        }
        assertFalse(ApexSequenceRules.isVolleyTick(ApexElement.WIND,
                ApexSequenceRules.FINAL_TICK));
        assertFalse(ApexSequenceRules.isVolleyTick(ApexElement.NONE, 20));
    }

    @Test
    void lifecycleConstantsMatchTheServerSequence() {
        assertEquals(75, ApexSequenceRules.SEQUENCE_TICKS);
        assertEquals(85, ApexSequenceRules.FAILSAFE_TICKS);
        assertEquals(55, ApexSequenceRules.FINAL_TICK);
        assertTrue(ApexSequenceRules.FINAL_TICK < ApexSequenceRules.SEQUENCE_TICKS);
    }
}
