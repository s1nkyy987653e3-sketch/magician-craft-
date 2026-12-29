package magiciancraft.characters;

import magiciancraft.mining.TelekineticMegalithManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EarthRuptureManagerTest {
    @Test
    void seismicComboRetainsSixSecondsAndThreeByEightGeometry() {
        assertEquals(120, TelekineticMegalithManager.IMPACT_MEMORY_TICKS);
        assertEquals(TelekineticMegalithManager.IMPACT_MEMORY_TICKS,
                EarthRuptureManager.SEISMIC_WINDOW_TICKS);
        assertEquals(8, EarthRuptureManager.SEISMIC_DIRECTIONS);
        assertEquals(3, EarthRuptureManager.SEISMIC_RINGS);
        assertEquals(1.5D, EarthRuptureManager.seismicRadius(0));
        assertEquals(3.0D, EarthRuptureManager.seismicRadius(1));
        assertEquals(4.5D, EarthRuptureManager.seismicRadius(2));
    }
}
