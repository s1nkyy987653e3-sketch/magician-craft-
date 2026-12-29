package magiciancraft.client;

import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientSkillDataTest {
    @AfterEach
    void clearSnapshot() {
        ClientSkillData.clear();
    }

    @Test
    void legacySnapshotRetainsArsenalLevelAfterCanonicalization() {
        ClientSkillData.update(Set.of("mining_quarry", "mining_arsenal"), 0, Map.of(),
                0, MagicStance.MINING, 2,
                RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(), Map.of());

        assertEquals(2, ClientSkillData.getSkillLevel("mining_telekinesis"));
        assertTrue(ClientSkillData.isAbilityUnlocked(RadialAbility.TELEKINETIC_ARSENAL));
        assertFalse(ClientSkillData.getUnlockedSkills().contains("mining_arsenal"));
    }

    @Test
    void megalithSnapshotRetainsLegacyTierThree() {
        ClientSkillData.update(Set.of("mining_megalith", "mining_telekinesis"), 0, Map.of(),
                0, MagicStance.COMBAT, 0,
                RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(),
                Map.of("mining_telekinesis", 2));

        assertEquals(3, ClientSkillData.getTelekinesisTier());
        assertEquals(2, ClientSkillData.getSkillLevel("mining_telekinesis"));
    }

    @Test
    void fullSnapshotUsesPurchasedLevelsForBothAbilities() {
        ClientSkillData.update(Set.of("root", "mining_root", "mining_telekinesis"), 0,
                Map.of(), 0, MagicStance.COMBAT, 1,
                RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(),
                Map.of("mining_telekinesis", 1));

        assertEquals(1, ClientSkillData.getSkillLevel("mining_telekinesis"));
        assertTrue(ClientSkillData.isAbilityUnlocked(RadialAbility.TELEKINETIC_QUARRY));
        assertFalse(ClientSkillData.isAbilityUnlocked(RadialAbility.TELEKINETIC_ARSENAL));
    }
}
