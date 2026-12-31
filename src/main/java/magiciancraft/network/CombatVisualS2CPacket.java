package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Visual-only combat cue; server mechanics never depend on this packet. */
public final class CombatVisualS2CPacket {
    public enum Kind {
        LEVITATION_START,
        LEVITATION_IMPACT,
        LEVITATION_DEATH,
        SLAM_IMPACT,
        INCINERATION,
        FROST_NOVA
    }

    private final Kind kind;
    private final float strength;

    public CombatVisualS2CPacket(Kind kind, float strength) {
        this.kind = kind;
        this.strength = Float.isFinite(strength) ? Math.max(0.0F, Math.min(1.0F, strength)) : 0.0F;
    }

    public Kind getKind() {
        return kind;
    }

    public float getStrength() {
        return strength;
    }

    public static void encode(CombatVisualS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.kind.ordinal());
        buffer.writeFloat(packet.strength);
    }

    public static CombatVisualS2CPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        Kind[] kinds = Kind.values();
        if (ordinal < 0 || ordinal >= kinds.length) {
            throw new IllegalArgumentException("Invalid combat visual kind: " + ordinal);
        }
        return new CombatVisualS2CPacket(kinds[ordinal], buffer.readFloat());
    }

    /** Called on the client main thread through the installed client-only handler. */
    public static void handle(CombatVisualS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientCombatVisual(packet);
    }
}
