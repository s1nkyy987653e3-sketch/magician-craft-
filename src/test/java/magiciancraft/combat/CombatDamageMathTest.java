package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatDamageMathTest {
    @Test
    void bossCriticalAddsFiftyPercentToTheTriggeringHit() {
        assertEquals(6.0F, CombatDamageMath.criticalDamage(4.0F));
        assertEquals(15.0F, CombatDamageMath.criticalDamage(10.0F));
        assertEquals(1.5F, CombatDamageMath.criticalDamage(1.0F));
    }

    @Test
    void invalidDamageCannotCreateNegativeCriticalDamage() {
        assertEquals(0.0F, CombatDamageMath.criticalDamage(-4.0F));
        assertEquals(0.0F, CombatDamageMath.criticalDamage(0.0F));
        assertEquals(0.0F, CombatDamageMath.criticalDamage(Float.NaN));
        assertEquals(0.0F, CombatDamageMath.criticalDamage(Float.POSITIVE_INFINITY));
    }
}
