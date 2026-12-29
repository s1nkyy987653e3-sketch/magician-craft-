package magiciancraft.skills;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
    private static final String TELEKINESIS_TIER_KEY = "TelekinesisTier";
    private static final String ABILITY_KEYBINDS_KEY = "AbilityKeybinds";
    private static final String LEGACY_QUARRY_NODE = "mining_abilities_2";
    private static final String LEGACY_ARSENAL_NODE = "mining_abilities_4";

    private static final float DEFAULT_MANA = 50.0F;
    private static final float DEFAULT_MANA_REGEN = 2.0F;
    private static final int MAX_MINING_SELECTION = 4;

    private final Set<String> unlockedSkills = new HashSet<>();
    private final EnumMap<ExperienceCategory, CategoryExperience> progress =
            new EnumMap<>(ExperienceCategory.class);
    private final EnumMap<MagicStance, List<String>> radialWheels =
            new EnumMap<>(MagicStance.class);
    private final Map<String, Integer> abilityKeybinds = new HashMap<>();
    private int skillPoints;
    private float currentMana = DEFAULT_MANA;
    private float maxMana = DEFAULT_MANA;
    private float manaRegen = DEFAULT_MANA_REGEN;
    private boolean manaActive;
    private MagicStance magicStance = MagicStance.MINING;
    private int critCycle;
    private int miningAbilitySelection;
    private int telekinesisTier;

    public SkillDataImpl() {
        unlockedSkills.add(SkillTree.ROOT_ID);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            progress.put(category, CategoryExperience.EMPTY);
        }
        for (MagicStance stance : MagicStance.values()) {
            radialWheels.put(stance, RadialAbility.defaultWheel(stance));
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
        if (node == null) {
            return;
        }
        addMigratedWithParents(node.getId());
        recomputeTelekinesisTier();
    }

    @Override
    public void unlockAll() {
        for (SkillNode node : SkillNode.all()) {
            unlockedSkills.add(node.getId());
        }
        recomputeTelekinesisTier();
    }

    @Override
    public int resetSkills() {
        long refund = 0;
        for (SkillNode node : SkillNode.all()) {
            if (node != SkillNode.ROOT && SkillTree.isUnlocked(node, unlockedSkills)) {
                refund += node.getCost();
            }
        }

        unlockedSkills.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        int before = skillPoints;
        skillPoints = (int) Math.min(Integer.MAX_VALUE, (long) skillPoints + refund);
        recomputeTelekinesisTier();
        return (int) (skillPoints - before);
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
        this.miningAbilitySelection = Math.max(0, Math.min(MAX_MINING_SELECTION, selection));
    }

    @Override
    public int getTelekinesisTier() {
        return telekinesisTier;
    }

    /**
     * Legacy migration entry point. New unlocks use {@link #unlock(String)}
     * and never call this method: explicit nodes are the source of truth.
     * Unlocked nodes are not revoked when an older caller supplies a lower tier.
     */
    @Override
    public void setTelekinesisTier(int tier) {
        int requested = Math.max(0, Math.min(3, tier));
        if (requested >= 1) {
            addMigratedWithParents(SkillNode.MINING_QUARRY.getId());
        }
        if (requested >= 2) {
            addMigratedWithParents(SkillNode.MINING_ARSENAL.getId());
        }
        if (requested >= 3) {
            addMigratedWithParents(SkillNode.MINING_MEGALITH.getId());
        }
        recomputeTelekinesisTier();
    }

    @Override
    public List<String> getRadialWheel(MagicStance stance) {
        MagicStance safeStance = stance == null ? MagicStance.MINING : stance;
        return List.copyOf(radialWheels.getOrDefault(safeStance,
                RadialAbility.defaultWheel(safeStance)));
    }

    @Override
    public void setRadialWheel(MagicStance stance, List<String> wheel) {
        MagicStance safeStance = stance == null ? MagicStance.MINING : stance;
        if (wheel == null || wheel.size() != RadialAbility.WHEEL_SLOTS) {
            throw new IllegalArgumentException("A radial wheel must contain exactly eight slots");
        }
        List<String> copy = new ArrayList<>(RadialAbility.WHEEL_SLOTS);
        for (String id : wheel) {
            copy.add(id == null ? "" : id);
        }
        radialWheels.put(safeStance, Collections.unmodifiableList(copy));
    }

    @Override
    public Map<String, Integer> getAbilityKeybinds() {
        return Collections.unmodifiableMap(new HashMap<>(abilityKeybinds));
    }

    @Override
    public void setAbilityKeybind(String abilityId, int keyCode) {
        RadialAbility ability = RadialAbility.byId(abilityId);
        if (ability == null || keyCode < 0 || keyCode > 65535) {
            return;
        }
        if (keyCode == 0) {
            abilityKeybinds.remove(ability.getId());
            return;
        }
        // A physical key has one unambiguous owner.
        abilityKeybinds.entrySet().removeIf(entry -> entry.getValue() == keyCode);
        abilityKeybinds.put(ability.getId(), keyCode);
    }

    @Override
    public void setAbilityKeybinds(Map<String, Integer> keybinds) {
        abilityKeybinds.clear();
        if (keybinds == null) {
            return;
        }
        for (Map.Entry<String, Integer> entry : keybinds.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                setAbilityKeybind(entry.getKey(), entry.getValue());
            }
        }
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
        recomputeTelekinesisTier();
        for (MagicStance stance : MagicStance.values()) {
            setRadialWheel(stance, other.getRadialWheel(stance));
        }
        setAbilityKeybinds(other.getAbilityKeybinds());
    }

    private int deriveTelekinesisTier() {
        if (!unlockedSkills.contains(SkillNode.MINING_QUARRY.getId())) {
            return 0;
        }
        if (!unlockedSkills.contains(SkillNode.MINING_ARSENAL.getId())) {
            return 1;
        }
        return unlockedSkills.contains(SkillNode.MINING_MEGALITH.getId()) ? 3 : 2;
    }

    private void recomputeTelekinesisTier() {
        telekinesisTier = deriveTelekinesisTier();
    }

    private void addMigratedWithParents(String id) {
        String canonical = SkillNode.canonicalId(id);
        if (canonical == null) {
            return;
        }
        SkillNode node = SkillNode.byId(canonical);
        // Flight existed before Double Jump II. Keep old saves' flight unlock
        // without silently granting and refunding the newly inserted node.
        boolean legacyFlight = SkillNode.CHAR_FLIGHT.getId().equals(canonical)
                && !unlockedSkills.contains(SkillNode.CHAR_DOUBLE_JUMP_2.getId());
        while (node != null) {
            if (legacyFlight && node == SkillNode.CHAR_DOUBLE_JUMP_2) {
                node = node.getParent();
                continue;
            }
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
        recomputeTelekinesisTier();
        tag.putInt(TELEKINESIS_TIER_KEY, telekinesisTier);
        for (MagicStance stance : MagicStance.values()) {
            ListTag wheel = new ListTag();
            for (String id : getRadialWheel(stance)) {
                wheel.add(StringTag.valueOf(id));
            }
            tag.put(wheelKey(stance), wheel);
        }
        CompoundTag keybinds = new CompoundTag();
        abilityKeybinds.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> keybinds.putInt(entry.getKey(), entry.getValue()));
        tag.put(ABILITY_KEYBINDS_KEY, keybinds);
        return tag;
    }

    private static String wheelKey(MagicStance stance) {
        return switch (stance) {
            case MINING -> "MiningRadialWheel";
            case COMBAT -> "CombatRadialWheel";
        };
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        unlockedSkills.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        boolean legacyTelekinesis = false;
        ListTag unlocked = tag.getList(UNLOCKED_KEY, Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            String id = unlocked.getString(i);
            legacyTelekinesis |= LEGACY_QUARRY_NODE.equals(id) || LEGACY_ARSENAL_NODE.equals(id);
            addMigratedWithParents(id);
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

        setMaxMana(tag.contains(MAX_MANA_KEY) ? tag.getFloat(MAX_MANA_KEY) : DEFAULT_MANA);
        setManaRegen(tag.contains(MANA_REGEN_KEY) ? tag.getFloat(MANA_REGEN_KEY) : DEFAULT_MANA_REGEN);
        setCurrentMana(tag.contains(CURRENT_MANA_KEY) ? tag.getFloat(CURRENT_MANA_KEY) : DEFAULT_MANA);
        setManaActive(tag.contains(MANA_ACTIVE_KEY) && tag.getBoolean(MANA_ACTIVE_KEY));
        setMagicStance(tag.contains(MAGIC_STANCE_KEY)
                ? MagicStance.fromId(tag.getString(MAGIC_STANCE_KEY)) : MagicStance.MINING);
        setCritCycle(tag.getInt(CRIT_CYCLE_KEY));
        setMiningAbilitySelection(tag.getInt(MINING_ABILITY_SELECTION_KEY));

        int savedTier = tag.contains(TELEKINESIS_TIER_KEY) ? tag.getInt(TELEKINESIS_TIER_KEY) : 0;
        int derivedTier = deriveTelekinesisTier();
        if (legacyTelekinesis && savedTier > derivedTier) {
            // Migrate only the former unified-node shape. An arbitrary tier
            // value in an explicit-node save must not grant new skills.
            setTelekinesisTier(savedTier);
        } else {
            telekinesisTier = derivedTier;
        }
        List<String> miningWheel = new ArrayList<>(
                readWheel(tag, wheelKey(MagicStance.MINING), MagicStance.MINING));
        List<String> combatWheel = new ArrayList<>(
                readWheel(tag, wheelKey(MagicStance.COMBAT), MagicStance.COMBAT));
        migrateMegalithWheel(miningWheel, combatWheel);
        setRadialWheel(MagicStance.MINING, miningWheel);
        setRadialWheel(MagicStance.COMBAT, combatWheel);
        CompoundTag savedKeybinds = tag.getCompound(ABILITY_KEYBINDS_KEY);
        Map<String, Integer> keybinds = new HashMap<>();
        for (String abilityId : savedKeybinds.getAllKeys()) {
            int keyCode = savedKeybinds.getInt(abilityId);
            if (RadialAbility.byId(abilityId) != null && keyCode > 0 && keyCode <= 65535) {
                keybinds.put(abilityId, keyCode);
            }
        }
        setAbilityKeybinds(keybinds);
    }

    /** Moves the pre-1.0 Megalith wheel entry to the COMBAT wheel once. */
    private static void migrateMegalithWheel(List<String> miningWheel, List<String> combatWheel) {
        String megalith = RadialAbility.MEGALITH.getId();
        boolean foundInMining = false;
        for (int slot = 0; slot < miningWheel.size(); slot++) {
            if (megalith.equals(miningWheel.get(slot))) {
                miningWheel.set(slot, "");
                foundInMining = true;
            }
        }
        if (!foundInMining || combatWheel.contains(megalith)) {
            return;
        }
        int emptySlot = combatWheel.indexOf("");
        if (emptySlot >= 0) {
            combatWheel.set(emptySlot, megalith);
        }
    }

    private static List<String> readWheel(CompoundTag tag, String key, MagicStance stance) {
        ListTag saved = tag.getList(key, Tag.TAG_STRING);
        if (saved.size() != RadialAbility.WHEEL_SLOTS) {
            return RadialAbility.defaultWheel(stance);
        }
        List<String> wheel = new ArrayList<>(RadialAbility.WHEEL_SLOTS);
        for (int i = 0; i < saved.size(); i++) {
            wheel.add(saved.getString(i));
        }
        return wheel;
    }
}
