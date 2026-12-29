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
    private MagicStance editingStance;
    private int centerX;
    private int centerY;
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
        centerX = width / 2;
        centerY = Math.max(125, height / 2 - 35);
        selectedSlot = -1;
        selectedAbility = null;
        awaitingKeybind = false;
        rebuildControls();
    }

    private void rebuildControls() {
        Component header = headerText();
        int headerX = (width - font.width(header)) / 2;
        previousButton = new Rect(headerX - 44, 5, 38, 14);
        nextButton = new Rect(headerX + font.width(header) + 6, 5, 38, 14);
        clearButton = new Rect(width - 72, height - 25, 64, 18);
        palette.clear();
        int index = 0;
        for (RadialAbility ability : RadialAbility.forStance(editingStance)) {
            if (!ClientSkillData.isAbilityUnlocked(ability)) {
                continue;
            }
            int column = index % 2;
            int row = index / 2;
            palette.add(new PaletteEntry(ability,
                    8 + column * 174, height - 91 + row * 20, 166, 18));
            index++;
        }
    }

    private Component headerText() {
        return Component.translatable("screen.magiciancraft.radial_editor.header",
                Component.translatable("message.magiciancraft.stance."
                        + editingStance.getId() + ".name"));
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xF0151820);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        rebuildControls();
        renderBackground(graphics);
        Component header = headerText();
        int headerX = (width - font.width(header)) / 2;
        graphics.drawString(font, "[ < ]", previousButton.x, previousButton.y + 3, 0xFFFFD54A);
        graphics.drawString(font, header, headerX, 8, 0xFFFFFFFF);
        graphics.drawString(font, "[ > ]", nextButton.x, nextButton.y + 3, 0xFFFFD54A);
        RadialWheelDrawer.draw(graphics, font, editingStance, centerX, centerY,
                mouseX, mouseY, selectedSlot);

        Component selection = selectedAbility == null
                ? Component.translatable("screen.magiciancraft.radial_editor.select")
                : Component.translatable("screen.magiciancraft.radial_editor.selected",
                        Component.translatable(selectedAbility.getTitleKey()));
        graphics.drawString(font, selection, 8, centerY + 119, 0xFFB9C7D8);
        if (awaitingKeybind && selectedAbility != null) {
            graphics.drawString(font, Component.translatable(
                    "screen.magiciancraft.radial_editor.keybind_hint",
                    Component.translatable(selectedAbility.getTitleKey())),
                    8, centerY + 133, 0xFFFFD54A);
            graphics.drawString(font, Component.translatable(
                    "screen.magiciancraft.radial_editor.keybind_help"),
                    8, centerY + 145, 0xFFB9C7D8);
        }
        for (PaletteEntry entry : palette) {
            int color = entry.ability == selectedAbility ? 0xFF8A6A20 : 0xFF293444;
            graphics.fill(entry.rect.x, entry.rect.y, entry.rect.x + entry.rect.width,
                    entry.rect.y + entry.rect.height, color);
            String label = Component.translatable(entry.ability.getTitleKey()).getString()
                    + keybindSuffix(entry.ability);
            graphics.drawString(font, label, entry.rect.x + 4, entry.rect.y + 5, 0xFFFFFFFF);
        }
        graphics.fill(clearButton.x, clearButton.y, clearButton.x + clearButton.width,
                clearButton.y + clearButton.height, 0xFF603030);
        graphics.drawCenteredString(font, "Clear", clearButton.x + clearButton.width / 2,
                clearButton.y + 5, 0xFFFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (previousButton.contains(mouseX, mouseY)) {
            switchStance(-1);
            return true;
        }
        if (nextButton.contains(mouseX, mouseY)) {
            switchStance(1);
            return true;
        }
        if (clearButton.contains(mouseX, mouseY)) {
            clearSelectedSlot();
            return true;
        }
        for (PaletteEntry entry : palette) {
            if (entry.rect.contains(mouseX, mouseY)) {
                selectedAbility = entry.ability;
                // Left click selects an ability for a wheel slot. Right click
                // explicitly starts physical-key capture, avoiding an
                // accidental key capture after assigning a slot.
                awaitingKeybind = button == 1;
                return true;
            }
        }
        int slot = RadialWheelGeometry.slotAt(mouseX, mouseY, centerX, centerY);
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
            // V opens the radial wheel and Escape closes screens; keep those
            // controls unambiguous. Other physical keys can be assigned.
            if (keyCode != GLFW.GLFW_KEY_V && keyCode > 0) {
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
