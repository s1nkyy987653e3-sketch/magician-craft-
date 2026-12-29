package magiciancraft.client;

import magiciancraft.network.MegalithTargetS2CPacket;
import net.minecraft.core.BlockPos;

/** Client-only mirror of the server-owned Megalith marker and phase. */
public final class ClientMegalithData {
    private static boolean active;
    private static BlockPos landingPos;
    private static MegalithTargetS2CPacket.Phase phase = MegalithTargetS2CPacket.Phase.HOLDING;
    private static int tier = 1;

    private ClientMegalithData() {
    }

    public static synchronized void update(MegalithTargetS2CPacket packet) {
        if (packet == null || !packet.isActive()) {
            clear();
            return;
        }
        active = true;
        landingPos = packet.getLandingPos();
        phase = packet.getPhase();
        tier = packet.getTier();
    }

    public static synchronized boolean isActive() {
        return active;
    }

    public static synchronized BlockPos getLandingPos() {
        return landingPos;
    }

    public static synchronized MegalithTargetS2CPacket.Phase getPhase() {
        return phase;
    }

    public static synchronized int getTier() {
        return tier;
    }

    public static synchronized void clear() {
        active = false;
        landingPos = null;
        phase = MegalithTargetS2CPacket.Phase.HOLDING;
        tier = 1;
    }
}
