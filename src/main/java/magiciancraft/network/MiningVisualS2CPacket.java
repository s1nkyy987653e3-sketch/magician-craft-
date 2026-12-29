package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Visual-only mining cue; entity physics and block state remain server-side. */
public final class MiningVisualS2CPacket {
    public enum Kind {
        TITAN_SLAM,
        QUARRY_IMPACT,
        MEGALITH_IMPACT
    }

    private final Kind kind;
    private final float strength;

    public MiningVisualS2CPacket(Kind kind, float strength) {
        this.kind = kind;
        this.strength = Float.isFinite(strength) ? Math.max(0.0F, Math.min(1.0F, strength)) : 0.0F;
    }

    public Kind getKind() {
        return kind;
    }

    public float getStrength() {
        return strength;
    }

    public static void encode(MiningVisualS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.kind.ordinal());
        buffer.writeFloat(packet.strength);
    }

    public static MiningVisualS2CPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        Kind[] kinds = Kind.values();
        if (ordinal < 0 || ordinal >= kinds.length) {
            throw new IllegalArgumentException("Invalid mining visual kind: " + ordinal);
        }
        return new MiningVisualS2CPacket(kinds[ordinal], buffer.readFloat());
    }

    /** Called on the client main thread through the installed client-only handler. */
    public static void handle(MiningVisualS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientMiningVisual(packet);
    }
}
