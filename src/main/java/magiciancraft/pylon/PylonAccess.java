package magiciancraft.pylon;

import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Server-authoritative skill checks shared by crafting, placement and use. */
public final class PylonAccess {
    private PylonAccess() {
    }

    public static boolean canUse(Player player) {
        if (player == null) {
            return false;
        }
        return SkillCapabilities.get(player)
                .map(data -> SkillTree.isUnlocked(SkillNode.MINING_ARCHITECTURE, data))
                .orElse(false);
    }

    public static void warnLocked(Player player) {
        if (player != null && !player.level().isClientSide) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.pylon.locked").withStyle(ChatFormatting.RED), true);
        }
    }

    public static void warnOverloaded(Player player) {
        if (player != null && !player.level().isClientSide) {
            player.displayClientMessage(Component.literal(PylonRules.OVERLOAD_WARNING)
                    .withStyle(ChatFormatting.RED), true);
        }
    }
}
