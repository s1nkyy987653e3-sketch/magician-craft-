package magiciancraft.skills;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillModifiersTest {
    @Test
    void movementPassiveRequiresManaModeEvenWhenUnlocked() {
        SkillDataImpl data = new SkillDataImpl();
        data.unlock("char_speed_1");
        assertFalse(SkillModifiers.areManaPassivesActive(data));

        data.setManaActive(true);
        assertTrue(SkillModifiers.areManaPassivesActive(data));

        data.setCurrentMana(0.0F);
        assertFalse(SkillModifiers.areManaPassivesActive(data));
    }
}
