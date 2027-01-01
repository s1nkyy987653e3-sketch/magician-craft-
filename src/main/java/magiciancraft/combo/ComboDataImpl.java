package magiciancraft.combo;

import net.minecraft.nbt.CompoundTag;

/** Defensive NBT-backed combo state. Invalid saved values fail closed. */
public final class ComboDataImpl implements ComboData {
    private static final String CHARGE_KEY = "ComboCharge";
    private static final String IDLE_TICKS_KEY = "ComboTicksSinceSpellDamage";
    private static final String APEX_ELEMENT_KEY = "UnlockedApexElement";

    private float charge;
    private int ticksSinceSpellDamage;
    private ApexElement unlockedApexElement = ApexElement.NONE;

    @Override
    public float getCharge() {
        return charge;
    }

    @Override
    public void setCharge(float charge) {
        this.charge = ComboRules.clampCharge(charge);
    }

    @Override
    public int getTicksSinceSpellDamage() {
        return ticksSinceSpellDamage;
    }

    @Override
    public void setTicksSinceSpellDamage(int ticks) {
        this.ticksSinceSpellDamage = Math.max(0, ticks);
    }

    @Override
    public ApexElement getUnlockedApexElement() {
        return unlockedApexElement;
    }

    @Override
    public boolean unlockApexElement(ApexElement element) {
        if (element == null || element == ApexElement.NONE
                || unlockedApexElement != ApexElement.NONE) {
            return false;
        }
        unlockedApexElement = element;
        return true;
    }

    @Override
    public void clearApexElement() {
        unlockedApexElement = ApexElement.NONE;
    }

    @Override
    public void copyFrom(ComboData other) {
        if (other == null) {
            return;
        }
        charge = ComboRules.clampCharge(other.getCharge());
        ticksSinceSpellDamage = Math.max(0, other.getTicksSinceSpellDamage());
        unlockedApexElement = other.getUnlockedApexElement() == null
                ? ApexElement.NONE : other.getUnlockedApexElement();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat(CHARGE_KEY, charge);
        tag.putInt(IDLE_TICKS_KEY, ticksSinceSpellDamage);
        tag.putString(APEX_ELEMENT_KEY, unlockedApexElement.name());
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) {
            tag = new CompoundTag();
        }
        charge = ComboRules.clampCharge(tag.getFloat(CHARGE_KEY));
        ticksSinceSpellDamage = Math.max(0, tag.getInt(IDLE_TICKS_KEY));
        unlockedApexElement = ApexElement.fromId(tag.getString(APEX_ELEMENT_KEY));
    }
}
