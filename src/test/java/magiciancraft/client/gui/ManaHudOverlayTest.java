package magiciancraft.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManaHudOverlayTest {
    @Test
    void manaBarIsCompactAndAlignedAboveHealth() {
        assertTrue(ManaHudOverlay.BAR_WIDTH <= 81);
        assertEquals(-91, ManaHudOverlay.HEALTH_X_OFFSET);
        assertEquals(-39, ManaHudOverlay.HEALTH_Y_OFFSET);
        assertEquals(-49, ManaHudOverlay.MANA_Y_OFFSET);
        assertEquals(10, ManaHudOverlay.HEALTH_Y_OFFSET - ManaHudOverlay.MANA_Y_OFFSET);
        assertEquals(459, ManaHudOverlay.barX(1100));
        assertEquals(551, ManaHudOverlay.barY(600));
    }

    @Test
    void manaTextContainsOnlyTheCurrentInteger() {
        assertEquals("100", ManaHudOverlay.formatMana(100.0F));
        assertEquals("45", ManaHudOverlay.formatMana(45.4F));
        assertEquals("0", ManaHudOverlay.formatMana(-4.0F));
    }
}
