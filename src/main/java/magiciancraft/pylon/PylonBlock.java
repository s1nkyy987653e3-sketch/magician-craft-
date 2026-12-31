package magiciancraft.pylon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** One of the three pylon blocks; all gameplay state lives on the server. */
public final class PylonBlock extends BaseEntityBlock {
    private final PylonType type;

    public PylonBlock(PylonType type) {
        super(Properties.copy(net.minecraft.world.level.block.Blocks.STONE)
                .strength(2.0F, 6.0F));
        this.type = type;
    }

    public PylonType getType() {
        return type;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PylonBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                   BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Pylons.PYLON_ENTITY.get(),
                PylonBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!PylonAccess.canUse(player)) {
            PylonAccess.warnLocked(player);
            return InteractionResult.FAIL;
        }
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(pos) instanceof PylonBlockEntity pylon) {
            PylonNetwork.Activation result = PylonNetwork.activate(
                    (net.minecraft.server.level.ServerLevel) level, pos, serverPlayer, type);
            if (result == PylonNetwork.Activation.OVERLOADED) {
                pylon.setActive(false);
                pylon.setDormant(true);
                PylonAccess.warnOverloaded(player);
                return InteractionResult.FAIL;
            }
            pylon.setOwner(player.getUUID());
            pylon.setActive(result == PylonNetwork.Activation.ACTIVATED);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @Nullable LivingEntity entity, ItemStack stack) {
        super.setPlacedBy(level, pos, state, entity, stack);
        if (level.isClientSide || !(entity instanceof Player player)
                || !(level.getBlockEntity(pos) instanceof PylonBlockEntity pylon)) {
            return;
        }
        if (!PylonAccess.canUse(player)) {
            PylonAccess.warnLocked(player);
            level.removeBlock(pos, false);
            return;
        }
        pylon.setOwner(player.getUUID());
        boolean overloaded = PylonNetwork.register((net.minecraft.server.level.ServerLevel) level,
                pos, player.getUUID(), type);
        pylon.setDormant(overloaded);
        if (overloaded) {
            PylonAccess.warnOverloaded(player);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos,
                         BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            PylonNetwork.remove(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
