package magiciancraft.combo;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComboRulesTest {
    @Test
    void chargeStartsAtZeroAndClampsToOneHundred() {
        ComboDataImpl data = new ComboDataImpl();
        assertEquals(0.0F, data.getCharge());
        data.setCharge(250.0F);
        assertEquals(100.0F, data.getCharge());
        data.setCharge(-10.0F);
        assertEquals(0.0F, data.getCharge());
        data.setCharge(Float.NaN);
        assertEquals(0.0F, data.getCharge());
    }

    @Test
    void spellDamageAwardsOnePercentPerTwoPointFiveDamage() {
        assertEquals(1.0F, ComboRules.spellDamageCharge(2.5F));
        assertEquals(2.0F, ComboRules.spellDamageCharge(5.0F));
        assertEquals(1.6F, ComboRules.spellDamageCharge(4.0F), 0.0001F);
        assertEquals(0.0F, ComboRules.spellDamageCharge(0.0F));
        assertEquals(0.0F, ComboRules.spellDamageCharge(Float.NaN));

        ComboDataImpl data = new ComboDataImpl();
        ComboRules.noteSpellDamageDealt(data, 5.0F);
        assertEquals(2.0F, data.getCharge(), 0.0001F);
        assertEquals(0, data.getTicksSinceSpellDamage());
    }

    @Test
    void decayStartsOnTheThreeHundredthIdleTick() {
        ComboDataImpl data = new ComboDataImpl();
        data.setCharge(50.0F);
        for (int i = 0; i < 299; i++) {
            ComboRules.tick(data);
        }
        assertEquals(50.0F, data.getCharge(), 0.0001F);
        ComboRules.tick(data);
        assertEquals(49.9F, data.getCharge(), 0.0001F);
        ComboRules.noteSpellDamageTaken(data);
        assertEquals(0, data.getTicksSinceSpellDamage());
        for (int i = 0; i < 299; i++) {
            ComboRules.tick(data);
        }
        assertEquals(49.9F, data.getCharge(), 0.0001F);
    }

    @Test
    void specialAwardsAreCappedAndTakingDamageDoesNotCharge() {
        ComboDataImpl data = new ComboDataImpl();
        ComboRules.noteNightInvasionKill(data);
        ComboRules.notePerfectParry(data);
        ComboRules.noteBossHit(data);
        assertEquals(21.0F, data.getCharge(), 0.0001F);
        ComboRules.noteSpellDamageTaken(data);
        assertEquals(21.0F, data.getCharge(), 0.0001F);
        data.setCharge(99.0F);
        ComboRules.notePerfectParry(data);
        assertEquals(100.0F, data.getCharge());
    }

    @Test
    void onlyOneApexElementCanEverBeUnlocked() {
        ComboDataImpl data = new ComboDataImpl();
        assertTrue(data.unlockApexElement(ApexElement.WIND));
        assertFalse(data.unlockApexElement(ApexElement.WATER));
        assertFalse(data.unlockApexElement(ApexElement.VOID));
        assertFalse(data.unlockApexElement(ApexElement.WIND));
        assertFalse(data.unlockApexElement(ApexElement.NONE));
        assertEquals(ApexElement.WIND, data.getUnlockedApexElement());
        data.clearApexElement();
        assertEquals(ApexElement.NONE, data.getUnlockedApexElement());
        assertTrue(data.unlockApexElement(ApexElement.VOID));
    }

    @Test
    void comboStateRoundTripsThroughNbt() {
        ComboDataImpl original = new ComboDataImpl();
        original.setCharge(42.5F);
        original.setTicksSinceSpellDamage(17);
        original.unlockApexElement(ApexElement.VOID);
        ComboDataImpl loaded = new ComboDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        assertEquals(42.5F, loaded.getCharge());
        assertEquals(17, loaded.getTicksSinceSpellDamage());
        assertEquals(ApexElement.VOID, loaded.getUnlockedApexElement());

        loaded.deserializeNBT(new CompoundTag());
        assertEquals(0.0F, loaded.getCharge());
        assertEquals(ApexElement.NONE, loaded.getUnlockedApexElement());
    }
}
