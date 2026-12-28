package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.network.CastRadialAbilityC2SPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Hold-V wheel; release over an assigned, unlocked slice to quick-cast it. */
public final class RadialWheelScreen extends Screen {
    private final MagicStance stance;
    private int centerX;
    private int centerY;
    private double cursorX;
    private double cursorY;
    private boolean released;

    public RadialWheelScreen(MagicStance stance) {
        super(Component.translatable("screen.magiciancraft.radial_wheel"));
        this.stance = stance == null ? MagicStance.MINING : stance;
    }

    @Override
    protected void init() {
        centerX = width / 2;
        centerY = height / 2;
        cursorX = centerX;
        cursorY = centerY;
        released = false;
        if (minecraft != null) {
            // Vanilla centers the cursor when a screen releases mouse grab.
            minecraft.mouseHandler.releaseMouse();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xB0101820);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        RadialWheelDrawer.draw(graphics, font, stance, centerX, centerY,
                cursorX, cursorY, -1);
        int slot = RadialWheelGeometry.slotAt(cursorX, cursorY, centerX, centerY);
        if (slot >= 0) {
            String id = ClientSkillData.getRadialWheel(stance).get(slot);
            RadialAbility ability = RadialAbility.byId(id);
            if (ability != null) {
                graphics.renderComponentTooltip(font, List.of(
                        Component.translatable(ability.getTitleKey()),
                        Component.translatable(ClientSkillData.isAbilityUnlocked(ability)
                                ? "screen.magiciancraft.radial_ready"
                                : "screen.magiciancraft.radial_locked")), cursorX, cursorY);
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseMoved(double mouseX, double mouseY) {
        cursorX = mouseX;
        cursorY = mouseY;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        cursorX = mouseX;
        cursorY = mouseY;
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_V) {
            releaseAndClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** Idempotent fallback for input handlers which observe release on a client tick. */
    public void releaseAndClose() {
        if (released) {
            return;
        }
        released = true;
        int slot = RadialWheelGeometry.slotAt(cursorX, cursorY, centerX, centerY);
        if (slot >= 0 && minecraft != null && minecraft.getConnection() != null) {
            String id = ClientSkillData.getRadialWheel(stance).get(slot);
            RadialAbility ability = RadialAbility.byId(id);
            if (ability != null && ability.getStance() == stance
                    && ClientSkillData.isAbilityUnlocked(ability)) {
                SkillNetwork.channel().sendToServer(new CastRadialAbilityC2SPacket(slot));
            }
        }
        if (minecraft != null) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
