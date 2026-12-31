package magiciancraft.pylon;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PylonRulesTest {
    @Test
    void architectureIsRequiredAndThirdActivePylonStaysLocked() {
        assertFalse(PylonRules.hasArchitecture(Set.of()));
        assertFalse(PylonRules.canActivate(Set.of(), 0));
        assertTrue(PylonRules.hasArchitecture(Set.of("mining_architecture")));
        assertTrue(PylonRules.canActivate(Set.of("mining_architecture"), 1));
        assertFalse(PylonRules.canActivate(Set.of("mining_architecture"), 2));
        assertEquals(2, PylonRules.activeCount(List.of(true, false, true)));
    }

    @Test
    void territoryUsesFortyEightBlockRadius() {
        assertTrue(PylonRules.withinTerritory(0, 0, 48, 0));
        assertFalse(PylonRules.withinTerritory(0, 0, 48.01, 0));
        assertTrue(PylonRules.withinTerritory(0, 0, 33, 33));
        assertEquals(12.0D, PylonType.LAPIS.radius());
        assertEquals(10.0D, PylonType.REDSTONE.radius());
        assertEquals(14.0D, PylonType.IRON.radius());
        assertEquals(50, PylonType.REDSTONE.pulseTicks());
        assertEquals(120, PylonType.IRON_HEALTH);
    }
}
