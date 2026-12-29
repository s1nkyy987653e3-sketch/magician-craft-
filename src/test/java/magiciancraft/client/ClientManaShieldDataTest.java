package magiciancraft.client;

import magiciancraft.network.SyncManaShieldS2CPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientManaShieldDataTest {
    @Test
    void shieldSnapshotDrivesHudAndClearsCleanly() {
        ClientManaShieldData.update(new SyncManaShieldS2CPacket(true, 7, 10));
        assertTrue(ClientManaShieldData.isActive());
        assertEquals(7, ClientManaShieldData.getCharges());
        assertEquals(10, ClientManaShieldData.getMaxCharges());
        ClientManaShieldData.update(SyncManaShieldS2CPacket.inactive());
        assertFalse(ClientManaShieldData.isActive());
        assertEquals(0, ClientManaShieldData.getCharges());
    }
}
