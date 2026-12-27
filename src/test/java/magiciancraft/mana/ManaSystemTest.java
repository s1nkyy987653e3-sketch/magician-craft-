package magiciancraft.mana;

import magiciancraft.skills.SkillDataImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManaSystemTest {
    @Test
    void defaultsAndDepletionAreSafe() {
        SkillDataImpl data = new SkillDataImpl();
        assertEquals(50.0F, data.getCurrentMana());
        assertEquals(50.0F, data.getMaxMana());
        assertEquals(2.0F, data.getManaRegen());
        data.setManaActive(true);
        assertTrue(data.isManaActive());
        data.setCurrentMana(0.0F);
        assertFalse(data.isManaActive());
    }

    @Test
    void manaStateAndCritCycleSurviveNbt() {
        SkillDataImpl original = new SkillDataImpl();
        original.setMaxMana(1000.0F);
        original.setCurrentMana(450.5F);
        original.setManaRegen(17.0F);
        original.setManaActive(true);
        original.setCritCycle(2);

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(450.5F, loaded.getCurrentMana());
        assertEquals(1000.0F, loaded.getMaxMana());
        assertEquals(17.0F, loaded.getManaRegen());
        assertTrue(loaded.isManaActive());
        assertEquals(2, loaded.getCritCycle());
    }

    @Test
    void tierFiveReachesConfiguredManaAndRegen() {
        SkillDataImpl data = new SkillDataImpl();
        for (int tier = 1; tier <= 5; tier++) {
            data.unlock("mana_max_" + tier);
            data.unlock("mana_regen_" + tier);
        }
        ManaManager.recalculateStats(data);
        assertEquals(1000.0F, data.getMaxMana());
        assertEquals(17.0F, data.getManaRegen());
    }
}
