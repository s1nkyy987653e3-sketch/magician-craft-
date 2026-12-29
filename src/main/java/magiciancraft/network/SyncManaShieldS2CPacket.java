package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Authoritative Mana Shield visibility and remaining hit charges. */
public final class SyncManaShieldS2CPacket {
    public static final int MAX_CHARGES = 15;

    private final boolean active;
    private final int charges;
    private final int maxCharges;

    public SyncManaShieldS2CPacket(boolean active, int charges, int maxCharges) {
        if (charges < 0 || charges > MAX_CHARGES || maxCharges < 0 || maxCharges > MAX_CHARGES
                || (active && (charges <= 0 || maxCharges <= 0 || charges > maxCharges))
                || (!active && (charges != 0 || maxCharges != 0))) {
            throw new IllegalArgumentException("Invalid Mana Shield charge state");
        }
        this.active = active;
        this.charges = charges;
        this.maxCharges = maxCharges;
    }

    public static SyncManaShieldS2CPacket inactive() {
        return new SyncManaShieldS2CPacket(false, 0, 0);
    }

    public boolean isActive() {
        return active;
    }

    public int getCharges() {
        return charges;
    }

    public int getMaxCharges() {
        return maxCharges;
    }

    public static void encode(SyncManaShieldS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeBoolean(packet.active);
        buffer.writeVarInt(packet.charges);
        buffer.writeVarInt(packet.maxCharges);
    }

    public static SyncManaShieldS2CPacket decode(FriendlyByteBuf buffer) {
        return new SyncManaShieldS2CPacket(buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt());
    }

    public static void handle(SyncManaShieldS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientManaShield(packet);
    }
}
