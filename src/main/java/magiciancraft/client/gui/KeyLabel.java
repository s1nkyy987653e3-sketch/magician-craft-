package magiciancraft.client.gui;

import org.lwjgl.glfw.GLFW;

/**
 * Layout-independent key names for physical-key badges.
 *
 * <p>Minecraft's localized key components can contain names such as
 * {@code literal{G}} and can follow the operating system keyboard layout.
 * These labels deliberately use GLFW's US/QWERTY key codes instead.</p>
 */
public final class KeyLabel {
    private KeyLabel() {
    }

    /** Returns a plain ASCII badge such as {@code [G]} or {@code [F1]}. */
    public static String format(int keyCode) {
        String name = getKeyName(keyCode);
        return name.isEmpty() ? "" : "[" + name + "]";
    }

    /** Returns an English/QWERTY name without localized component wrappers. */
    public static String getKeyName(int keyCode) {
        if (keyCode >= GLFW.GLFW_KEY_A && keyCode <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) keyCode);
        }
        if (keyCode >= GLFW.GLFW_KEY_0 && keyCode <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) keyCode);
        }
        if (keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25) {
            return "F" + (keyCode - GLFW.GLFW_KEY_F1 + 1);
        }
        if (keyCode >= GLFW.GLFW_KEY_KP_0 && keyCode <= GLFW.GLFW_KEY_KP_9) {
            return "NUM" + (keyCode - GLFW.GLFW_KEY_KP_0);
        }

        return switch (keyCode) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_APOSTROPHE -> "APOSTROPHE";
            case GLFW.GLFW_KEY_COMMA -> "COMMA";
            case GLFW.GLFW_KEY_MINUS -> "MINUS";
            case GLFW.GLFW_KEY_PERIOD -> "PERIOD";
            case GLFW.GLFW_KEY_SLASH -> "SLASH";
            case GLFW.GLFW_KEY_SEMICOLON -> "SEMICOLON";
            case GLFW.GLFW_KEY_EQUAL -> "EQUAL";
            case GLFW.GLFW_KEY_LEFT_BRACKET -> "LEFT BRACKET";
            case GLFW.GLFW_KEY_BACKSLASH -> "BACKSLASH";
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> "RIGHT BRACKET";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "GRAVE";
            case GLFW.GLFW_KEY_WORLD_1 -> "WORLD 1";
            case GLFW.GLFW_KEY_WORLD_2 -> "WORLD 2";
            case GLFW.GLFW_KEY_ESCAPE -> "ESC";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_BACKSPACE -> "BACKSPACE";
            case GLFW.GLFW_KEY_INSERT -> "INSERT";
            case GLFW.GLFW_KEY_DELETE -> "DELETE";
            case GLFW.GLFW_KEY_RIGHT -> "RIGHT";
            case GLFW.GLFW_KEY_LEFT -> "LEFT";
            case GLFW.GLFW_KEY_DOWN -> "DOWN";
            case GLFW.GLFW_KEY_UP -> "UP";
            case GLFW.GLFW_KEY_PAGE_UP -> "PAGE UP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PAGE DOWN";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS LOCK";
            case GLFW.GLFW_KEY_SCROLL_LOCK -> "SCROLL LOCK";
            case GLFW.GLFW_KEY_NUM_LOCK -> "NUM LOCK";
            case GLFW.GLFW_KEY_PRINT_SCREEN -> "PRINT SCREEN";
            case GLFW.GLFW_KEY_PAUSE -> "PAUSE";
            case GLFW.GLFW_KEY_KP_DECIMAL -> "NUM .";
            case GLFW.GLFW_KEY_KP_DIVIDE -> "NUM /";
            case GLFW.GLFW_KEY_KP_MULTIPLY -> "NUM *";
            case GLFW.GLFW_KEY_KP_SUBTRACT -> "NUM -";
            case GLFW.GLFW_KEY_KP_ADD -> "NUM +";
            case GLFW.GLFW_KEY_KP_ENTER -> "NUM ENTER";
            case GLFW.GLFW_KEY_KP_EQUAL -> "NUM =";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_LEFT_SUPER -> "LSUPER";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_RIGHT_SUPER -> "RSUPER";
            case GLFW.GLFW_KEY_MENU -> "MENU";
            default -> keyCode > 0 ? "KEY " + keyCode : "UNKNOWN";
        };
    }
}
