package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.client.network.ClientSkillNetwork;
import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Client-only skill tree screen with pan, zoom and category XP indicators. */
public final class SkillTreeScreen extends Screen {
    private static final int NODE_SIZE = 24;
    private static final int MIN_CELL_SIZE = 30;
    private static final int MAX_CELL_SIZE = 42;
    private static final float PAN_SPEED = 4.0F;
    private static final float MIN_ZOOM = 0.5F;
    private static final float MAX_ZOOM = 2.0F;

    private final Screen parent;
    private final Map<SkillNode, SkillNodeButton> nodeButtons = new EnumMap<>(SkillNode.class);
    private final Set<Integer> pressedPanKeys = new HashSet<>();
    private int cellSize = 32;
    private float layoutCenterX;
    private float layoutCenterY;
    private float panX;
    private float panY;
    private float zoom = 1.0F;

    public SkillTreeScreen(Screen parent) {
        super(Component.translatable("screen.magiciancraft.skill_tree"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        nodeButtons.clear();
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (SkillNode node : SkillNode.all()) {
            minX = Math.min(minX, node.getGridX());
            maxX = Math.max(maxX, node.getGridX());
            minY = Math.min(minY, node.getGridY());
            maxY = Math.max(maxY, node.getGridY());
        }
        int columns = Math.max(1, maxX - minX + 1);
        int rows = Math.max(1, maxY - minY + 1);
        int availableWidth = Math.max(1, width - 48);
        int availableHeight = Math.max(1, height - 120);
        // Keep buttons from colliding on the wider organic layout. Smaller screens
        // intentionally use the existing WASD pan instead of shrinking nodes away.
        cellSize = Math.max(MIN_CELL_SIZE,
                Math.min(MAX_CELL_SIZE, Math.min(availableWidth / columns, availableHeight / rows)));
        // Centre the complete expanded grid in virtual tree space, independently of pan/zoom.
        layoutCenterX = -((minX + maxX) / 2.0F) * cellSize;
        layoutCenterY = -((minY + maxY) / 2.0F) * cellSize;

        for (SkillNode node : SkillNode.all()) {
            int x = Math.round(layoutCenterX + node.getGridX() * cellSize) - NODE_SIZE / 2;
            int y = Math.round(layoutCenterY + node.getGridY() * cellSize) - NODE_SIZE / 2;
            // Buttons are rendered and dispatched manually so their virtual bounds
            // always match the inverse mouse transformation.
            nodeButtons.put(node, new SkillNodeButton(x, y, NODE_SIZE, node, this));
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

    private float toTreeX(double mouseX) {
        return (float) ((mouseX - width / 2 - panX) / zoom);
    }

    private float toTreeY(double mouseY) {
        return (float) ((mouseY - height / 2 - panY) / zoom);
    }

    private static boolean isInside(SkillNodeButton button, float x, float y) {
        return x >= button.getX() && x < button.getX() + button.getWidth()
                && y >= button.getY() && y < button.getY() + button.getHeight();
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
        float treeMouseX = toTreeX(mouseX);
        float treeMouseY = toTreeY(mouseY);
        renderBackground(graphics);

        graphics.pose().pushPose();
        graphics.pose().translate(width / 2 + panX, height / 2 + panY, 0.0D);
        graphics.pose().scale(zoom, zoom, 1.0F);
        drawConnections(graphics);
        for (SkillNodeButton button : nodeButtons.values()) {
            button.renderTransformed(graphics, treeMouseX, treeMouseY, partialTick);
        }
        graphics.pose().popPose();

        drawSkillPoints(graphics);
        boolean xpTooltipVisible = drawExperienceBars(graphics, mouseX, mouseY);
        if (!xpTooltipVisible) {
            drawHoveredTooltip(graphics, mouseX, mouseY);
        }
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
            drawCurvedConnection(graphics,
                    parentButton.getX() + parentButton.getWidth() / 2,
                    parentButton.getY() + parentButton.getHeight() / 2,
                    childButton.getX() + childButton.getWidth() / 2,
                    childButton.getY() + childButton.getHeight() / 2,
                    connectionBend(node), color);
        }
    }

    /** A quadratic arc keeps each parent-child connection on the organic branch. */
    private static void drawCurvedConnection(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                                             float bend, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance < 1.0D) {
            drawLine(graphics, x1, y1, x2, y2, color);
            return;
        }
        double curve = Math.min(36.0D, distance * 0.22D) * bend;
        double controlX = (x1 + x2) / 2.0D - dy / distance * curve;
        double controlY = (y1 + y2) / 2.0D + dx / distance * curve;
        int segments = Math.max(8, (int) (distance / 4.0D));
        int previousX = x1;
        int previousY = y1;
        for (int step = 1; step <= segments; step++) {
            double t = (double) step / segments;
            double inverse = 1.0D - t;
            int nextX = (int) Math.round(inverse * inverse * x1
                    + 2.0D * inverse * t * controlX + t * t * x2);
            int nextY = (int) Math.round(inverse * inverse * y1
                    + 2.0D * inverse * t * controlY + t * t * y2);
            drawLine(graphics, previousX, previousY, nextX, nextY, color);
            previousX = nextX;
            previousY = nextY;
        }
    }

    private static float connectionBend(SkillNode node) {
        String id = node.getId();
        if (id.contains("mana_max") || id.contains("combat_fist")
                || id.contains("combat_slam") || id.contains("char_speed")) {
            return -1.0F;
        }
        if (id.contains("mana_regen") || id.contains("combat_levitation")
                || id.contains("combat_incineration") || id.contains("mining")) {
            return 1.0F;
        }
        return (node.getGridX() + node.getGridY()) % 2 == 0 ? 1.0F : -1.0F;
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

    /** Draws four unscaled XP bars along the bottom edge and returns whether one is hovered. */
    private boolean drawExperienceBars(GuiGraphics graphics, int mouseX, int mouseY) {
        int barWidth = Math.min(150, Math.max(90, width / 4));
        int x = 8;
        int y = height - 88;
        boolean tooltipVisible = false;
        for (ExperienceCategory category : ExperienceCategory.values()) {
            CategoryExperience progress = ClientSkillData.getProgress(category);
            int needed = ExperienceManager.xpNeeded(progress.level());
            float fraction = needed <= 0 ? 0.0F : Math.max(0.0F, Math.min(1.0F, progress.xp() / needed));
            int color = 0xFF000000 | category.getColor();
            Component label = Component.translatable("experience.magiciancraft.bar_label",
                    category.getDisplayName(), progress.level());
            graphics.drawString(font, label, x, y, color);
            int barY = y + 11;
            graphics.fill(x, barY, x + barWidth, barY + 6, 0xFF202128);
            int filled = (int) ((barWidth - 2) * fraction);
            if (filled > 0) {
                graphics.fill(x + 1, barY + 1, x + 1 + filled, barY + 5, color);
            }
            graphics.fill(x, barY, x + barWidth, barY + 1, 0xFF55545C);

            if (mouseX >= x && mouseX < x + barWidth && mouseY >= barY && mouseY < barY + 6) {
                List<Component> lines = new ArrayList<>();
                lines.add(category.getDisplayName());
                lines.add(Component.translatable("experience.magiciancraft.level", progress.level()));
                lines.add(Component.translatable("experience.magiciancraft.xp",
                        formatXp(progress.xp()), needed));
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                tooltipVisible = true;
            }
            y += 20;
        }
        return tooltipVisible;
    }

    private static String formatXp(float xp) {
        if (xp == Math.rint(xp) && xp <= Integer.MAX_VALUE) {
            return Integer.toString((int) xp);
        }
        return String.format(Locale.ROOT, "%.1f", xp);
    }

    private void drawHoveredTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        float treeMouseX = toTreeX(mouseX);
        float treeMouseY = toTreeY(mouseY);
        for (SkillNodeButton button : nodeButtons.values()) {
            if (!isInside(button, treeMouseX, treeMouseY)) {
                continue;
            }
            SkillNode node = button.getNode();
            List<Component> lines = new ArrayList<>();
            lines.add(node.getTitle());
            if (node.getTier() > 0) {
                lines.add(Component.translatable("skill.magiciancraft.tier", node.getTier())
                        .withStyle(ChatFormatting.AQUA));
            }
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            float treeMouseX = toTreeX(mouseX);
            float treeMouseY = toTreeY(mouseY);
            for (SkillNodeButton nodeButton : nodeButtons.values()) {
                if (isInside(nodeButton, treeMouseX, treeMouseY)) {
                    nodeButton.onClick(treeMouseX, treeMouseY);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        float treeX = toTreeX(mouseX);
        float treeY = toTreeY(mouseY);
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + (float) (delta * 0.1D)));
        // Keep the point under the cursor fixed while zooming, including at the limits.
        panX = (float) (mouseX - width / 2 - treeX * zoom);
        panY = (float) (mouseY - height / 2 - treeY * zoom);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isPanKey(keyCode)) {
            pressedPanKeys.add(keyCode);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (isPanKey(keyCode)) {
            pressedPanKeys.remove(keyCode);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    private static boolean isPanKey(int keyCode) {
        return keyCode == GLFW.GLFW_KEY_W || keyCode == GLFW.GLFW_KEY_A
                || keyCode == GLFW.GLFW_KEY_S || keyCode == GLFW.GLFW_KEY_D;
    }

    @Override
    public void tick() {
        float dx = 0.0F;
        float dy = 0.0F;
        if (pressedPanKeys.contains(GLFW.GLFW_KEY_A)) {
            dx -= PAN_SPEED;
        }
        if (pressedPanKeys.contains(GLFW.GLFW_KEY_D)) {
            dx += PAN_SPEED;
        }
        if (pressedPanKeys.contains(GLFW.GLFW_KEY_W)) {
            dy -= PAN_SPEED;
        }
        if (pressedPanKeys.contains(GLFW.GLFW_KEY_S)) {
            dy += PAN_SPEED;
        }
        panX += dx;
        panY += dy;
    }

    @Override
    public void onClose() {
        pressedPanKeys.clear();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public void removed() {
        pressedPanKeys.clear();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
