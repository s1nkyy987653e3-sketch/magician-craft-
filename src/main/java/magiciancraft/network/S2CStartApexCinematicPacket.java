package magiciancraft.network;

import magiciancraft.combo.ApexElement;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server-selected caster, element and target entity ids for the cinematic. */
public final class S2CStartApexCinematicPacket {
    private static final int MAX_TARGETS = 64;

    private final int playerId;
    private final ApexElement apexType;
    private final int[] targetIds;

    public S2CStartApexCinematicPacket(int playerId, ApexElement apexType, int[] targetIds) {
        if (playerId < 0 || apexType == null || apexType == ApexElement.NONE
                || targetIds == null || targetIds.length > MAX_TARGETS) {
            throw new IllegalArgumentException("Invalid Apex cinematic");
        }
        this.playerId = playerId;
        this.apexType = apexType;
        this.targetIds = targetIds.clone();
        for (int id : this.targetIds) {
            if (id < 0) {
                throw new IllegalArgumentException("Invalid target entity id");
            }
        }
    }

    public int getPlayerId() {
        return playerId;
    }

    public ApexElement getApexType() {
        return apexType;
    }

    public ApexElement getApexElement() {
        return apexType;
    }

    public int[] getTargetIds() {
        return targetIds.clone();
    }

    public static void encode(S2CStartApexCinematicPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.playerId);
        buffer.writeVarInt(packet.apexType.ordinal());
        buffer.writeVarInt(packet.targetIds.length);
        for (int id : packet.targetIds) {
            buffer.writeVarInt(id);
        }
    }

    public static S2CStartApexCinematicPacket decode(FriendlyByteBuf buffer) {
        int playerId = buffer.readVarInt();
        int ordinal = buffer.readVarInt();
        if (ordinal <= 0 || ordinal >= ApexElement.values().length) {
            throw new IllegalArgumentException("Invalid Apex cinematic element");
        }
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_TARGETS) {
            throw new IllegalArgumentException("Invalid Apex target count");
        }
        int[] targets = new int[count];
        for (int i = 0; i < count; i++) {
            targets[i] = buffer.readVarInt();
        }
        return new S2CStartApexCinematicPacket(playerId, ApexElement.values()[ordinal], targets);
    }

    public static void handle(S2CStartApexCinematicPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientApexCinematicStart(packet);
    }
}
