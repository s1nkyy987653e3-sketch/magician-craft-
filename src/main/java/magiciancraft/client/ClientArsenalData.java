package magiciancraft.client;

import magiciancraft.network.ArsenalStateS2CPacket;

/** Client-only mirror of the server-owned Arsenal HUD state. */
public final class ClientArsenalData {
    private static boolean active;
    private static int remaining;

    private ClientArsenalData() {
    }

    public static synchronized void update(ArsenalStateS2CPacket packet) {
        if (packet == null || !packet.isActive()) {
            clear();
            return;
        }
        active = true;
        remaining = packet.getRemaining();
    }

    public static synchronized boolean isActive() {
        return active;
    }

    public static synchronized int getRemaining() {
        return active ? remaining : 0;
    }

    public static synchronized void clear() {
        active = false;
        remaining = 0;
    }
}
