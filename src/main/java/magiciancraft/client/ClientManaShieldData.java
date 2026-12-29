package magiciancraft.client;

import magiciancraft.network.SyncManaShieldS2CPacket;

/** Client-only mirror of the server-owned Mana Shield HUD state. */
public final class ClientManaShieldData {
    private static boolean active;
    private static int charges;
    private static int maxCharges;

    private ClientManaShieldData() {
    }

    public static synchronized void update(SyncManaShieldS2CPacket packet) {
        if (packet == null || !packet.isActive()) {
            clear();
            return;
        }
        active = true;
        charges = packet.getCharges();
        maxCharges = packet.getMaxCharges();
    }

    public static synchronized boolean isActive() {
        return active && charges > 0 && maxCharges > 0;
    }

    public static synchronized int getCharges() {
        return isActive() ? charges : 0;
    }

    public static synchronized int getMaxCharges() {
        return isActive() ? maxCharges : 0;
    }

    public static synchronized void clear() {
        active = false;
        charges = 0;
        maxCharges = 0;
    }
}
