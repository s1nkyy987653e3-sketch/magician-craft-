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

    /** Current purchased level of a node; zero means locked. */
    default int getSkillLevel(String id) {
        return isUnlocked(id) ? 1 : 0;
    }

    /** Sets a node level; legacy implementations only support unlocking. */
    default void setSkillLevel(String id, int level) {
        if (level > 0) {
            unlock(id);
        }
    }

    /** Levels for consolidated nodes, used by client snapshots and save data. */
    default Map<String, Integer> getSkillLevels() {
        Map<String, Integer> levels = new java.util.HashMap<>();
        for (SkillNode node : SkillNode.all()) {
            if (node.isMultiLevel()) {
                int level = getSkillLevel(node.getId());
                if (level > 0) {
                    levels.put(node.getId(), level);
                }
            }
        }
        return java.util.Collections.unmodifiableMap(levels);
    }

    /** Grants every canonical node for OP/creative QA without spending points. */
    void unlockAll();

    /**
     * Clears non-root unlocks and refunds the costs of unlocked non-root nodes.
     * Returns the actual balance increase; the balance is capped at Integer.MAX_VALUE.
     */
    int resetSkills();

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

    /** Whether this airborne period has already used its single Air Dash. */
    boolean hasAirDashed();

    void setHasAirDashed(boolean hasAirDashed);

    int getCritCycle();

    void setCritCycle(int critCycle);

    /** Zero-based selected mining ability; the server validates it before use. */
    int getMiningAbilitySelection();

    void setMiningAbilitySelection(int selection);

    /** Zero locked, one Quarry, two Arsenal, three Megalith. */
    int getTelekinesisTier();

    void setTelekinesisTier(int tier);

    /** Eight stable ability ids per stance; an empty string clears a slot. */
    List<String> getRadialWheel(MagicStance stance);

    void setRadialWheel(MagicStance stance, List<String> wheel);

    /** Server-owned keyboard assignments, keyed by stable radial ability id. */
    Map<String, Integer> getAbilityKeybinds();

    void setAbilityKeybind(String abilityId, int keyCode);

    void setAbilityKeybinds(Map<String, Integer> keybinds);

    CategoryExperience getProgress(ExperienceCategory category);

    void setProgress(ExperienceCategory category, CategoryExperience progress);

    Map<ExperienceCategory, CategoryExperience> getAllProgress();

    void copyFrom(SkillData other);

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag tag);
}
