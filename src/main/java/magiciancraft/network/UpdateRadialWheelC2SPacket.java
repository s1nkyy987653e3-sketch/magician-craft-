package magiciancraft.network;

import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.RadialWheelManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Persists one complete eight-slot wheel after server-side validation. */
public final class UpdateRadialWheelC2SPacket {
    private static final int MAX_ID_LENGTH = 64;

    private final MagicStance stance;
    private final List<String> wheel;

    public UpdateRadialWheelC2SPacket(MagicStance stance, List<String> wheel) {
        this.stance = Objects.requireNonNull(stance, "stance");
        if (wheel == null || wheel.size() != RadialAbility.WHEEL_SLOTS) {
            throw new IllegalArgumentException("A radial wheel must contain exactly eight slots");
        }
        List<String> copy = new ArrayList<>(RadialAbility.WHEEL_SLOTS);
        for (String id : wheel) {
            String safe = id == null ? "" : id;
            if (safe.length() > MAX_ID_LENGTH) {
                throw new IllegalArgumentException("Radial ability id is too long");
            }
            copy.add(safe);
        }
        this.wheel = List.copyOf(copy);
    }

    public MagicStance getStance() {
        return stance;
    }

    public List<String> getWheel() {
        return wheel;
    }

    public static void encode(UpdateRadialWheelC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.stance.ordinal());
        buffer.writeVarInt(packet.wheel.size());
        for (String id : packet.wheel) {
            buffer.writeUtf(id, MAX_ID_LENGTH);
        }
    }

    public static UpdateRadialWheelC2SPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        MagicStance[] stances = MagicStance.values();
        if (ordinal < 0 || ordinal >= stances.length) {
            throw new IllegalArgumentException("Invalid radial stance: " + ordinal);
        }
        int size = buffer.readVarInt();
        if (size != RadialAbility.WHEEL_SLOTS) {
            throw new IllegalArgumentException("Invalid radial wheel size: " + size);
        }
        List<String> wheel = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            wheel.add(buffer.readUtf(MAX_ID_LENGTH));
        }
        return new UpdateRadialWheelC2SPacket(stances[ordinal], wheel);
    }

    /** Called on the server main thread by SimpleChannel.consumerMainThread. */
    public static void handle(UpdateRadialWheelC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null && !RadialWheelManager.update(
                sender, data, packet.stance, packet.wheel)) {
            SkillNetwork.sync(sender, data);
        }
    }
}
