package magiciancraft.rune;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;

/** Block item with the same server-side skill enforcement as defensive pylons. */
public final class RuneBlockItem extends BlockItem {
    private final RuneType type;

    public RuneBlockItem(Block block, RuneType type) {
        super(block, new Properties());
        this.type = type;
    }

    public RuneType getType() {
        return type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!RuneAccess.canUse(context.getPlayer())) {
            RuneAccess.warnLocked(context.getPlayer());
            return InteractionResult.FAIL;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!context.getLevel().isClientSide && !RuneAccess.canUse(context.getPlayer())) {
            RuneAccess.warnLocked(context.getPlayer());
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.magiciancraft." + type.id() + ".description")
                .withStyle(ChatFormatting.GRAY));
    }
}
