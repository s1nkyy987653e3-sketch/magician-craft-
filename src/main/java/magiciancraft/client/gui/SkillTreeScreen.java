package magiciancraft.client.gui;

import magiciancraft.client.ClientSkillData;
import magiciancraft.client.network.ClientSkillNetwork;
import magiciancraft.entity.MagicianItems;
import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Client-only skill tree screen with pan, zoom and category XP indicators. */
public final class SkillTreeScreen extends Screen {
    // Eighteen-pixel buttons leave a four-pixel gap on the 22px grid.
    private static final int NODE_SIZE = SkillTreeLayout.DEFAULT_NODE_SIZE;
    private static final double PAN_SPEED = 4.0D;

    private final Screen parent;
    private final Map<SkillNode, SkillNodeButton> nodeButtons = new EnumMap<>(SkillNode.class);
    private final Set<Integer> pressedPanKeys = new HashSet<>();
    private final SkillTreeCamera camera = new SkillTreeCamera(0, 0);
    private SkillTreeLayout layout;
    private Set<String> visibilitySnapshot = Set.of();
    private Map<String, Integer> levelSnapshot = Map.of();

    public SkillTreeScreen(Screen parent) {
        super(Component.translatable("screen.magiciancraft.skill_tree"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        nodeButtons.clear();
        camera.resize(width, height);
        // Keep the complete layout stable while hidden nodes are filtered out.
        layout = SkillTreeLayout.create(SkillNode.all(), NODE_SIZE);
        rebuildVisibleButtons();
    }

    private void rebuildVisibleButtons() {
        nodeButtons.clear();
        Set<String> unlocked = ClientSkillData.getUnlockedSkills();
        Map<String, Integer> levels = ClientSkillData.getSkillLevels();
        for (SkillNode node : SkillNode.all()) {
            if (!SkillTree.isVisible(node, unlocked, levels)) {
                continue;
            }
            // Buttons are rendered and dispatched manually so their virtual bounds
            // always match the inverse mouse transformation.
            nodeButtons.put(node, new SkillNodeButton(
                    layout.buttonX(node), layout.buttonY(node), NODE_SIZE, node, this));
        }
        visibilitySnapshot = new java.util.TreeSet<>(unlocked);
        levelSnapshot = new HashMap<>(levels);
    }

    private void refreshVisibility() {
        Set<String> unlocked = ClientSkillData.getUnlockedSkills();
        Map<String, Integer> levels = ClientSkillData.getSkillLevels();
        if (!visibilitySnapshot.equals(new java.util.TreeSet<>(unlocked))
                || !levelSnapshot.equals(levels)) {
            rebuildVisibleButtons();
        }
    }

    /** Rebuilds immediately after the authoritative client snapshot changes. */
    public void onSkillDataSync() {
        if (layout != null) {
            rebuildVisibleButtons();
        }
    }

    public boolean isUnlocked(SkillNode node) {
        return SkillTree.isUnlocked(node, ClientSkillData.getUnlockedSkills(),
                ClientSkillData.getSkillLevels());
    }

    public boolean isVisible(SkillNode node) {
        return SkillTree.isVisible(node, ClientSkillData.getUnlockedSkills(),
                ClientSkillData.getSkillLevels());
    }

    public boolean isAvailable(SkillNode node) {
        if (node != null && node.isApex() && getAvailableVoidHearts() < 1) {
            return false;
        }
        return SkillTree.canUnlock(node, ClientSkillData.getUnlockedSkills(),
                ClientSkillData.getSkillPoints(), ClientSkillData.getSkillLevels(),
                getAvailableDiamonds());
    }

    /** True for the other Apex choices after one element has been attuned. */
    public boolean isApexBlocked(SkillNode node) {
        if (node == null || !node.isApex() || isUnlocked(node)) {
            return false;
        }
        for (String id : ClientSkillData.getUnlockedSkills()) {
            SkillNode unlocked = SkillNode.canonicalNode(id);
            if (unlocked != null && unlocked.isApex() && unlocked != node) {
                return true;
            }
        }
        return false;
    }

    public int getAvailableVoidHearts() {
        return countCatalyst(Minecraft.getInstance(), MagicianItems.VOID_HEART.get());
    }

    /** Matches the server transaction, including catalysts in the crafting grid. */
    public int getAvailableDiamonds() {
        return countCatalyst(Minecraft.getInstance(), Items.DIAMOND);
    }

    private static int countCatalyst(Minecraft minecraft, Item item) {
        if (minecraft.player == null) {
            return 0;
        }
        int count = minecraft.player.getInventory().countItem(item);
        var craftingSlots = minecraft.player.inventoryMenu.getCraftSlots();
        for (int slot = 0; slot < craftingSlots.getContainerSize(); slot++) {
            ItemStack stack = craftingSlots.getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Shows the purchased level of a consolidated node, or its legacy tier. */
    public int getDisplayedTier(SkillNode node) {
        if (node.isMultiLevel()) {
            return ClientSkillData.getSkillLevel(node.getId());
        }
        return node.getTier();
    }

    public void requestUnlock(SkillNode node) {
        if (isAvailable(node)) {
            ClientSkillNetwork.requestUnlock(node.getId());
        }
    }

    private float toTreeX(double mouseX) {
        return camera.toTreeX(mouseX);
    }

    private float toTreeY(double mouseY) {
        return camera.toTreeY(mouseY);
    }

    private static boolean isInside(SkillNodeButton button, float x, float y) {
        return SkillTreeLayout.contains(button.getX(), button.getY(),
                button.getWidth(), button.getHeight(), x, y);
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
        refreshVisibility();
        float treeMouseX = toTreeX(mouseX);
        float treeMouseY = toTreeY(mouseY);
        renderBackground(graphics);

        graphics.pose().pushPose();
        graphics.pose().translate(camera.getOffsetX(), camera.getOffsetY(), 0.0D);
        float renderZoom = (float) camera.getZoom();
        graphics.pose().scale(renderZoom, renderZoom, 1.0F);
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
        for (SkillNodeButton child : nodeButtons.values()) {
            SkillNode node = child.getNode();
            SkillNode parentNode = node.getParent();
            if (parentNode == null) {
                continue;
            }
            SkillNodeButton childButton = nodeButtons.get(node);
            SkillNodeButton parentButton = nodeButtons.get(parentNode);
            if (childButton == null || parentButton == null) {
                continue;
            }
            boolean active = isUnlocked(node) || isAvailable(node);
            int color = active ? 0xFF000000 | node.getColor() : 0xFF55545C;
            // The minimalist grid uses direct, crisp connectors rather than arcs.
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
            graphics.fill(x1, y1, x1 + 1, y1 + 1, color);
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

    /** Draws the XP bars along the bottom edge and returns whether one is hovered. */
    private boolean drawExperienceBars(GuiGraphics graphics, int mouseX, int mouseY) {
        int barWidth = Math.min(150, Math.max(90, width / 4));
        int x = 8;
        int categoryCount = ExperienceCategory.values().length;
        int y = height - 28 - (categoryCount - 1) * 20;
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
            int currentLevel = ClientSkillData.getSkillLevel(node.getId());
            if (node.isMultiLevel()) {
                lines.add(Component.translatable("skill.magiciancraft.level",
                        currentLevel, node.getMaxLevel()).withStyle(ChatFormatting.AQUA));
            } else if (node.getTier() > 0) {
                lines.add(Component.translatable("skill.magiciancraft.tier", node.getTier())
                        .withStyle(ChatFormatting.AQUA));
            }
            boolean apexBlocked = isApexBlocked(node);
            for (String line : wrap(node.getDescription().getString(), 220)) {
                lines.add(Component.literal(line).withStyle(
                        apexBlocked ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE));
            }
            if (apexBlocked) {
                lines.add(Component.translatable("skill.magiciancraft.apex.exclusive")
                        .withStyle(ChatFormatting.GRAY));
            }
            boolean unlocked = isUnlocked(node);
            boolean available = isAvailable(node);
            if (node.isMultiLevel() && currentLevel >= node.getMaxLevel()) {
                lines.add(Component.translatable("skill.magiciancraft.status.maxed")
                        .withStyle(ChatFormatting.GREEN));
            } else if (available) {
                lines.add(Component.translatable(node.isMultiLevel() && unlocked
                                ? "skill.magiciancraft.status.upgrade_available"
                                : "skill.magiciancraft.status.available")
                        .withStyle(ChatFormatting.YELLOW));
            } else if (unlocked) {
                lines.add(Component.translatable("skill.magiciancraft.status.unlocked")
                        .withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.translatable("skill.magiciancraft.status.locked")
                        .withStyle(ChatFormatting.GRAY));
            }
            boolean hasNextPurchase = node.isMultiLevel()
                    ? currentLevel < node.getMaxLevel() : currentLevel <= 0;
            if (hasNextPurchase) {
                if (node.isApex()) {
                    lines.add(Component.translatable("skill.magiciancraft.apex.cost")
                            .withStyle(available ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                } else {
                    int pointCost = SkillTree.getCost(node, ClientSkillData.getUnlockedSkills(),
                            ClientSkillData.getSkillLevels());
                    int diamondCost = SkillTree.getDiamondCost(node,
                            ClientSkillData.getUnlockedSkills(), ClientSkillData.getSkillLevels());
                    MutableComponent diamondText = Component.literal(Integer.toString(diamondCost));
                    if (getAvailableDiamonds() < diamondCost) {
                        // A missing catalyst is red regardless of the point balance.
                        diamondText.withStyle(ChatFormatting.RED);
                    }
                    lines.add(Component.translatable("skill.magiciancraft.cost",
                            pointCost, diamondText).withStyle(available
                            ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                }
            }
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
        refreshVisibility();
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
        // The camera keeps the point under the cursor fixed, including at limits.
        camera.zoomAt(mouseX, mouseY, delta);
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
        double dx = 0.0D;
        double dy = 0.0D;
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
        camera.panBy(dx, dy);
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
