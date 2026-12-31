package magiciancraft.pylon;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-side cancellation for pylon recipes. Forge 1.20.1 exposes crafting as
 * a post-craft, non-cancelable event, so the guard removes the marked result
 * and restores the complete grid instead of issuing an unconditional refund.
 */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class PylonCraftingGuard {
    private static final String DENIED_KEY = "MagicianCraftDeniedPylon";
    private static final ArrayDeque<PendingCraft> PENDING = new ArrayDeque<>();

    private PylonCraftingGuard() {
    }

    private static final class PendingCraft {
        private final ServerPlayer player;
        private final PylonType type;
        private final List<ItemStack> gridSnapshot;
        private final int craftedCount;
        private final long gameTime;

        private PendingCraft(ServerPlayer player, PylonType type, List<ItemStack> gridSnapshot,
                             int craftedCount, long gameTime) {
            this.player = player;
            this.type = type;
            this.gridSnapshot = gridSnapshot;
            this.craftedCount = craftedCount;
            this.gameTime = gameTime;
        }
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
        int craftedCount = Math.max(1, result.getCount());
        result.getOrCreateTag().putBoolean(DENIED_KEY, true);
        result.setCount(0);
        PylonAccess.warnLocked(player);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        long gameTime = serverPlayer.level().getGameTime();
        // checkTakeAchievements can be reached more than once for one take
        // operation. Do not queue a second refund for the same server tick.
        for (PendingCraft pending : PENDING) {
            if (pending.player == serverPlayer && pending.gameTime == gameTime) {
                return;
            }
        }
        Container grid = event.getInventory();
        List<ItemStack> snapshot = new ArrayList<>();
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            snapshot.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        // Clearing the grid prevents vanilla's subsequent take operation from
        // consuming the snapshot. If the event is already post-consumption,
        // restoreGrid below supplies the missing recipe inputs as well.
        grid.clearContent();
        PENDING.add(new PendingCraft(serverPlayer, type, snapshot, craftedCount, gameTime));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        PendingCraft pending;
        while ((pending = PENDING.poll()) != null) {
            ServerPlayer player = pending.player;
            if (player.isRemoved() || player.level().isClientSide) {
                continue;
            }
            removeDeniedResults(player);
            restoreGrid(player, pending);
            player.containerMenu.broadcastChanges();
        }
    }

    private static void removeDeniedResults(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isDenied(stack)) {
                stack.setCount(0);
            }
        }
        for (Slot slot : player.containerMenu.slots) {
            if (isDenied(slot.getItem())) {
                slot.set(ItemStack.EMPTY);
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

    private static void restoreGrid(ServerPlayer player, PendingCraft pending) {
        for (ItemStack stack : pending.gridSnapshot) {
            if (!stack.isEmpty()) {
                give(player, stack.copy());
            }
        }
        Block block = switch (pending.type) {
            case LAPIS -> Blocks.LAPIS_BLOCK;
            case REDSTONE -> Blocks.REDSTONE_BLOCK;
            case IRON -> Blocks.IRON_BLOCK;
        };
        giveMissing(player, pending.gridSnapshot, block.asItem(), 4 * pending.craftedCount);
        giveMissing(player, pending.gridSnapshot, Items.DIAMOND, pending.craftedCount);
        giveMissing(player, pending.gridSnapshot, MagicianItems.CORRUPTION_SHARD.get(),
                4 * pending.craftedCount);
    }

    private static void giveMissing(ServerPlayer player, List<ItemStack> snapshot,
                                    Item item, int required) {
        int remaining = 0;
        for (ItemStack stack : snapshot) {
            if (stack.getItem() == item) {
                remaining += stack.getCount();
            }
        }
        int missing = Math.max(0, required - remaining);
        if (missing > 0) {
            give(player, new ItemStack(item, missing));
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
    }
}
