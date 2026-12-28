package magiciancraft.skills;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Persistent player skill state. The server capability is the source of truth. */
public interface SkillData {
    Set<String> getUnlockedSkills();

    int getSkillPoints();

    boolean isUnlocked(String id);

    void unlock(String id);

    void spendPoints(int amount);

    void addPoints(int amount);

    float getCurrentMana();

    void setCurrentMana(float currentMana);

    float getMaxMana();

    void setMaxMana(float maxMana);

    float getManaRegen();

    void setManaRegen(float manaRegen);

    boolean isManaActive();

    void setManaActive(boolean manaActive);

    MagicStance getMagicStance();

    void setMagicStance(MagicStance stance);

    int getCritCycle();

    void setCritCycle(int critCycle);

    /** Zero-based selected mining ability; the server validates it before use. */
    int getMiningAbilitySelection();

    void setMiningAbilitySelection(int selection);

    /** Zero means locked, one unlocks Quarry, and two unlocks Arsenal. */
    int getTelekinesisTier();

    void setTelekinesisTier(int tier);

    /** Eight stable ability ids per stance; an empty string clears a slot. */
    List<String> getRadialWheel(MagicStance stance);

    void setRadialWheel(MagicStance stance, List<String> wheel);

    CategoryExperience getProgress(ExperienceCategory category);

    void setProgress(ExperienceCategory category, CategoryExperience progress);

    Map<ExperienceCategory, CategoryExperience> getAllProgress();

    void copyFrom(SkillData other);

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag tag);
}
