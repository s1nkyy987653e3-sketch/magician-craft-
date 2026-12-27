package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.client.network.ClientSkillNetwork;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Client-only skill tree screen. */
public final class SkillTreeScreen extends Screen {
    private static final int NODE_SIZE = 24;
    private static final int MIN_GRID_Y = -6;
    private static final int MAX_GRID_Y = 3;

    private final Screen parent;
    private final Map<SkillNode, SkillNodeButton> nodeButtons = new EnumMap<>(SkillNode.class);
    private int cellSize = 32;
    private int centerX;
    private int centerY;

    public SkillTreeScreen(Screen parent) {
        super(Component.translatable("screen.magiciancraft.skill_tree"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        nodeButtons.clear();
        int availableWidth = Math.max(1, width - 48);
        int availableHeight = Math.max(1, height - 36);
        cellSize = Math.max(18, Math.min(40, Math.min(availableWidth / 9, availableHeight / 9)));
        centerX = width / 2;
        centerY = height / 2 - (int) Math.round(((MIN_GRID_Y + MAX_GRID_Y) / 2.0D) * cellSize);

        for (SkillNode node : SkillNode.all()) {
            int x = centerX + node.getGridX() * cellSize - NODE_SIZE / 2;
            int y = centerY + node.getGridY() * cellSize - NODE_SIZE / 2;
            SkillNodeButton button = new SkillNodeButton(x, y, NODE_SIZE, node, this);
            nodeButtons.put(node, button);
            addRenderableWidget(button);
        }
    }

    public boolean isUnlocked(SkillNode node) {
        return SkillTree.isUnlocked(node, ClientSkillData.getUnlockedSkills());
    }

    public boolean isAvailable(SkillNode node) {
        return SkillTree.canUnlock(node, ClientSkillData.getUnlockedSkills(), ClientSkillData.getSkillPoints());
    }

    public void requestUnlock(SkillNode node) {
        if (isAvailable(node)) {
            ClientSkillNetwork.requestUnlock(node.getId());
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.fill(0, 0, width, height, 0xFF151820);
        for (int x = 0; x < width; x += 16) {
            graphics.fill(x, 0, Math.min(x + 1, width), height, 0xFF1B1F29);
        }
        for (int y = 0; y < height; y += 16) {
            graphics.fill(0, y, width, Math.min(y + 1, height), 0xFF1B1F29);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        drawConnections(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        drawSkillPoints(graphics);
        drawHoveredTooltip(graphics, mouseX, mouseY);
    }

    private void drawConnections(GuiGraphics graphics) {
        for (SkillNode node : SkillNode.all()) {
            SkillNode parentNode = node.getParent();
            if (parentNode == null) {
                continue;
            }
            SkillNodeButton childButton = nodeButtons.get(node);
            SkillNodeButton parentButton = nodeButtons.get(parentNode);
            if (childButton == null || parentButton == null) {
                continue;
            }
            int color = isUnlocked(node) ? 0xFFD8B44A : 0xFF55545C;
            drawLine(graphics,
                    parentButton.getX() + parentButton.getWidth() / 2,
                    parentButton.getY() + parentButton.getHeight() / 2,
                    childButton.getX() + childButton.getWidth() / 2,
                    childButton.getY() + childButton.getHeight() / 2,
                    color);
        }
    }

    /** Bresenham line made from small filled rectangles, avoiding texture dependencies. */
    private static void drawLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        int dx = Math.abs(x2 - x1);
        int sx = x1 < x2 ? 1 : -1;
        int dy = -Math.abs(y2 - y1);
        int sy = y1 < y2 ? 1 : -1;
        int error = dx + dy;
        while (true) {
            graphics.fill(x1, y1, x1 + 2, y1 + 2, color);
            if (x1 == x2 && y1 == y2) {
                break;
            }
            int doubled = 2 * error;
            if (doubled >= dy) {
                error += dy;
                x1 += sx;
            }
            if (doubled <= dx) {
                error += dx;
                y1 += sy;
            }
        }
    }

    private void drawSkillPoints(GuiGraphics graphics) {
        Component text = Component.translatable("screen.magiciancraft.skill_points",
                ClientSkillData.getSkillPoints());
        int textWidth = font.width(text);
        int x = width - textWidth - 8;
        graphics.fill(x - 4, 4, width - 4, 20, 0xAA000000);
        graphics.drawString(font, text, x, 8, 0xFFFFD54A);
    }

    private void drawHoveredTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (SkillNodeButton button : nodeButtons.values()) {
            if (mouseX < button.getX() || mouseX >= button.getX() + button.getWidth()
                    || mouseY < button.getY() || mouseY >= button.getY() + button.getHeight()) {
                continue;
            }
            SkillNode node = button.getNode();
            List<Component> lines = new ArrayList<>();
            lines.add(node.getTitle());
            for (String line : wrap(node.getDescription().getString(), 220)) {
                lines.add(Component.literal(line));
            }
            if (isUnlocked(node)) {
                lines.add(Component.translatable("skill.magiciancraft.status.unlocked")
                        .withStyle(ChatFormatting.GREEN));
            } else if (isAvailable(node)) {
                lines.add(Component.translatable("skill.magiciancraft.status.available")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                lines.add(Component.translatable("skill.magiciancraft.status.locked")
                        .withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.translatable("skill.magiciancraft.cost", node.getCost()));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
    }

    private List<String> wrap(String text, int maxWidth) {
        List<String> result = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && font.width(candidate) > maxWidth) {
                result.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            result.add(line.toString());
        }
        return result.isEmpty() ? List.of("") : result;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
