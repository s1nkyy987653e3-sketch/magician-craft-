package magiciancraft.rune;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Forge 1.20.1 crafting is post-craft and non-cancelable. Deny the marked
 * result and restore the complete grid on the server, as the pylon guard does.
 */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class RuneCraftingGuard {
    private static final String DENIED_KEY = "MagicianCraftDeniedRune";
    private static final ArrayDeque<PendingCraft> PENDING = new ArrayDeque<>();

    private RuneCraftingGuard() {
    }

    private static final class PendingCraft {
        private final ServerPlayer player;
        private final RuneType type;
        private final List<ItemStack> gridSnapshot;
        private final int crafts;
        private final long gameTime;

        private PendingCraft(ServerPlayer player, RuneType type, List<ItemStack> gridSnapshot,
                             int crafts, long gameTime) {
            this.player = player;
            this.type = type;
            this.gridSnapshot = gridSnapshot;
            this.crafts = crafts;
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
        RuneType type = Runes.typeForItem(result.getItem());
        if (type == null || RuneAccess.canUse(player)) {
            return;
        }
        int crafts = Math.max(1, result.getCount() / 2);
        result.getOrCreateTag().putBoolean(DENIED_KEY, true);
        result.setCount(0);
        RuneAccess.warnLocked(player);
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        long gameTime = serverPlayer.level().getGameTime();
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
        grid.clearContent();
        PENDING.add(new PendingCraft(serverPlayer, type, snapshot, crafts, gameTime));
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
        giveMissing(player, pending.gridSnapshot, Items.STONE_SLAB, pending.crafts);
        giveMissing(player, pending.gridSnapshot, MagicianItems.CORRUPTION_SHARD.get(),
                2 * pending.crafts);
        giveMissing(player, pending.gridSnapshot, additionalIngredient(pending.type), pending.crafts);
    }

    private static Item additionalIngredient(RuneType type) {
        return switch (type) {
            case BLAST -> Items.GUNPOWDER;
            case BINDING -> Items.IRON_INGOT;
            case EXHAUSTION -> Items.LAPIS_LAZULI;
        };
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
