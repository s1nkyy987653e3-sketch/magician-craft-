package magiciancraft.network;

import magiciancraft.mana.ManaManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client request to toggle mana mode; the server remains authoritative. */
public final class ToggleManaModeC2SPacket {
    public static void encode(ToggleManaModeC2SPacket packet, FriendlyByteBuf buffer) {
        // Intentionally empty: a toggle request has no client-supplied state.
    }

    public static ToggleManaModeC2SPacket decode(FriendlyByteBuf buffer) {
        return new ToggleManaModeC2SPacket();
    }

    public static void handle(ToggleManaModeC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            ManaManager.toggle(sender, data);
        }
    }
}
