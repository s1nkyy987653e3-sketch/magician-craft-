package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatProcChancesTest {
    @Test
    void chanceCurveStopsAtFifteenPercent() {
        assertEquals(0.0F, CombatProcChances.chance(0));
        assertEquals(0.03F, CombatProcChances.chance(1));
        assertEquals(0.06F, CombatProcChances.chance(2));
        assertEquals(0.09F, CombatProcChances.chance(3));
        assertEquals(0.12F, CombatProcChances.chance(4));
        assertEquals(0.15F, CombatProcChances.chance(5));
        assertEquals(0.15F, CombatProcChances.chance(99));
        assertEquals(0.0F, CombatProcChances.chance(-1));
    }
}
