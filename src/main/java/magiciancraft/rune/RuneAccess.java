package magiciancraft.rune;

import magiciancraft.pylon.PylonAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Server-authoritative Mining Architecture checks for rune crafting and placement. */
public final class RuneAccess {
    private RuneAccess() {
    }

    public static boolean canUse(Player player) {
        return PylonAccess.canUse(player);
    }

    public static void warnLocked(Player player) {
        if (player != null && !player.level().isClientSide) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.rune.locked").withStyle(ChatFormatting.RED), true);
        }
    }
}
