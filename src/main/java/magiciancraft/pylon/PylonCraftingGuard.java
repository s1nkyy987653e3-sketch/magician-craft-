package magiciancraft.pylon;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge 1.20.1 exposes crafting as a post-craft notification. Deny the marked
 * result immediately and refund the exact shaped-recipe inputs after the
 * vanilla take operation has finished, preventing both output and duping.
 */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class PylonCraftingGuard {
    private static final String DENIED_KEY = "MagicianCraftDeniedPylon";

    private PylonCraftingGuard() {
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        ItemStack result = event.getCrafting();
        PylonType type = Pylons.typeForItem(result.getItem());
        if (type == null || PylonAccess.canUse(player)) {
            return;
        }
        result.getOrCreateTag().putBoolean(DENIED_KEY, true);
        result.setCount(0);
        PylonAccess.warnLocked(player);
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.getServer() != null) {
            serverPlayer.getServer().execute(() -> {
                removeDeniedResults(serverPlayer);
                refundInputs(serverPlayer, type);
                serverPlayer.containerMenu.broadcastChanges();
            });
        }
    }

    private static void removeDeniedResults(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isDenied(stack)) {
                stack.setCount(0);
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (isDenied(carried)) {
            carried.setCount(0);
        }
    }

    private static boolean isDenied(ItemStack stack) {
        return !stack.isEmpty() && stack.hasTag()
                && stack.getOrCreateTag().getBoolean(DENIED_KEY);
    }

    private static void refundInputs(ServerPlayer player, PylonType type) {
        net.minecraft.world.level.block.Block block = switch (type) {
            case LAPIS -> Blocks.LAPIS_BLOCK;
            case REDSTONE -> Blocks.REDSTONE_BLOCK;
            case IRON -> Blocks.IRON_BLOCK;
        };
        give(player, new ItemStack(block, 4));
        give(player, new ItemStack(Items.DIAMOND));
        give(player, new ItemStack(MagicianItems.CORRUPTION_SHARD.get(), 4));
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
