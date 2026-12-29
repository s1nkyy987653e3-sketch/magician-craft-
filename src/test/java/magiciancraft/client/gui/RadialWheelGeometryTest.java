package magiciancraft.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RadialWheelGeometryTest {
    @Test
    void directionsAndNeutralCenterAreStable() {
        assertEquals(0, RadialWheelGeometry.slotAt(100, 20, 100, 100));
        assertEquals(2, RadialWheelGeometry.slotAt(180, 100, 100, 100));
        assertEquals(4, RadialWheelGeometry.slotAt(100, 180, 100, 100));
        assertEquals(6, RadialWheelGeometry.slotAt(20, 100, 100, 100));
        assertEquals(-1, RadialWheelGeometry.slotAt(100, 100, 100, 100));
        assertEquals(-1, RadialWheelGeometry.slotAt(100, -20, 100, 100));
    }

    @Test
    void slotCentersUseClockwiseEightWayLayout() {
        assertEquals(100.0, RadialWheelGeometry.slotCenterX(0, 100), 0.001);
        assertEquals(18.0, RadialWheelGeometry.slotCenterY(0, 100), 0.001);
        assertEquals(182.0, RadialWheelGeometry.slotCenterX(2, 100), 0.001);
        assertEquals(100.0, RadialWheelGeometry.slotCenterY(2, 100), 0.001);
    }
}
