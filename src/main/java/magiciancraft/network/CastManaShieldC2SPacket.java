package magiciancraft.network;

import magiciancraft.combat.ManaShieldManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Dedicated, non-wheel Mana Shield activation intent. */
public final class CastManaShieldC2SPacket {
    public static void encode(CastManaShieldC2SPacket packet, FriendlyByteBuf buffer) {
        // The server decides whether activation is allowed; no client state is trusted.
    }

    public static CastManaShieldC2SPacket decode(FriendlyByteBuf buffer) {
        return new CastManaShieldC2SPacket();
    }

    public static void handle(CastManaShieldC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            ManaShieldManager.activate(sender, data);
        }
    }
}
