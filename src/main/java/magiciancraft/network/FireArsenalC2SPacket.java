package magiciancraft.network;

import magiciancraft.mining.MiningAbilityManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client empty-air attack intent; the server owns ability state and firing direction. */
public final class FireArsenalC2SPacket {
    public static void encode(FireArsenalC2SPacket packet, FriendlyByteBuf buffer) {
        // Intentionally empty: no client-provided target, velocity, or entity state.
    }

    public static FireArsenalC2SPacket decode(FriendlyByteBuf buffer) {
        return new FireArsenalC2SPacket();
    }

    public static void handle(FireArsenalC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            MiningAbilityManager.handleEmptyAirAttack(sender);
        }
    }
}
