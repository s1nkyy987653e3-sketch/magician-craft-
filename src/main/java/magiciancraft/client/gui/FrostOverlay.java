package magiciancraft.client.gui;

import magiciancraft.client.ClientCameraEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Short, server-synchronized cyan frost vignette. */
public final class FrostOverlay {
    private FrostOverlay() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                              int screenWidth, int screenHeight) {
        Minecraft minecraft = gui.getMinecraft();
        int ticks = ClientCameraEffects.getFrostTicks();
        if (minecraft.player == null || minecraft.options.hideGui || ticks <= 0) {
            return;
        }
        float remaining = ticks / (float) ClientCameraEffects.getFrostDuration();
        int alpha = Math.max(8, Math.round(52.0F * remaining));
        int wash = (alpha << 24) | 0x004C78;
        int edge = ((alpha + 35) << 24) | 0x78DFFF;
        graphics.fill(0, 0, screenWidth, screenHeight, wash);
        graphics.fill(0, 0, screenWidth, 7, edge);
        graphics.fill(0, screenHeight - 7, screenWidth, screenHeight, edge);
        graphics.fill(0, 0, 7, screenHeight, edge);
        graphics.fill(screenWidth - 7, 0, screenWidth, screenHeight, edge);
    }
}
