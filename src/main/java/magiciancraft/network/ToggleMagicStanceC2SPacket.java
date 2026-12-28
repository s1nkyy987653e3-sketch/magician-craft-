package magiciancraft.network;

import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client intent to change stance; all stance state is decided by the server. */
public final class ToggleMagicStanceC2SPacket {
    public static void encode(ToggleMagicStanceC2SPacket packet, FriendlyByteBuf buffer) {
        // Intentionally empty: the client cannot choose the resulting stance.
    }

    public static ToggleMagicStanceC2SPacket decode(FriendlyByteBuf buffer) {
        return new ToggleMagicStanceC2SPacket();
    }

    public static void handle(ToggleMagicStanceC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data == null) {
            return;
        }

        MagicStance stance = data.getMagicStance().toggle();
        data.setMagicStance(stance);
        SkillNetwork.sync(sender, data);

        ChatFormatting frameColor = stance == MagicStance.COMBAT
                ? ChatFormatting.DARK_RED : ChatFormatting.AQUA;
        ChatFormatting valueColor = stance == MagicStance.COMBAT
                ? ChatFormatting.GOLD : ChatFormatting.GREEN;
        Component value = Component.translatable(
                "message.magiciancraft.stance." + stance.getId() + ".name")
                .withStyle(valueColor, ChatFormatting.BOLD);
        Component message = Component.translatable(
                "message.magiciancraft.stance." + stance.getId(), value)
                .withStyle(frameColor, ChatFormatting.BOLD);
        sender.displayClientMessage(message, true);
        sender.playNotifySound(stance == MagicStance.COMBAT
                        ? SoundEvents.ANVIL_USE : SoundEvents.NOTE_BLOCK_PLING,
                SoundSource.PLAYERS, 1.0F, stance == MagicStance.COMBAT ? 0.8F : 1.2F);
    }
}
