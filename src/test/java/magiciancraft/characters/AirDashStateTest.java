package magiciancraft.characters;

import magiciancraft.skills.SkillDataImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirDashStateTest {
    @Test
    void groundContactResetsTheSingleAirborneDash() {
        SkillDataImpl data = new SkillDataImpl();
        data.setHasAirDashed(true);

        CharacterAbilityManager.updateAirDashGroundState(data, false);
        assertTrue(data.hasAirDashed());
        CharacterAbilityManager.updateAirDashGroundState(data, true);
        assertFalse(data.hasAirDashed());
        assertEquals(0.15D, CharacterAbilityManager.AIR_DASH_VERTICAL_IMPULSE);
    }

    @Test
    void airborneStateIsStoredInCapabilityNbt() {
        SkillDataImpl original = new SkillDataImpl();
        original.setHasAirDashed(true);
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertTrue(loaded.hasAirDashed());

        loaded.setHasAirDashed(false);
        SkillDataImpl copied = new SkillDataImpl();
        copied.copyFrom(loaded);
        assertFalse(copied.hasAirDashed());
    }
}
