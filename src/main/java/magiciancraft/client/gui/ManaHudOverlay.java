package magiciancraft.client.gui;

import magiciancraft.client.ClientArsenalData;
import magiciancraft.client.ClientManaData;
import magiciancraft.client.ClientManaShieldData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Compact mana bar aligned directly above the vanilla health row. */
public final class ManaHudOverlay {
    /** Total bar width, including its frame, is below the 81px health-row target. */
    static final int BAR_WIDTH = 80;
    static final int BAR_HEIGHT = 8;
    static final int HEALTH_X_OFFSET = -91;
    static final int HEALTH_Y_OFFSET = -39;
    static final int MANA_Y_OFFSET = -49;

    private ManaHudOverlay() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                              int screenWidth, int screenHeight) {
        Minecraft minecraft = gui.getMinecraft();
        if (minecraft.player == null || minecraft.options.hideGui
                || !gui.shouldDrawSurvivalElements()) {
            return;
        }

        float current = ClientManaData.getCurrentMana();
        float max = ClientManaData.getMaxMana();
        boolean active = ClientManaData.isManaActive();
        int x = barX(screenWidth);
        int y = barY(screenHeight);
        float fraction = max <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, current / max));

        // The frame and fill are both contained in BAR_WIDTH so the complete
        // widget never exceeds the compact health-row width.
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT,
                active ? 0xFF8BE9FF : 0xFF101820);
        graphics.fill(x + 1, y + 1, x + BAR_WIDTH - 1, y + BAR_HEIGHT - 1, 0xFF172535);
        int filled = (int) ((BAR_WIDTH - 4) * fraction);
        if (filled > 0) {
            graphics.fill(x + 2, y + 2, x + 2 + filled, y + BAR_HEIGHT - 2,
                    active ? 0xFF52E5FF : 0xFF2589D8);
            graphics.fill(x + 2, y + 2, x + 2 + filled, y + 3, 0x66FFFFFF);
        }

        // Deliberately show only current mana as an integer; max mana, labels,
        // percentages, and stance text do not clutter the health row.
        String text = formatMana(current);
        int textX = x + (BAR_WIDTH - minecraft.font.width(text)) / 2;
        graphics.drawString(minecraft.font, text, textX, y + 1, 0xFFFFFFFF);

        int statusY = Math.max(2, y - 13);
        if (ClientArsenalData.isActive()) {
            Component arsenalText = Component.translatable(
                    "hud.magiciancraft.arsenal_blocks", ClientArsenalData.getRemaining());
            int arsenalWidth = minecraft.font.width(arsenalText);
            graphics.fill(x - 2, statusY - 2, x + arsenalWidth + 2, statusY + 10, 0xAA101820);
            graphics.drawString(minecraft.font, arsenalText, x, statusY, 0xFFFFD54A);
            statusY = Math.max(2, statusY - 13);
        }
        if (ClientManaShieldData.isActive()) {
            Component shieldText = Component.translatable("hud.magiciancraft.shield",
                    ClientManaShieldData.getCharges(), ClientManaShieldData.getMaxCharges());
            int shieldWidth = minecraft.font.width(shieldText);
            graphics.fill(x - 2, statusY - 2, x + shieldWidth + 2, statusY + 10, 0xAA101820);
            graphics.drawString(minecraft.font, shieldText, x, statusY, 0xFF52E5FF);
        }
    }

    static int barX(int screenWidth) {
        return screenWidth / 2 - 91;
    }

    static int barY(int screenHeight) {
        return screenHeight - 49;
    }

    static String formatMana(float current) {
        return Integer.toString(Math.max(0, Math.round(current)));
    }
}
