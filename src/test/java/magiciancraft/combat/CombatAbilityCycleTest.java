package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CombatAbilityCycleTest {
    @Test
    void allAbilitiesAlternateInFixedOrder() {
        Set<CombatAbilityCycle.Ability> all = EnumSet.allOf(CombatAbilityCycle.Ability.class);
        assertEquals(CombatAbilityCycle.Ability.LEVITATION, CombatAbilityCycle.select(0, all));
        assertEquals(1, CombatAbilityCycle.next(CombatAbilityCycle.Ability.LEVITATION));
        assertEquals(CombatAbilityCycle.Ability.SLAM, CombatAbilityCycle.select(1, all));
        assertEquals(CombatAbilityCycle.Ability.INCINERATION, CombatAbilityCycle.select(2, all));
        assertEquals(CombatAbilityCycle.Ability.LEVITATION, CombatAbilityCycle.select(3, all));
    }

    @Test
    void cycleSkipsIneligibleAbilities() {
        Set<CombatAbilityCycle.Ability> kinetic = EnumSet.of(
                CombatAbilityCycle.Ability.SLAM, CombatAbilityCycle.Ability.INCINERATION);
        assertEquals(CombatAbilityCycle.Ability.SLAM, CombatAbilityCycle.select(0, kinetic));
        int afterSlam = CombatAbilityCycle.next(CombatAbilityCycle.Ability.SLAM);
        assertEquals(CombatAbilityCycle.Ability.INCINERATION, CombatAbilityCycle.select(afterSlam, kinetic));
        int afterIncineration = CombatAbilityCycle.next(CombatAbilityCycle.Ability.INCINERATION);
        assertEquals(CombatAbilityCycle.Ability.SLAM, CombatAbilityCycle.select(afterIncineration, kinetic));
        assertNull(CombatAbilityCycle.select(0, EnumSet.noneOf(CombatAbilityCycle.Ability.class)));
    }
}
