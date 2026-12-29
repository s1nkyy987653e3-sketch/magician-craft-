package magiciancraft.client;

import magiciancraft.network.ArsenalStateS2CPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientArsenalDataTest {
    @Test
    void hudStateFollowsAuthoritativeCountAndClears() {
        ClientArsenalData.clear();
        assertFalse(ClientArsenalData.isActive());
        ClientArsenalData.update(new ArsenalStateS2CPacket(true, 5));
        assertTrue(ClientArsenalData.isActive());
        assertEquals(5, ClientArsenalData.getRemaining());
        ClientArsenalData.update(new ArsenalStateS2CPacket(true, 0));
        assertTrue(ClientArsenalData.isActive());
        assertEquals(0, ClientArsenalData.getRemaining());
        ClientArsenalData.update(ArsenalStateS2CPacket.inactive());
        assertFalse(ClientArsenalData.isActive());
        assertEquals(0, ClientArsenalData.getRemaining());
    }
}
