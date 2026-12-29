package magiciancraft.characters;

import magiciancraft.skills.SkillDataImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CharacterAbilityManagerTest {
    @Test
    void flightDrainIncreasesWhileSprinting() {
        assertEquals(18.0F, CharacterAbilityManager.getFlightDrainPerSecond(false));
        assertEquals(32.0F, CharacterAbilityManager.getFlightDrainPerSecond(true));
    }

    @Test
    void doubleJumpTierTwoUsesRequestedImpulseRange() {
        SkillDataImpl data = new SkillDataImpl();
        assertEquals(CharacterAbilityManager.DOUBLE_JUMP_VELOCITY,
                CharacterAbilityManager.getDoubleJumpVelocity(data));
        data.unlock("char_double_jump_2");
        double velocity = CharacterAbilityManager.getDoubleJumpVelocity(data);
        assertEquals(CharacterAbilityManager.DOUBLE_JUMP_TIER_2_VELOCITY, velocity);
        assertTrue(velocity >= CharacterAbilityManager.DOUBLE_JUMP_VELOCITY * 1.5D);
        assertTrue(velocity <= CharacterAbilityManager.DOUBLE_JUMP_VELOCITY * 1.8D);
    }
}
