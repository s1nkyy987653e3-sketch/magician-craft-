package magiciancraft.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatXpPolicyTest {
    @Test
    void damageEventXpIsCapped() {
        assertEquals(20.0F, CombatXpPolicy.capXp(Float.MAX_VALUE, 20.0F));
        assertEquals(8.0F, CombatXpPolicy.capXp(100.0F, 8.0F));
        assertEquals(4.5F, CombatXpPolicy.capXp(4.5F, 20.0F));
        assertEquals(0.0F, CombatXpPolicy.capXp(-1.0F, 20.0F));
    }
}
