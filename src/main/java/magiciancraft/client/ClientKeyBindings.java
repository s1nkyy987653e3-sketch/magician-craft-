package magiciancraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Client-only key bindings. */
public final class ClientKeyBindings {
    public static final KeyMapping TOGGLE_MANA = new KeyMapping(
            "key.magiciancraft.toggle_mana",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.magiciancraft");

    private ClientKeyBindings() {
    }
}
