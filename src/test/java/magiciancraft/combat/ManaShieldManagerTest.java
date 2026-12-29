package magiciancraft.combat;

import magiciancraft.skills.SkillDataImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManaShieldManagerTest {
    @Test
    void shieldTiersExposeRequestedCostsAndCharges() {
        assertEquals(50.0F, ManaShieldManager.getActivationCost(1));
        assertEquals(40.0F, ManaShieldManager.getActivationCost(2));
        assertEquals(30.0F, ManaShieldManager.getActivationCost(3));
        assertEquals(5, ManaShieldManager.getHitCharges(1));
        assertEquals(10, ManaShieldManager.getHitCharges(2));
        assertEquals(15, ManaShieldManager.getHitCharges(3));
    }

    @Test
    void shieldRadiusStaysInsideMeleeRange() {
        assertTrue(ManaShieldManager.SHIELD_RADIUS >= 1.8D);
        assertTrue(ManaShieldManager.SHIELD_RADIUS <= 2.0D);
        assertEquals(3.0D, ManaShieldManager.CREEPER_PARRY_RANGE);
    }

    @Test
    void highestOwnedShieldTierIsSelected() {
        SkillDataImpl data = new SkillDataImpl();
        assertEquals(0, ManaShieldManager.getTier(data));
        data.unlock("mana_shield_2");
        assertEquals(2, ManaShieldManager.getTier(data));
        data.unlock("mana_shield_3");
        assertEquals(3, ManaShieldManager.getTier(data));
    }
}
