package magiciancraft.skills;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Default capability implementation with defensive NBT loading. */
public final class SkillDataImpl implements SkillData {
    private static final String UNLOCKED_KEY = "UnlockedSkills";
    private static final String POINTS_KEY = "SkillPoints";
    private static final String EXPERIENCE_KEY = "CategoryExperience";
    private static final String CURRENT_MANA_KEY = "CurrentMana";
    private static final String MAX_MANA_KEY = "MaxMana";
    private static final String MANA_REGEN_KEY = "ManaRegen";
    private static final String MANA_ACTIVE_KEY = "ManaActive";
    private static final String MAGIC_STANCE_KEY = "MagicStance";
    private static final String CRIT_CYCLE_KEY = "CritCycle";
    private static final String MINING_ABILITY_SELECTION_KEY = "MiningAbilitySelection";

    private static final float DEFAULT_MANA = 50.0F;
    private static final float DEFAULT_MANA_REGEN = 2.0F;

    private final Set<String> unlockedSkills = new HashSet<>();
    private final EnumMap<ExperienceCategory, CategoryExperience> progress =
            new EnumMap<>(ExperienceCategory.class);
    private int skillPoints;
    private float currentMana = DEFAULT_MANA;
    private float maxMana = DEFAULT_MANA;
    private float manaRegen = DEFAULT_MANA_REGEN;
    private boolean manaActive;
    private MagicStance magicStance = MagicStance.MINING;
    private int critCycle;
    private int miningAbilitySelection;

    public SkillDataImpl() {
        unlockedSkills.add(SkillTree.ROOT_ID);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            progress.put(category, CategoryExperience.EMPTY);
        }
    }

    @Override
    public Set<String> getUnlockedSkills() {
        return Collections.unmodifiableSet(new HashSet<>(unlockedSkills));
    }

    @Override
    public int getSkillPoints() {
        return skillPoints;
    }

    @Override
    public boolean isUnlocked(String id) {
        String canonical = SkillNode.canonicalId(id);
        return SkillTree.ROOT_ID.equals(canonical) || (canonical != null && unlockedSkills.contains(canonical));
    }

    @Override
    public void unlock(String id) {
        SkillNode node = SkillNode.byId(id);
        if (node != null) {
            unlockedSkills.add(node.getId());
            unlockedSkills.add(SkillTree.ROOT_ID);
        }
    }

    @Override
    public void spendPoints(int amount) {
        if (amount < 0 || amount > skillPoints) {
            throw new IllegalArgumentException("Not enough skill points");
        }
        skillPoints -= amount;
    }

    @Override
    public void addPoints(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Points amount cannot be negative");
        }
        skillPoints = (int) Math.min(Integer.MAX_VALUE, (long) skillPoints + amount);
    }

    @Override
    public float getCurrentMana() {
        return currentMana;
    }

    @Override
    public void setCurrentMana(float currentMana) {
        if (!Float.isFinite(currentMana)) {
            currentMana = 0.0F;
        }
        this.currentMana = Math.max(0.0F, Math.min(maxMana, currentMana));
        if (this.currentMana <= 0.0F) {
            manaActive = false;
        }
    }

    @Override
    public float getMaxMana() {
        return maxMana;
    }

    @Override
    public void setMaxMana(float maxMana) {
        if (!Float.isFinite(maxMana)) {
            maxMana = DEFAULT_MANA;
        }
        this.maxMana = Math.max(DEFAULT_MANA, Math.min(1000.0F, maxMana));
        if (currentMana > this.maxMana) {
            currentMana = this.maxMana;
        }
        if (currentMana <= 0.0F) {
            manaActive = false;
        }
    }

    @Override
    public float getManaRegen() {
        return manaRegen;
    }

    @Override
    public void setManaRegen(float manaRegen) {
        if (!Float.isFinite(manaRegen)) {
            manaRegen = DEFAULT_MANA_REGEN;
        }
        this.manaRegen = Math.max(0.0F, Math.min(1000.0F, manaRegen));
    }

    @Override
    public boolean isManaActive() {
        return manaActive && currentMana > 0.0F;
    }

    @Override
    public void setManaActive(boolean manaActive) {
        this.manaActive = manaActive && currentMana > 0.0F;
    }

    @Override
    public MagicStance getMagicStance() {
        return magicStance;
    }

    @Override
    public void setMagicStance(MagicStance stance) {
        this.magicStance = stance == null ? MagicStance.MINING : stance;
    }

    @Override
    public int getCritCycle() {
        return critCycle;
    }

    @Override
    public void setCritCycle(int critCycle) {
        this.critCycle = Math.max(0, critCycle);
    }

    @Override
    public int getMiningAbilitySelection() {
        return miningAbilitySelection;
    }

    @Override
    public void setMiningAbilitySelection(int selection) {
        this.miningAbilitySelection = Math.max(0, Math.min(3, selection));
    }

    @Override
    public CategoryExperience getProgress(ExperienceCategory category) {
        return progress.getOrDefault(category, CategoryExperience.EMPTY);
    }

    @Override
    public void setProgress(ExperienceCategory category, CategoryExperience value) {
        if (category != null && value != null) {
            progress.put(category, value);
        }
    }

    @Override
    public Map<ExperienceCategory, CategoryExperience> getAllProgress() {
        return Collections.unmodifiableMap(new EnumMap<>(progress));
    }

    @Override
    public void copyFrom(SkillData other) {
        unlockedSkills.clear();
        for (String id : other.getUnlockedSkills()) {
            addMigratedWithParents(id);
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
        skillPoints = Math.max(0, other.getSkillPoints());
        for (ExperienceCategory category : ExperienceCategory.values()) {
            progress.put(category, other.getProgress(category));
        }
        setMaxMana(other.getMaxMana());
        setManaRegen(other.getManaRegen());
        setCurrentMana(other.getCurrentMana());
        setManaActive(other.isManaActive());
        setMagicStance(other.getMagicStance());
        setCritCycle(other.getCritCycle());
        setMiningAbilitySelection(other.getMiningAbilitySelection());
    }

    /** Canonicalizes a legacy id and restores any new parent links it needs. */
    private void addMigratedWithParents(String id) {
        String canonical = SkillNode.canonicalId(id);
        if (canonical == null) {
            return;
        }
        SkillNode node = SkillNode.byId(canonical);
        while (node != null) {
            unlockedSkills.add(node.getId());
            node = node.getParent();
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        ListTag unlocked = new ListTag();
        unlockedSkills.stream().sorted().forEach(id -> unlocked.add(StringTag.valueOf(id)));
        tag.put(UNLOCKED_KEY, unlocked);
        tag.putInt(POINTS_KEY, skillPoints);

        CompoundTag experienceTag = new CompoundTag();
        for (ExperienceCategory category : ExperienceCategory.values()) {
            CategoryExperience value = getProgress(category);
            CompoundTag categoryTag = new CompoundTag();
            categoryTag.putFloat("Xp", value.xp());
            categoryTag.putInt("Level", value.level());
            experienceTag.put(category.getId(), categoryTag);
        }
        tag.put(EXPERIENCE_KEY, experienceTag);
        tag.putFloat(CURRENT_MANA_KEY, currentMana);
        tag.putFloat(MAX_MANA_KEY, maxMana);
        tag.putFloat(MANA_REGEN_KEY, manaRegen);
        tag.putBoolean(MANA_ACTIVE_KEY, isManaActive());
        tag.putString(MAGIC_STANCE_KEY, magicStance.getId());
        tag.putInt(CRIT_CYCLE_KEY, critCycle);
        tag.putInt(MINING_ABILITY_SELECTION_KEY, miningAbilitySelection);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        unlockedSkills.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        ListTag unlocked = tag.getList(UNLOCKED_KEY, Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            addMigratedWithParents(unlocked.getString(i));
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
        skillPoints = Math.max(0, tag.getInt(POINTS_KEY));

        progress.clear();
        CompoundTag experienceTag = tag.getCompound(EXPERIENCE_KEY);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            CompoundTag categoryTag = experienceTag.getCompound(category.getId());
            progress.put(category, new CategoryExperience(
                    categoryTag.getFloat("Xp"), categoryTag.getInt("Level")));
        }

        // Older saves do not contain mana keys; retain the original 50-point state.
        setMaxMana(tag.contains(MAX_MANA_KEY) ? tag.getFloat(MAX_MANA_KEY) : DEFAULT_MANA);
        setManaRegen(tag.contains(MANA_REGEN_KEY) ? tag.getFloat(MANA_REGEN_KEY) : DEFAULT_MANA_REGEN);
        setCurrentMana(tag.contains(CURRENT_MANA_KEY) ? tag.getFloat(CURRENT_MANA_KEY) : DEFAULT_MANA);
        setManaActive(tag.contains(MANA_ACTIVE_KEY) && tag.getBoolean(MANA_ACTIVE_KEY));
        setMagicStance(tag.contains(MAGIC_STANCE_KEY)
                ? MagicStance.fromId(tag.getString(MAGIC_STANCE_KEY)) : MagicStance.MINING);
        setCritCycle(tag.getInt(CRIT_CYCLE_KEY));
        setMiningAbilitySelection(tag.getInt(MINING_ABILITY_SELECTION_KEY));
    }
}
