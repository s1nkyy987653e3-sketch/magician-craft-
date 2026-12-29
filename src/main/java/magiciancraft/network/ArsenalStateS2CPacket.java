package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Authoritative Arsenal visibility and number of blocks not yet fired. */
public final class ArsenalStateS2CPacket {
    public static final int MAX_REMAINING = 5;

    private final boolean active;
    private final int remaining;

    public ArsenalStateS2CPacket(boolean active, int remaining) {
        if (remaining < 0 || remaining > MAX_REMAINING || (!active && remaining != 0)) {
            throw new IllegalArgumentException("Invalid Arsenal block count");
        }
        this.active = active;
        this.remaining = remaining;
    }

    public static ArsenalStateS2CPacket inactive() {
        return new ArsenalStateS2CPacket(false, 0);
    }

    public boolean isActive() {
        return active;
    }

    public int getRemaining() {
        return remaining;
    }

    public static void encode(ArsenalStateS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeBoolean(packet.active);
        buffer.writeVarInt(packet.remaining);
    }

    public static ArsenalStateS2CPacket decode(FriendlyByteBuf buffer) {
        return new ArsenalStateS2CPacket(buffer.readBoolean(), buffer.readVarInt());
    }

    public static void handle(ArsenalStateS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientArsenalState(packet);
    }
}
