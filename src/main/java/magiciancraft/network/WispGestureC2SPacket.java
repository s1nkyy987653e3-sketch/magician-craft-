package magiciancraft.network;

import magiciancraft.mana.LightOrbManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/** Client intent for the Light Orb tap, double-tap, and hold gestures. */
public final class WispGestureC2SPacket {
    public enum Gesture {
        TAP,
        DOUBLE_TAP,
        DISMISS
    }

    private final Gesture gesture;

    public WispGestureC2SPacket(Gesture gesture) {
        this.gesture = Objects.requireNonNull(gesture, "gesture");
    }

    public Gesture getGesture() {
        return gesture;
    }

    public static void encode(WispGestureC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.gesture.ordinal());
    }

    public static WispGestureC2SPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        Gesture[] values = Gesture.values();
        if (ordinal < 0 || ordinal >= values.length) {
            throw new IllegalArgumentException("Invalid wisp gesture: " + ordinal);
        }
        return new WispGestureC2SPacket(values[ordinal]);
    }

    /** The server resolves the player's aim and active wisps; no target is trusted. */
    public static void handle(WispGestureC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            LightOrbManager.handleGesture(sender, data, packet.gesture);
        }
    }
}
