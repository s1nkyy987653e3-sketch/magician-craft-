package magiciancraft.client;

import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.combo.ApexElement;
import magiciancraft.network.S2CSyncComboPacket;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientComboDataTest {
    @AfterEach
    void clearSnapshots() {
        ClientComboData.clear();
        ClientSkillData.clear();
    }

    @Test
    void readyRequiresOneMatchingAttunementAndFullCharge() {
        skills("root", "apex_wind_squall");
        ClientComboData.update(new S2CSyncComboPacket(100.0F, ApexElement.WIND));
        assertTrue(ClientComboData.hasValidAttunement());
        assertTrue(ClientComboData.isReady());

        ClientComboData.update(new S2CSyncComboPacket(99.0F, ApexElement.WIND));
        assertFalse(ClientComboData.isReady());
        ClientComboData.update(new S2CSyncComboPacket(100.0F, ApexElement.WATER));
        assertFalse(ClientComboData.hasValidAttunement());
        assertFalse(ClientComboData.isReady());
    }

    @Test
    void ambiguousSkillSnapshotIsNotReady() {
        skills("root", "apex_wind_squall", "apex_void_collapse");
        ClientComboData.update(new S2CSyncComboPacket(100.0F, ApexElement.WIND));
        assertFalse(ClientComboData.hasValidAttunement());
        assertFalse(ClientComboData.isReady());
    }

    @Test
    void unbindClearsOptimisticAndAuthoritativeSnapshots() {
        skills("root", "apex_wind_squall");
        ClientSkillData.updateAbilityKeybind(ApexComboKeybinds.ID, 90);
        assertEquals(90, ClientSkillData.getAbilityKeybind(ApexComboKeybinds.ID));

        ClientSkillData.updateAbilityKeybind(ApexComboKeybinds.ID, 0);
        assertEquals(0, ClientSkillData.getAbilityKeybind(ApexComboKeybinds.ID));

        ClientSkillData.updateAbilityKeybind(ApexComboKeybinds.ID, 90);
        skills("root", "apex_wind_squall");
        assertEquals(0, ClientSkillData.getAbilityKeybind(ApexComboKeybinds.ID));
    }

    private static void skills(String... ids) {
        ClientSkillData.update(Set.of(ids), 0, Map.of(), 0, MagicStance.MINING, 0,
                RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(), Map.of());
    }
}
