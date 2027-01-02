package magiciancraft.client.gui;

import magiciancraft.client.ClientComboData;
import magiciancraft.client.ClientSkillData;
import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.combo.ApexElement;
import magiciancraft.combo.ComboRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Curved, non-authoritative Apex charge gauge near the existing mana HUD. */
public final class ApexComboHudOverlay {
    private static final int SEGMENTS = 28;
    private static final int RADIUS = 13;

    private ApexComboHudOverlay() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                              int screenWidth, int screenHeight) {
        Minecraft minecraft = gui.getMinecraft();
        if (minecraft.player == null || minecraft.options.hideGui
                || !gui.shouldDrawSurvivalElements()) {
            return;
        }
        ApexElement element = ClientComboData.getUnlockedApexElement();
        boolean attuned = ClientComboData.hasValidAttunement();
        int centerX = screenWidth / 2 + 101;
        int centerY = screenHeight - 49;
        boolean ready = ClientComboData.isReady();
        long animation = System.currentTimeMillis() / 90L;
        float charge = ClientComboData.getCharge();
        int litSegments = (int) Math.round(SEGMENTS * charge / ComboRules.MAX_CHARGE);
        for (int i = 0; i < SEGMENTS; i++) {
            double angle = Math.toRadians(-210.0D + i * (240.0D / (SEGMENTS - 1)));
            int x = centerX + (int) Math.round(Math.cos(angle) * RADIUS);
            int y = centerY + (int) Math.round(Math.sin(angle) * RADIUS);
            int color = 0xFF26323D;
            if (i < litSegments) {
                if (ready) {
                    // Alternating gold and cyan bands move around the full ring.
                    color = ((i + (int) animation) & 3) < 2 ? 0xFFFFD75A : 0xFF62E6FF;
                } else if (!attuned) {
                    color = 0xFF6E7B87;
                } else {
                    color = element == ApexElement.WATER ? 0xFF4F8CFF
                            : element == ApexElement.VOID ? 0xFFB47CFF : 0xFF62E6FF;
                }
            }
            graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
        }
        int keyCode = ClientSkillData.getAbilityKeybind(ApexComboKeybinds.ID);
        boolean bound = keyCode > 0;
        String key = bound ? KeyLabel.format(keyCode) : "—";
        graphics.drawCenteredString(minecraft.font, key, centerX, centerY + 17,
                ready ? 0xFFFFF2A8 : 0xFFD5E5EF);

        int left = centerX - RADIUS - 3;
        int top = centerY - RADIUS - 3;
        int right = centerX + RADIUS + 3;
        int bottom = centerY + 28;
        if (minecraft.mouseHandler != null) {
            double mouseX = minecraft.mouseHandler.xpos() * screenWidth
                    / minecraft.getWindow().getWidth();
            double mouseY = minecraft.mouseHandler.ypos() * screenHeight
                    / minecraft.getWindow().getHeight();
            if (mouseX >= left && mouseX <= right && mouseY >= top && mouseY <= bottom) {
                Component title = attuned ? Component.translatable(element.getTitleKey())
                        : Component.translatable("hud.magiciancraft.apex_combo.locked");
                Component tooltip = bound
                        ? Component.translatable("hud.magiciancraft.apex_combo.tooltip",
                                title, String.format(java.util.Locale.ROOT, "%.1f", charge),
                                KeyLabel.getKeyName(keyCode))
                        : Component.translatable("hud.magiciancraft.apex_combo.tooltip_unbound",
                                title, String.format(java.util.Locale.ROOT, "%.1f", charge));
                int textWidth = minecraft.font.width(tooltip);
                int textX = Math.max(2, Math.min(screenWidth - textWidth - 2, centerX - textWidth / 2));
                int textY = Math.max(2, top - 14);
                graphics.fill(textX - 3, textY - 2, textX + textWidth + 3, textY + 10, 0xAA101820);
                graphics.drawString(minecraft.font, tooltip, textX, textY, 0xFFFFE6A0);
            }
        }
    }
}
