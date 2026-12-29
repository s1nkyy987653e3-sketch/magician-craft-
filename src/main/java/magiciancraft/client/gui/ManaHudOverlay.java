package magiciancraft.client.gui;

import magiciancraft.client.ClientArsenalData;
import magiciancraft.client.ClientManaData;
import magiciancraft.client.ClientManaShieldData;
import magiciancraft.client.ClientSkillData;
import magiciancraft.skills.MagicStance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Locale;

/** Minecraft-style mana bar registered above the vanilla health overlay. */
public final class ManaHudOverlay {
    private static final int BAR_WIDTH = 110;
    private static final int BAR_HEIGHT = 10;
    private static final int ROW_HEIGHT = 14;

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
        int x = screenWidth / 2 - 91;
        // Forge has already advanced leftHeight for health. Place the bar in the
        // next row and reserve that row so the following overlay cannot overlap it.
        int y = screenHeight - gui.leftHeight - 2;
        float fraction = max <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, current / max));

        // The bright outer frame is the active-mode glow; the inner bar stays readable.
        graphics.fill(x - 2, y - 2, x + BAR_WIDTH + 2, y + BAR_HEIGHT + 2,
                active ? 0xFF8BE9FF : 0xFF101820);
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF172535);
        int filled = (int) ((BAR_WIDTH - 2) * fraction);
        if (filled > 0) {
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + BAR_HEIGHT - 1,
                    active ? 0xFF52E5FF : 0xFF2589D8);
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x66FFFFFF);
        }

        String text = format(current) + " / " + format(max);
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

        MagicStance stance = ClientSkillData.getMagicStance();
        String stanceText = Component.translatable(
                "message.magiciancraft.stance." + stance.getId() + ".name").getString();
        graphics.drawString(minecraft.font, stanceText, x + BAR_WIDTH + 6, y + 1,
                stance == MagicStance.COMBAT ? 0xFFFFD700 : 0xFF55FF55);
        // Reserve space so subsequently rendered left-side vanilla bars do not overlap.
        gui.leftHeight += ROW_HEIGHT;
    }

    private static String format(float value) {
        if (Math.abs(value - Math.rint(value)) < 0.05F && value <= Integer.MAX_VALUE) {
            return Integer.toString(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
