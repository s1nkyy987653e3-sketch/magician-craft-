package magiciancraft.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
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

/** Compact bottom-right quickbar for abilities assigned to physical keys. */
public final class AbilityQuickbar {
    private static final int SLOT = 24;
    private static final int GAP = 2;
    private static final int COLUMNS = 4;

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
        int rows = (bound.size() + COLUMNS - 1) / COLUMNS;
        int columns = Math.min(COLUMNS, bound.size());
        int totalWidth = columns * SLOT + (columns - 1) * GAP;
        int startX = Math.max(2, screenWidth - totalWidth - 4);
        int startY = Math.max(2, screenHeight - 54 - rows * SLOT - (rows - 1) * GAP);

        for (int i = 0; i < bound.size(); i++) {
            int column = i % COLUMNS;
            int row = i / COLUMNS;
            int x = startX + column * (SLOT + GAP);
            int y = startY + row * (SLOT + GAP);
            Map.Entry<String, Integer> entry = bound.get(i);
            RadialAbility ability = RadialAbility.byId(entry.getKey());
            drawSlot(graphics, minecraft, ability, entry.getValue(), x, y);
        }
    }

    private static void drawSlot(GuiGraphics graphics, Minecraft minecraft,
                                 RadialAbility ability, int keyCode, int x, int y) {
        graphics.fill(x - 1, y - 1, x + SLOT + 1, y + SLOT + 1, 0xAA101820);
        graphics.fill(x, y, x + SLOT, y + SLOT, 0xFF26364A);
        graphics.renderItem(icon(ability), x + 4, y + 3);

        int remaining = ClientAbilityCooldownData.getRemainingTicks(ability.getId());
        int duration = ClientAbilityCooldownData.getDurationTicks(ability.getId());
        if (remaining > 0 && duration > 0) {
            float fraction = Math.max(0.0F, Math.min(1.0F, remaining / (float) duration));
            int sweep = Math.max(1, Math.round(SLOT * fraction));
            graphics.fill(x, y, x + SLOT, y + sweep, 0xB0101820);
            graphics.fill(x, y + sweep - 1, x + SLOT, y + sweep, 0x66B9C7D8);
        }

        String keyName = InputConstants.Type.KEYSYM.getOrCreate(keyCode).getDisplayName().getString();
        String label = "[" + keyName + "]";
        int labelWidth = minecraft.font.width(label);
        int labelX = Math.max(x + 1, x + SLOT - labelWidth - 2);
        int labelY = y + SLOT - 10;
        graphics.fill(labelX - 1, labelY - 1, x + SLOT - 1, y + SLOT - 1, 0xC0101820);
        graphics.drawString(minecraft.font, label, labelX, labelY, 0xFFFFFFFF);
    }

    private static ItemStack icon(RadialAbility ability) {
        return switch (ability) {
            case TITAN_SLAM -> new ItemStack(Items.STONE_PICKAXE);
            case TELEKINETIC_QUARRY -> new ItemStack(Items.DIAMOND_PICKAXE);
            case RAPID_FISTS -> new ItemStack(Items.IRON_SWORD);
            case LEVITATION -> new ItemStack(Items.FEATHER);
            case SLAM -> new ItemStack(Items.ANVIL);
            case INCINERATION -> new ItemStack(Items.BLAZE_POWDER);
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
