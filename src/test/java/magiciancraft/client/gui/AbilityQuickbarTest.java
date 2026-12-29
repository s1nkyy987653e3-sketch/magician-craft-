package magiciancraft.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AbilityQuickbarTest {
    @Test
    void quickbarUsesRequestedBottomRightAnchors() {
        assertEquals(972, AbilityQuickbar.slotX(1000));
        assertEquals(572, AbilityQuickbar.slotY(600, 0));
        assertEquals(548, AbilityQuickbar.slotY(600, 1));
        assertEquals(524, AbilityQuickbar.slotY(600, 2));
    }

    @Test
    void visibleSlotKeepsTenPixelBottomPaddingAndVerticalStacking() {
        int width = 1000;
        int height = 600;
        int left = AbilityQuickbar.slotLeft(AbilityQuickbar.slotX(width));
        int top = AbilityQuickbar.slotTop(AbilityQuickbar.slotY(height, 0));
        assertEquals(height - 34, top);
        assertEquals(height - 10, top + 24);
        assertEquals(AbilityQuickbar.slotTop(AbilityQuickbar.slotY(height, 1)) + 24, top);
        assertEquals(width - 16, left + 24);
    }
}
