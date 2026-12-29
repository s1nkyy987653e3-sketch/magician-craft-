package magiciancraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server-owned Megalith phase, tier, and landing marker for the client. */
public final class MegalithTargetS2CPacket {
    public enum Phase {
        LIFTING,
        HOLDING,
        GLIDING,
        PAUSING,
        FALLING,
        /** Stationary normal-to-colossal growth; appended to preserve old ordinals. */
        SCALING
    }

    private final boolean active;
    private final BlockPos landingPos;
    private final Phase phase;
    private final int tier;

    public MegalithTargetS2CPacket(boolean active, BlockPos landingPos, Phase phase) {
        this(active, landingPos, phase, 1);
    }

    public MegalithTargetS2CPacket(boolean active, BlockPos landingPos, Phase phase, int tier) {
        this.active = active;
        this.landingPos = active && landingPos != null ? landingPos.immutable() : null;
        this.phase = phase == null ? Phase.HOLDING : phase;
        this.tier = Math.max(1, Math.min(2, tier));
        if (!active && this.landingPos != null) {
            throw new IllegalArgumentException("Inactive Megalith packet contains a target");
        }
    }

    public static MegalithTargetS2CPacket inactive() {
        return new MegalithTargetS2CPacket(false, null, Phase.HOLDING);
    }

    public boolean isActive() {
        return active;
    }

    public BlockPos getLandingPos() {
        return landingPos;
    }

    public Phase getPhase() {
        return phase;
    }

    public int getTier() {
        return tier;
    }

    public static void encode(MegalithTargetS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeBoolean(packet.active);
        buffer.writeVarInt(packet.phase.ordinal());
        buffer.writeVarInt(packet.tier);
        boolean hasLandingPos = packet.active && packet.landingPos != null;
        buffer.writeBoolean(hasLandingPos);
        if (hasLandingPos) {
            buffer.writeBlockPos(packet.landingPos);
        }
    }

    public static MegalithTargetS2CPacket decode(FriendlyByteBuf buffer) {
        boolean active = buffer.readBoolean();
        int ordinal = buffer.readVarInt();
        Phase[] phases = Phase.values();
        if (ordinal < 0 || ordinal >= phases.length) {
            throw new IllegalArgumentException("Invalid Megalith phase: " + ordinal);
        }
        int tier = buffer.readVarInt();
        if (tier < 1 || tier > 2) {
            throw new IllegalArgumentException("Invalid Megalith tier: " + tier);
        }
        boolean hasLandingPos = buffer.readBoolean();
        BlockPos pos = hasLandingPos ? buffer.readBlockPos() : null;
        if (!active) {
            if (pos != null) {
                throw new IllegalArgumentException("Inactive Megalith packet contains a target");
            }
            return inactive();
        }
        return new MegalithTargetS2CPacket(true, pos, phases[ordinal], tier);
    }

    public static void handle(MegalithTargetS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientMegalithTarget(packet);
    }
}
