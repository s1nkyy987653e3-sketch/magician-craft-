package magiciancraft.combat;

import magiciancraft.skills.RadialAbility;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatSpellManagerTest {
    @Test
    void manaBladeAndFrostNovaHaveExactCostsAndCooldowns() {
        assertEquals(15.0F, CombatSpellManager.manaCostFor(RadialAbility.MANA_BLADE));
        assertEquals(30, CombatSpellManager.cooldownFor(RadialAbility.MANA_BLADE));
        assertEquals(25.0F, CombatSpellManager.manaCostFor(RadialAbility.FROST_NOVA));
        assertEquals(160, CombatSpellManager.cooldownFor(RadialAbility.FROST_NOVA));
    }

    @Test
    void manaRequiresCurrentValueToCoverWholeCost() {
        assertTrue(CombatSpellManager.hasEnoughMana(15.0F, 15.0F));
        assertFalse(CombatSpellManager.hasEnoughMana(14.99F, 15.0F));
        assertFalse(CombatSpellManager.hasEnoughMana(20.0F, -1.0F));
        assertFalse(CombatSpellManager.hasEnoughMana(Float.NaN, 15.0F));
    }

    @Test
    void cooldownArithmeticClampsToDurationAndZero() {
        assertEquals(30, CombatSpellManager.remainingCooldownTicks(100L, 100L, 30));
        assertEquals(0, CombatSpellManager.remainingCooldownTicks(130L, 100L, 30));
        assertEquals(1, CombatSpellManager.remainingCooldownTicks(129L, 100L, 30));
        assertEquals(160, CombatSpellManager.remainingCooldownTicks(99L, 100L, 160));
        assertEquals(0, CombatSpellManager.remainingCooldownTicks(100L, 100L, 0));
    }

    @Test
    void frostNovaHasExactDamageRadiusAndFreezeDuration() {
        assertEquals(5.0D, CombatSpellManager.FROST_NOVA_RADIUS);
        assertEquals(4.0F, CombatSpellManager.FROST_NOVA_DAMAGE);
        assertEquals(60, CombatSpellManager.FROST_NOVA_FREEZE_TICKS);
    }
}
