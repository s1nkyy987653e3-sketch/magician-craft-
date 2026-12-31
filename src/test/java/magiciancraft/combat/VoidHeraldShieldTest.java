package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoidHeraldShieldTest {
    @Test
    void phaseTwoBarrierRejectsOrdinaryDamage() {
        VoidHeraldShield shield = new VoidHeraldShield();
        shield.setBarrierActive(true);
        assertTrue(shield.isBarrierActive());
        assertTrue(shield.shouldBlockDamage());
        assertFalse(shield.shatter(false, false));
        assertTrue(shield.isBarrierActive());
        assertFalse(shield.isStunned());
    }

    @Test
    void onlyExplicitRamOrMegalithShatterStartsSeventyTickStun() {
        VoidHeraldShield ram = new VoidHeraldShield();
        ram.setBarrierActive(true);
        assertTrue(ram.shatter(true, false));
        assertFalse(ram.isBarrierActive());
        assertEquals(VoidHeraldShield.SHATTER_STUN_TICKS, ram.getStunTicks());
        for (int i = 0; i < 69; i++) {
            ram.tickStun();
        }
        assertEquals(1, ram.getStunTicks());
        ram.tickStun();
        assertFalse(ram.isStunned());
        assertFalse(ram.shatter(true, false));

        VoidHeraldShield megalith = new VoidHeraldShield();
        megalith.setBarrierActive(true);
        assertTrue(megalith.shatter(false, true));
        assertFalse(megalith.isBarrierActive());
        assertTrue(megalith.isStunned());
        assertFalse(megalith.shatter(false, false));
    }

    @Test
    void shatteredBarrierDoesNotReturnDuringStunOrPhaseThree() {
        VoidHeraldShield shield = new VoidHeraldShield();
        shield.setBarrierActive(true);
        assertTrue(shield.shatter(true, false));
        for (int i = 0; i < VoidHeraldShield.SHATTER_STUN_TICKS; i++) {
            shield.tickStun();
        }
        assertFalse(shield.isBarrierActive());
        assertFalse(shield.shouldBlockDamage());
        assertFalse(shield.isStunned());
        assertFalse(shield.shatter(true, false));
    }
}
