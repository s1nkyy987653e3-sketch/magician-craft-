package magiciancraft;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Pure-magician item restrictions shared by combat and mining interactions. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class PureMagicianEvents {
    private PureMagicianEvents() {
    }

    /** Swords and every vanilla/modded digger tool are not magician tools. */
    public static boolean isBannedTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.getItem() instanceof SwordItem || stack.getItem() instanceof DiggerItem;
    }

    /**
     * Rejects a banned stack and gives server-side feedback. The return value is
     * independent of the logical side so client interactions can be cancelled
     * immediately while the server remains authoritative.
     */
    public static boolean rejectBannedTool(Player player, ItemStack stack) {
        if (!isBannedTool(stack)) {
            return false;
        }
        if (player != null && !player.level().isClientSide) {
            player.displayClientMessage(Component.translatable("message.magiciancraft.tool_ban"), true);
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 0.8F);
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (rejectBannedTool(player, player.getMainHandItem())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (rejectBannedTool(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (rejectBannedTool(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (rejectBannedTool(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
        }
    }
}
