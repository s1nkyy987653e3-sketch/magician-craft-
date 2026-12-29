package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Client-only, texture-free circular wheel renderer. */
public final class RadialWheelDrawer {
    private RadialWheelDrawer() {
    }

    public static void draw(GuiGraphics graphics, Font font, MagicStance stance,
                            int centerX, int centerY, double cursorX, double cursorY,
                            int selectedSlot) {
        draw(graphics, font, stance, centerX, centerY, cursorX, cursorY, selectedSlot, false);
    }

    /** The editor optionally adds physical-key badges to each occupied slot. */
    public static void draw(GuiGraphics graphics, Font font, MagicStance stance,
                            int centerX, int centerY, double cursorX, double cursorY,
                            int selectedSlot, boolean showKeybinds) {
        int hovered = RadialWheelGeometry.slotAt(cursorX, cursorY, centerX, centerY);
        drawCircle(graphics, centerX, centerY, RadialWheelGeometry.OUTER_RADIUS, 0xAA101820);
        drawCircle(graphics, centerX, centerY, RadialWheelGeometry.INNER_RADIUS - 3, 0xAA252B38);
        List<String> wheel = ClientSkillData.getRadialWheel(stance);
        for (int slot = 0; slot < RadialAbility.WHEEL_SLOTS; slot++) {
            int x = (int) Math.round(RadialWheelGeometry.slotCenterX(slot, centerX));
            int y = (int) Math.round(RadialWheelGeometry.slotCenterY(slot, centerY));
            String id = slot < wheel.size() ? wheel.get(slot) : "";
            RadialAbility ability = RadialAbility.byId(id);
            boolean unlocked = ClientSkillData.isAbilityUnlocked(ability);
            boolean active = ability != null && unlocked && ability.getStance() == stance;
            int fill = active ? (stance == MagicStance.COMBAT ? 0xFF8E3434 : 0xFF286B83)
                    : ability != null ? 0xFF45454E : 0xFF292D38;
            if (slot == hovered || slot == selectedSlot) {
                drawCircle(graphics, x, y, RadialWheelGeometry.SLOT_RADIUS + 3, 0xFFFFD54A);
            } else {
                drawCircle(graphics, x, y, RadialWheelGeometry.SLOT_RADIUS + 2, 0xFF101015);
            }
            drawCircle(graphics, x, y, RadialWheelGeometry.SLOT_RADIUS, fill);
            String label = active ? Component.translatable(ability.getShortTitleKey()).getString()
                    : Integer.toString(slot + 1);
            label = fitLabel(font, label, (int) RadialWheelGeometry.SLOT_RADIUS * 2 - 6);
            graphics.drawCenteredString(font, label, x, y - 4, 0xFFFFFFFF);
            if (showKeybinds && ability != null) {
                int keyCode = ClientSkillData.getAbilityKeybind(ability.getId());
                if (keyCode > 0) {
                    drawKeybindBadge(graphics, font, keyCode, x, y + 8);
                }
            }
        }
        graphics.drawCenteredString(font, "V", centerX, centerY - 4, 0xFFB9C7D8);
    }

    private static void drawKeybindBadge(GuiGraphics graphics, Font font,
                                         int keyCode, int centerX, int centerY) {
        String label = KeyLabel.format(keyCode);
        int width = font.width(label) + 4;
        int left = centerX - width / 2;
        int top = centerY - 1;
        graphics.fill(left, top, left + width, top + font.lineHeight + 2, 0xE0101820);
        graphics.drawCenteredString(font, label, centerX, top + 1, 0xFFFFFFFF);
    }

    private static String fitLabel(Font font, String label, int maxWidth) {
        if (font.width(label) <= maxWidth) {
            return label;
        }
        String ellipsis = "...";
        int textWidth = maxWidth - font.width(ellipsis);
        if (textWidth <= 0) {
            return "";
        }
        int end = 0;
        while (end < label.length()) {
            int next = label.offsetByCodePoints(end, 1);
            if (font.width(label.substring(0, next)) > textWidth) {
                break;
            }
            end = next;
        }
        return label.substring(0, end) + ellipsis;
    }

    /** Scanline circles keep the GUI dependency-free and work at any window size. */
    public static void drawCircle(GuiGraphics graphics, int centerX, int centerY,
                                  double radius, int color) {
        int r = (int) Math.ceil(radius);
        for (int dy = -r; dy <= r; dy++) {
            double remaining = radius * radius - (double) dy * dy;
            if (remaining < 0.0D) {
                continue;
            }
            int half = (int) Math.sqrt(remaining);
            graphics.fill(centerX - half, centerY + dy, centerX + half + 1, centerY + dy + 1, color);
        }
    }
}
