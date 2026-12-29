package magiciancraft.network;

import magiciancraft.skills.RadialWheelManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Physical-key intent; the server resolves the key through its saved map. */
public final class CastAbilityKeyC2SPacket {
    private final int keyCode;

    public CastAbilityKeyC2SPacket(int keyCode) {
        if (keyCode <= 0 || keyCode > 65535) {
            throw new IllegalArgumentException("Invalid physical key code");
        }
        this.keyCode = keyCode;
    }

    public int getKeyCode() {
        return keyCode;
    }

    public static void encode(CastAbilityKeyC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.keyCode);
    }

    public static CastAbilityKeyC2SPacket decode(FriendlyByteBuf buffer) {
        return new CastAbilityKeyC2SPacket(buffer.readVarInt());
    }

    public static void handle(CastAbilityKeyC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            RadialWheelManager.castKeybind(sender, data, packet.keyCode);
        }
    }
}
