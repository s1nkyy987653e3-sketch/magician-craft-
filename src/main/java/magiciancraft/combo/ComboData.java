package magiciancraft.combo;

import net.minecraft.nbt.CompoundTag;

/** Persistent, server-authoritative combo charge and Apex attunement state. */
public interface ComboData {
    float getCharge();

    void setCharge(float charge);

    int getTicksSinceSpellDamage();

    void setTicksSinceSpellDamage(int ticks);

    ApexElement getUnlockedApexElement();

    /** Returns true only for the first non-NONE Apex unlock. */
    boolean unlockApexElement(ApexElement element);

    void copyFrom(ComboData other);

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag tag);
}
