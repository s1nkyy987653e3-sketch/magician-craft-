package magiciancraft.network;

import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.RadialWheelManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client quick-cast intent containing only a wheel slot. */
public final class CastRadialAbilityC2SPacket {
    private final int slot;

    public CastRadialAbilityC2SPacket(int slot) {
        if (slot < 0 || slot >= RadialAbility.WHEEL_SLOTS) {
            throw new IllegalArgumentException("Invalid radial slot: " + slot);
        }
        this.slot = slot;
    }

    public int getSlot() {
        return slot;
    }

    public static void encode(CastRadialAbilityC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.slot);
    }

    public static CastRadialAbilityC2SPacket decode(FriendlyByteBuf buffer) {
        return new CastRadialAbilityC2SPacket(buffer.readVarInt());
    }

    /** Called on the server main thread; assignment and unlocks are rechecked. */
    public static void handle(CastRadialAbilityC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            RadialWheelManager.cast(sender, data, packet.slot);
        }
    }
}
