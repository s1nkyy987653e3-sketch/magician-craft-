package magiciancraft.client.gui;

import magiciancraft.client.ClientAbilityCooldownData;
import magiciancraft.client.ClientSkillData;
import magiciancraft.skills.RadialAbility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Compact vertical bottom-right quickbar for physical-key abilities. */
public final class AbilityQuickbar {
    private static final int SLOT = 24;
    private static final int RIGHT_MARGIN = 28;
    private static final int BOTTOM_MARGIN = 28;
    private static final int BOTTOM_PADDING = 10;

    private AbilityQuickbar() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                              int screenWidth, int screenHeight) {
        Minecraft minecraft = gui.getMinecraft();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        List<Map.Entry<String, Integer>> bound = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : ClientSkillData.getAbilityKeybinds().entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0
                    && RadialAbility.byId(entry.getKey()) != null) {
                bound.add(entry);
            }
        }
        if (bound.isEmpty()) {
            return;
        }
        bound.sort((left, right) -> {
            int byKey = Integer.compare(left.getValue(), right.getValue());
            return byKey != 0 ? byKey : left.getKey().compareTo(right.getKey());
        });

        // A radial wheel has eight slots. Do not hide entries behind a smaller
        // arbitrary limit; the vertical stack simply grows upward.
        int count = Math.min(bound.size(), RadialAbility.WHEEL_SLOTS);
        int x = slotX(screenWidth);
        for (int index = 0; index < count; index++) {
            int y = slotY(screenHeight, index);
            Map.Entry<String, Integer> entry = bound.get(index);
            RadialAbility ability = RadialAbility.byId(entry.getKey());
            drawSlot(graphics, minecraft, ability, entry.getValue(), x, y);
        }
    }

    static int slotX(int screenWidth) {
        return screenWidth - RIGHT_MARGIN;
    }

    static int slotY(int screenHeight, int index) {
        return screenHeight - BOTTOM_MARGIN - index * SLOT;
    }

    /** The requested anchors are centers; this inset leaves a 10 px bottom margin. */
    static int slotLeft(int anchorX) {
        return anchorX - SLOT / 2;
    }

    static int slotTop(int anchorY) {
        return anchorY + BOTTOM_MARGIN - BOTTOM_PADDING - SLOT;
    }

    private static void drawSlot(GuiGraphics graphics, Minecraft minecraft,
                                 RadialAbility ability, int keyCode, int anchorX, int anchorY) {
        int x = slotLeft(anchorX);
        int y = slotTop(anchorY);
        graphics.fill(x - 1, y - 1, x + SLOT + 1, y + SLOT + 1, 0xAA101820);
        graphics.fill(x, y, x + SLOT, y + SLOT, 0xFF26364A);
        graphics.renderItem(icon(ability), x + 4, y + 6);

        int remaining = ClientAbilityCooldownData.getRemainingTicks(ability.getId());
        int duration = ClientAbilityCooldownData.getDurationTicks(ability.getId());
        if (remaining > 0 && duration > 0) {
            float fraction = Math.max(0.0F, Math.min(1.0F, remaining / (float) duration));
            int sweep = Math.max(1, Math.round(SLOT * fraction));
            graphics.fill(x, y, x + SLOT, y + sweep, 0xB0101820);
            graphics.fill(x, y + sweep - 1, x + SLOT, y + sweep, 0x66B9C7D8);
        }

        drawKeyBadge(graphics, minecraft, keyCode, x, y);
    }

    /** Draw last, with a raised pose and a dark pill so icons cannot wash out text. */
    private static void drawKeyBadge(GuiGraphics graphics, Minecraft minecraft,
                                     int keyCode, int x, int y) {
        String label = KeyLabel.format(keyCode);
        int labelWidth = minecraft.font.width(label);
        int labelX = x + SLOT - labelWidth - 2;
        int labelY = y + 2;
        graphics.pose().pushPose();
        graphics.pose().translate(0.0D, 0.0D, 100.0D);
        graphics.fill(labelX - 2, labelY - 1, labelX + labelWidth + 2,
                labelY + minecraft.font.lineHeight + 2, 0xE0101820);
        graphics.drawString(minecraft.font, label, labelX, labelY, 0xFFFFFFFF);
        graphics.pose().popPose();
    }

    private static ItemStack icon(RadialAbility ability) {
        return switch (ability) {
            case TITAN_SLAM -> new ItemStack(Items.STONE_PICKAXE);
            case TELEKINETIC_QUARRY -> new ItemStack(Items.DIAMOND_PICKAXE);
            case RAPID_FISTS -> new ItemStack(Items.IRON_SWORD);
            case LEVITATION -> new ItemStack(Items.FEATHER);
            case SLAM -> new ItemStack(Items.ANVIL);
            case INCINERATION -> new ItemStack(Items.BLAZE_POWDER);
            case MANA_BLADE -> new ItemStack(Items.AMETHYST_SHARD);
            case FROST_NOVA -> new ItemStack(Items.SNOWBALL);
            case TELEKINETIC_ARSENAL -> new ItemStack(Items.QUARTZ);
            case DASH -> new ItemStack(Items.ENDER_PEARL);
            case DOUBLE_JUMP -> new ItemStack(Items.FEATHER);
            case FLIGHT -> new ItemStack(Items.ELYTRA);
            case EARTH_RUPTURE -> new ItemStack(Items.DIRT);
            case MEGALITH -> new ItemStack(Items.STONE);
            case MEDITATION -> new ItemStack(Items.BEACON);
            case LIGHT_ORB -> new ItemStack(Items.LIGHT);
        };
    }
}
