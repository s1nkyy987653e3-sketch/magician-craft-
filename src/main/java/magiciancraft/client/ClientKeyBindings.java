package magiciancraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import magiciancraft.combo.ApexComboKeybinds;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Client-only key bindings. */
public final class ClientKeyBindings {
    public static final KeyMapping TOGGLE_MANA = new KeyMapping(
            "key.magiciancraft.toggle_mana",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.magiciancraft");
    public static final KeyMapping MINING_ABILITY = new KeyMapping(
            "key.magiciancraft.mining_ability",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.magiciancraft");
    /** Dedicated activation leaves both existing eight-slot wheels untouched. */
    public static final KeyMapping MANA_SHIELD = new KeyMapping(
            "key.magiciancraft.mana_shield",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.magiciancraft");
    /** Fallback Light Orb gesture key; a saved ability-keybind takes precedence. */
    public static final KeyMapping LIGHT_ORB = new KeyMapping(
            "key.magiciancraft.light_orb_gestures",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "key.categories.magiciancraft");
    /** Dedicated, rebindable Apex finisher control; default is ASCII Z. */
    public static final KeyMapping APEX_COMBO = new KeyMapping(
            "key.magiciancraft.apex_combo",
            InputConstants.Type.KEYSYM,
            ApexComboKeybinds.DEFAULT_KEY_CODE,
            "key.categories.magiciancraft");
    private ClientKeyBindings() {
    }
}
