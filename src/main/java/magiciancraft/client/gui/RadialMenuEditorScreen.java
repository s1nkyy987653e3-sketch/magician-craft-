package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.UpdateAbilityKeybindC2SPacket;
import magiciancraft.network.UpdateRadialWheelC2SPacket;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Shift+V editor for the two persistent eight-slot stance wheels. */
public final class RadialMenuEditorScreen extends Screen {
    /*
     * All controls are laid out in this design space and then uniformly scaled
     * to the logical screen. GUI Scale therefore changes the available space,
     * not the relationships between controls.
     */
    private static final int DESIGN_WIDTH = 480;
    private static final int DESIGN_HEIGHT = 320;
    private static final int WHEEL_CENTER_X = 130;
    private static final int WHEEL_CENTER_Y = 140;
    private static final int PALETTE_X = 270;
    private static final int PALETTE_Y = 38;
    private static final int PALETTE_WIDTH = 200;
    private static final int PALETTE_HEIGHT = 22;
    private static final int PALETTE_ROW_STEP = 26;

    private MagicStance editingStance;
    private int centerX;
    private int centerY;
    private double uiScale = 1.0D;
    private double uiOffsetX;
    private double uiOffsetY;
    private int selectedSlot = -1;
    private RadialAbility selectedAbility;
    private boolean awaitingKeybind;
    private Rect previousButton;
    private Rect nextButton;
    private Rect clearButton;
    private final List<PaletteEntry> palette = new ArrayList<>();

    public RadialMenuEditorScreen() {
        super(Component.translatable("screen.magiciancraft.radial_editor"));
        this.editingStance = ClientSkillData.getMagicStance();
    }

    @Override
    protected void init() {
        double fit = Math.min((double) Math.max(1, width) / DESIGN_WIDTH,
                (double) Math.max(1, height) / DESIGN_HEIGHT);
        uiScale = Math.max(0.001D, Math.min(1.0D, fit));
        uiOffsetX = (width - DESIGN_WIDTH * uiScale) / 2.0D;
        uiOffsetY = (height - DESIGN_HEIGHT * uiScale) / 2.0D;
        centerX = WHEEL_CENTER_X;
        centerY = WHEEL_CENTER_Y;
        selectedSlot = -1;
        selectedAbility = null;
        awaitingKeybind = false;
        rebuildControls();
    }

    private void rebuildControls() {
        previousButton = new Rect(8, 5, 38, 14);
        nextButton = new Rect(52, 5, 38, 14);
        clearButton = new Rect(DESIGN_WIDTH - 72, 5, 64, 18);
        palette.clear();
        int index = 0;
        for (RadialAbility ability : RadialAbility.forStance(editingStance)) {
            if (!ClientSkillData.isAbilityUnlocked(ability)) {
                continue;
            }
            palette.add(new PaletteEntry(ability, PALETTE_X,
                    PALETTE_Y + index * PALETTE_ROW_STEP, PALETTE_WIDTH, PALETTE_HEIGHT));
            index++;
        }
    }

    private Component headerText() {
        return Component.translatable("screen.magiciancraft.radial_editor.header",
                Component.translatable("message.magiciancraft.stance."
                        + editingStance.getId() + ".name"));
    }

    private double toDesignX(double mouseX) {
        return (mouseX - uiOffsetX) / uiScale;
    }

    private double toDesignY(double mouseY) {
        return (mouseY - uiOffsetY) / uiScale;
    }

    /** Shortens long localized labels instead of letting them cross a control. */
    private String fitText(String value, int maxWidth) {
        if (value == null || value.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int textWidth = maxWidth - font.width(ellipsis);
        if (textWidth <= 0) {
            return "";
        }
        int end = 0;
        while (end < value.length()) {
            int next = value.offsetByCodePoints(end, 1);
            if (font.width(value.substring(0, next)) > textWidth) {
                break;
            }
            end = next;
        }
        return value.substring(0, end) + ellipsis;
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xF0151820);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        rebuildControls();
        renderBackground(graphics);
        double designMouseX = toDesignX(mouseX);
        double designMouseY = toDesignY(mouseY);

        graphics.pose().pushPose();
        graphics.pose().translate(uiOffsetX, uiOffsetY, 0.0D);
        float scale = (float) uiScale;
        graphics.pose().scale(scale, scale, 1.0F);

        Component header = headerText();
        int headerX = nextButton.x + nextButton.width + 12;
        int headerWidth = clearButton.x - headerX - 12;
        String fittedHeader = fitText(header.getString(), headerWidth);
        int fittedHeaderWidth = font.width(fittedHeader);
        int fittedHeaderX = headerX + Math.max(0, (headerWidth - fittedHeaderWidth) / 2);
        graphics.drawString(font, "[ < ]", previousButton.x, previousButton.y + 3, 0xFFFFD54A);
        graphics.drawString(font, Component.literal(fittedHeader), fittedHeaderX, 8, 0xFFFFFFFF);
        graphics.drawString(font, "[ > ]", nextButton.x, nextButton.y + 3, 0xFFFFD54A);
        RadialWheelDrawer.draw(graphics, font, editingStance, centerX, centerY,
                designMouseX, designMouseY, selectedSlot);

        Component selection = selectedAbility == null
                ? Component.translatable("screen.magiciancraft.radial_editor.select")
                : Component.translatable("screen.magiciancraft.radial_editor.selected",
                        Component.translatable(selectedAbility.getTitleKey()));
        int statusWidth = DESIGN_WIDTH - 16;
        graphics.drawString(font, fitText(selection.getString(), statusWidth),
                8, 260, 0xFFB9C7D8);
        if (awaitingKeybind && selectedAbility != null) {
            Component hint = Component.translatable(
                    "screen.magiciancraft.radial_editor.keybind_hint",
                    Component.translatable(selectedAbility.getTitleKey()));
            graphics.drawString(font, fitText(hint.getString(), statusWidth),
                    8, 274, 0xFFFFD54A);
            Component help = Component.translatable("screen.magiciancraft.radial_editor.keybind_help");
            graphics.drawString(font, fitText(help.getString(), statusWidth),
                    8, 288, 0xFFB9C7D8);
        }
        for (PaletteEntry entry : palette) {
            int color = entry.ability == selectedAbility ? 0xFF8A6A20 : 0xFF293444;
            graphics.fill(entry.rect.x, entry.rect.y, entry.rect.x + entry.rect.width,
                    entry.rect.y + entry.rect.height, color);
            String label = Component.translatable(entry.ability.getTitleKey()).getString()
                    + keybindSuffix(entry.ability);
            graphics.drawString(font, fitText(label, entry.rect.width - 8),
                    entry.rect.x + 4, entry.rect.y + 6, 0xFFFFFFFF);
        }
        graphics.fill(clearButton.x, clearButton.y, clearButton.x + clearButton.width,
                clearButton.y + clearButton.height, 0xFF603030);
        graphics.drawCenteredString(font, fitText("Clear", clearButton.width - 8),
                clearButton.x + clearButton.width / 2, clearButton.y + 5, 0xFFFFFFFF);
        graphics.pose().popPose();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double designMouseX = toDesignX(mouseX);
        double designMouseY = toDesignY(mouseY);
        if (previousButton.contains(designMouseX, designMouseY)) {
            switchStance(-1);
            return true;
        }
        if (nextButton.contains(designMouseX, designMouseY)) {
            switchStance(1);
            return true;
        }
        if (clearButton.contains(designMouseX, designMouseY)) {
            clearSelectedSlot();
            return true;
        }
        for (PaletteEntry entry : palette) {
            if (entry.rect.contains(designMouseX, designMouseY)) {
                selectedAbility = entry.ability;
                // Left click selects an ability for a wheel slot. Right click
                // explicitly starts physical-key capture, avoiding an
                // accidental key capture after assigning a slot.
                awaitingKeybind = button == 1;
                return true;
            }
        }
        int slot = RadialWheelGeometry.slotAt(designMouseX, designMouseY, centerX, centerY);
        if (slot >= 0) {
            selectedSlot = slot;
            if (button == 1) {
                clearSlot(slot);
            } else if (button == 0 && selectedAbility != null) {
                awaitingKeybind = false;
                assignSlot(slot, selectedAbility.getId());
            } else if (button == 0) {
                RadialAbility existing = RadialAbility.byId(
                        ClientSkillData.getRadialWheel(editingStance).get(slot));
                selectedAbility = existing;
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (awaitingKeybind && selectedAbility != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                awaitingKeybind = false;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                persistKeybind(selectedAbility, 0);
                awaitingKeybind = false;
                return true;
            }
            // V opens the wheel, Escape closes screens, and R is reserved for
            // the tap/hold Mana Mode and Meditation gesture.
            if (keyCode != GLFW.GLFW_KEY_V && keyCode != GLFW.GLFW_KEY_R && keyCode > 0) {
                persistKeybind(selectedAbility, keyCode);
                awaitingKeybind = false;
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void persistKeybind(RadialAbility ability, int keyCode) {
        if (keyCode < 0 || keyCode > 65535
                || (keyCode != 0 && !ClientSkillData.isAbilityUnlocked(ability))) {
            return;
        }
        ClientSkillData.updateAbilityKeybind(ability.getId(), keyCode);
        if (minecraft != null && minecraft.getConnection() != null) {
            SkillNetwork.channel().sendToServer(
                    new UpdateAbilityKeybindC2SPacket(ability.getId(), keyCode));
        }
    }

    private static String keybindSuffix(RadialAbility ability) {
        int keyCode = ClientSkillData.getAbilityKeybind(ability.getId());
        if (keyCode <= 0) {
            return "";
        }
        return " [" + InputConstants.Type.KEYSYM.getOrCreate(keyCode).getDisplayName() + "]";
    }

    private void switchStance(int direction) {
        editingStance = editingStance.toggle();
        selectedSlot = -1;
        selectedAbility = null;
        awaitingKeybind = false;
        rebuildControls();
    }

    private void assignSlot(int slot, String abilityId) {
        List<String> wheel = new ArrayList<>(ClientSkillData.getRadialWheel(editingStance));
        wheel.set(slot, abilityId);
        persistWheel(wheel);
    }

    private void clearSelectedSlot() {
        if (selectedSlot >= 0) {
            clearSlot(selectedSlot);
        }
    }

    private void clearSlot(int slot) {
        assignSlot(slot, "");
    }

    private void persistWheel(List<String> wheel) {
        ClientSkillData.updateRadialWheel(editingStance, wheel);
        if (minecraft != null && minecraft.getConnection() != null) {
            SkillNetwork.channel().sendToServer(new UpdateRadialWheelC2SPacket(editingStance, wheel));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class Rect {
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private Rect(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private static final class PaletteEntry {
        private final RadialAbility ability;
        private final Rect rect;

        private PaletteEntry(RadialAbility ability, int x, int y, int width, int height) {
            this.ability = ability;
            this.rect = new Rect(x, y, width, height);
        }
    }
}
