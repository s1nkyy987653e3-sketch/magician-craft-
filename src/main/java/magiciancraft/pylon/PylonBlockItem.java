package magiciancraft.pylon;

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

/** A block item which cannot bypass the server skill check during placement. */
public final class PylonBlockItem extends BlockItem {
    private final PylonType type;

    public PylonBlockItem(Block block) {
        super(block, new Properties());
        this.type = Pylons.typeForBlock(block);
    }

    public PylonType getType() {
        return type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!PylonAccess.canUse(context.getPlayer())) {
            PylonAccess.warnLocked(context.getPlayer());
            return InteractionResult.FAIL;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!context.getLevel().isClientSide && !PylonAccess.canUse(context.getPlayer())) {
            PylonAccess.warnLocked(context.getPlayer());
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        if (type != null) {
            tooltip.add(Component.translatable("item.magiciancraft." + type.id() + ".description")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
