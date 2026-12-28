package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BossProtectionTest {
    @Test
    void bossCriticalAddsFiftyPercentToTheTriggeringHit() {
        assertEquals(6.0F, BossProtection.criticalDamage(4.0F));
        assertEquals(15.0F, BossProtection.criticalDamage(10.0F));
        assertEquals(1.5F, BossProtection.criticalDamage(1.0F));
    }

    @Test
    void invalidDamageCannotCreateNegativeCriticalDamage() {
        assertEquals(0.0F, BossProtection.criticalDamage(-4.0F));
        assertEquals(0.0F, BossProtection.criticalDamage(0.0F));
    }
}
