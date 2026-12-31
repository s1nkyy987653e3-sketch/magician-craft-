package magiciancraft.client.gui;

import magiciancraft.skills.SkillNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.widget.ExtendedButton;

/** Square skill node with explicit locked, available and unlocked rendering. */
public final class SkillNodeButton extends ExtendedButton {
    private final SkillNode node;
    private final SkillTreeScreen screen;

    public SkillNodeButton(int x, int y, int size, SkillNode node, SkillTreeScreen screen) {
        super(x, y, size, size, node.getTitle(), button -> screen.requestUnlock(node));
        this.node = node;
        this.screen = screen;
    }

    public SkillNode getNode() {
        return node;
    }

    /** Renders in virtual tree coordinates without losing fractional mouse precision. */
    public void renderTransformed(GuiGraphics graphics, float mouseX, float mouseY, float partialTick) {
        this.isHovered = mouseX >= getX() && mouseX < getX() + width
                && mouseY >= getY() && mouseY < getY() + height;
        renderWidget(graphics, Math.round(mouseX), Math.round(mouseY), partialTick);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!visible) {
            return;
        }
        boolean unlocked = screen.isUnlocked(node);
        boolean available = screen.isAvailable(node);
        boolean apexBlocked = screen.isApexBlocked(node);
        int branchColor = 0xFF000000 | node.getColor();
        int fillColor;
        int borderColor;
        if (apexBlocked) {
            fillColor = 0xFF25262D;
            borderColor = 0xFF55545C;
        } else if (unlocked && !available) {
            fillColor = branchColor;
            borderColor = isHoveredOrFocused() ? 0xFFFFFFFF : branchColor;
        } else if (available) {
            // Available nodes use their own branch colour too; only the pulse
            // distinguishes them from an already unlocked node.
            fillColor = branchColor;
            long pulse = (System.currentTimeMillis() / 250L) & 1L;
            borderColor = pulse == 0L ? 0xFFFFFFFF : branchColor;
        } else {
            fillColor = 0xFF25262D;
            borderColor = isHoveredOrFocused() ? 0xFF8A8992 : 0xFF55545C;
        }

        int x = getX();
        int y = getY();
        graphics.fill(x - 2, y - 2, x + width + 2, y + height + 2, 0xFF101015);
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, borderColor);
        graphics.fill(x, y, x + width, y + height, fillColor);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 3, 0x33FFFFFF);
        if (apexBlocked) {
            drawPadlock(graphics, x + width / 2, y + height / 2);
        } else {
            graphics.drawCenteredString(Minecraft.getInstance().font, node.getGlyph(),
                    x + width / 2, y + (height - 8) / 2, 0xFFFFFFFF);
        }
        int displayedTier = screen.getDisplayedTier(node);
        if (displayedTier > 0) {
            // Keep the tier badge inside the button so adjacent grid cells stay clear.
            int badgeX = x + width - 4;
            int badgeY = y + 4;
            graphics.fill(badgeX - 3, badgeY - 3, badgeX + 3, badgeY + 3, 0xFF101015);
            graphics.drawCenteredString(Minecraft.getInstance().font,
                    Integer.toString(displayedTier), badgeX, badgeY - 3, 0xFFFFD54A);
        }
    }

    private static void drawPadlock(GuiGraphics graphics, int centerX, int centerY) {
        int color = 0xFFA0A0AA;
        // A tiny texture-free padlock: shackle, body, and keyhole.
        graphics.fill(centerX - 3, centerY - 6, centerX + 3, centerY - 5, color);
        graphics.fill(centerX - 4, centerY - 5, centerX - 3, centerY - 1, color);
        graphics.fill(centerX + 3, centerY - 5, centerX + 4, centerY - 1, color);
        graphics.fill(centerX - 4, centerY - 1, centerX + 4, centerY + 5, color);
        graphics.fill(centerX - 1, centerY + 1, centerX + 1, centerY + 4, 0xFF25262D);
    }
}
