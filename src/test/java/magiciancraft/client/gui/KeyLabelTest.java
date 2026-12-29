package magiciancraft.client.gui;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class KeyLabelTest {
    @Test
    void physicalLetterKeysAlwaysUseAsciiQwertyBadges() {
        assertEquals("[G]", KeyLabel.format(GLFW.GLFW_KEY_G));
        assertEquals("[X]", KeyLabel.format(GLFW.GLFW_KEY_X));
        assertEquals("[C]", KeyLabel.format(GLFW.GLFW_KEY_C));
        assertEquals("[F]", KeyLabel.format(GLFW.GLFW_KEY_F));
    }

    @Test
    void badgesNeverContainLocalizedComponentWrappers() {
        String label = KeyLabel.format(GLFW.GLFW_KEY_G);
        assertFalse(label.contains("literal"));
        assertFalse(label.contains("{"));
        assertEquals("[F1]", KeyLabel.format(GLFW.GLFW_KEY_F1));
        assertEquals("[SPACE]", KeyLabel.format(GLFW.GLFW_KEY_SPACE));
    }
}
