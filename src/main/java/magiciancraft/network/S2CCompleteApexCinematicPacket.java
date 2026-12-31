package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Tells clients to restore their camera and input state after server completion. */
public final class S2CCompleteApexCinematicPacket {
    private final int playerId;

    public S2CCompleteApexCinematicPacket(int playerId) {
        if (playerId < 0) {
            throw new IllegalArgumentException("Invalid player entity id");
        }
        this.playerId = playerId;
    }

    public int getPlayerId() {
        return playerId;
    }

    public static void encode(S2CCompleteApexCinematicPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.playerId);
    }

    public static S2CCompleteApexCinematicPacket decode(FriendlyByteBuf buffer) {
        return new S2CCompleteApexCinematicPacket(buffer.readVarInt());
    }

    public static void handle(S2CCompleteApexCinematicPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientApexCinematicComplete(packet);
    }
}
