package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatProcChancesTest {
    @Test
    void incinerationUsesOnePercentMaximumCurve() {
        assertEquals(0.0F, chance(CombatAbilityCycle.Ability.INCINERATION, 0));
        assertEquals(0.002F, chance(CombatAbilityCycle.Ability.INCINERATION, 1));
        assertEquals(0.004F, chance(CombatAbilityCycle.Ability.INCINERATION, 2));
        assertEquals(0.006F, chance(CombatAbilityCycle.Ability.INCINERATION, 3));
        assertEquals(0.008F, chance(CombatAbilityCycle.Ability.INCINERATION, 4));
        assertEquals(0.01F, chance(CombatAbilityCycle.Ability.INCINERATION, 5));
        assertEquals(0.01F, chance(CombatAbilityCycle.Ability.INCINERATION, 99));
    }

    @Test
    void levitationAndSlamUseThirtyPercentMaximumCurve() {
        for (CombatAbilityCycle.Ability ability : new CombatAbilityCycle.Ability[] {
                CombatAbilityCycle.Ability.LEVITATION, CombatAbilityCycle.Ability.SLAM}) {
            assertEquals(0.0F, chance(ability, 0));
            assertEquals(0.06F, chance(ability, 1));
            assertEquals(0.12F, chance(ability, 2));
            assertEquals(0.18F, chance(ability, 3));
            assertEquals(0.24F, chance(ability, 4));
            assertEquals(0.30F, chance(ability, 5));
            assertEquals(0.30F, chance(ability, 99));
            assertEquals(0.0F, chance(ability, -1));
        }
    }

    @Test
    void missingAbilityHasNoChance() {
        assertEquals(0.0F, CombatProcChances.chance(null, 5));
    }

    private static float chance(CombatAbilityCycle.Ability ability, int tier) {
        return CombatProcChances.chance(ability, tier);
    }
}
