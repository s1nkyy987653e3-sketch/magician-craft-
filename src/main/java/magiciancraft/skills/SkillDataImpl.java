package magiciancraft.skills;

import magiciancraft.combo.ApexComboKeybinds;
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

/** Default capability implementation with defensive NBT loading and level migration. */
public final class SkillDataImpl implements SkillData {
    private static final String UNLOCKED_KEY = "UnlockedSkills";
    private static final String SKILL_LEVELS_KEY = "SkillLevels";
    private static final String POINTS_KEY = "SkillPoints";
    private static final String EXPERIENCE_KEY = "CategoryExperience";
    private static final String CURRENT_MANA_KEY = "CurrentMana";
    private static final String MAX_MANA_KEY = "MaxMana";
    private static final String MANA_REGEN_KEY = "ManaRegen";
    private static final String MANA_ACTIVE_KEY = "ManaActive";
    private static final String MAGIC_STANCE_KEY = "MagicStance";
    private static final String HAS_AIR_DASHED_KEY = "HasAirDashed";
    private static final String CRIT_CYCLE_KEY = "CritCycle";
    private static final String MINING_ABILITY_SELECTION_KEY = "MiningAbilitySelection";
    private static final String TELEKINESIS_TIER_KEY = "TelekinesisTier";
    private static final String ABILITY_KEYBINDS_KEY = "AbilityKeybinds";
    private static final String ABILITY_KEYBINDS_VERSION_KEY = "AbilityKeybindsVersion";
    private static final int ABILITY_KEYBINDS_VERSION = 2;
    private static final String LEGACY_QUARRY_NODE = "mining_abilities_2";
    private static final String LEGACY_ARSENAL_NODE = "mining_abilities_4";

    private static final float DEFAULT_MANA = 50.0F;
    private static final float DEFAULT_MANA_REGEN = 2.0F;
    private static final int MAX_MINING_SELECTION = 4;
    private static final int MAX_TELEKINESIS_LEVEL = 2;

    private final Set<String> unlockedSkills = new HashSet<>();
    private final Map<String, Integer> skillLevels = new HashMap<>();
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
    private boolean hasAirDashed;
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
        abilityKeybinds.putAll(RadialAbility.defaultKeybinds());
        abilityKeybinds.putIfAbsent(ApexComboKeybinds.ID, ApexComboKeybinds.DEFAULT_KEY_CODE);
    }

    @Override
    public Set<String> getUnlockedSkills() {
        Set<String> result = new HashSet<>();
        for (String id : unlockedSkills) {
            String canonical = SkillNode.canonicalId(id);
            if (canonical != null) {
                result.add(canonical);
            }
        }
        result.add(SkillTree.ROOT_ID);
        return Collections.unmodifiableSet(result);
    }

    @Override
    public int getSkillPoints() {
        return skillPoints;
    }

    @Override
    public boolean isUnlocked(String id) {
        String canonical = SkillNode.canonicalId(id);
        if (SkillTree.ROOT_ID.equals(canonical)) {
            return true;
        }
        if (canonical == null) {
            return false;
        }
        SkillNode node = SkillNode.byId(canonical);
        if (node != null && node.isApex() && SkillTree.countApexUnlocks(unlockedSkills) > 1) {
            return false;
        }
        return getCanonicalLevel(canonical) >= SkillNode.requiredLevel(id);
    }

    @Override
    public int getSkillLevel(String id) {
        String canonical = SkillNode.canonicalId(id);
        return canonical == null ? 0 : getCanonicalLevel(canonical);
    }

    private int getCanonicalLevel(String canonical) {
        if (canonical == null) {
            return 0;
        }
        SkillNode node = SkillNode.byId(canonical);
        if (node == null) {
            return 0;
        }
        if (node.isAutoUnlocked()) {
            return node.getMaxLevel();
        }
        boolean present = false;
        int inferred = 0;
        for (String id : unlockedSkills) {
            if (canonical.equals(SkillNode.canonicalId(id))) {
                present = true;
                inferred = Math.max(inferred, SkillNode.requiredLevel(id));
            }
        }
        if (!present) {
            return 0;
        }
        if (!node.isMultiLevel()) {
            return 1;
        }
        int stored = skillLevels.getOrDefault(canonical, inferred);
        return Math.max(1, Math.min(node.getMaxLevel(), Math.max(inferred, stored)));
    }

    @Override
    public Map<String, Integer> getSkillLevels() {
        Map<String, Integer> result = new HashMap<>();
        for (SkillNode node : SkillNode.all()) {
            if (node.isMultiLevel()) {
                int level = getCanonicalLevel(node.getId());
                if (level > 0) {
                    result.put(node.getId(), level);
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }

    @Override
    public void unlock(String id) {
        SkillNode node = SkillNode.canonicalNode(id);
        if (node == null) {
            return;
        }
        if (node == SkillNode.MINING_MEGALITH
                && getCanonicalLevel(SkillNode.TELEKINESIS.getId()) < 2) {
            return;
        }
        if (node.isApex() && (isUnlocked(node.getId()) || hasOtherApexUnlocked(node))) {
            return;
        }
        if (node.isMultiLevel() && !SkillNode.isLegacyLevelId(id)) {
            // Repeated unlocks of one widget buy the next sequential level.
            int next = Math.min(node.getMaxLevel(), getCanonicalLevel(node.getId()) + 1);
            setSkillLevel(node.getId(), next);
        } else {
            addMigratedWithParents(id, SkillNode.requiredLevel(id));
        }
        recomputeTelekinesisTier();
    }

    @Override
    public void setSkillLevel(String id, int level) {
        SkillNode node = SkillNode.canonicalNode(id);
        if (node == null) {
            return;
        }
        String canonical = node.getId();
        int requested = Math.max(0, Math.min(node.getMaxLevel(), level));
        if (node == SkillNode.MINING_MEGALITH && requested > 0
                && getCanonicalLevel(SkillNode.TELEKINESIS.getId()) < 2) {
            return;
        }
        if (node.isApex() && requested > 0
                && (isUnlocked(node.getId()) || hasOtherApexUnlocked(node))) {
            return;
        }
        if (node.isMultiLevel()) {
            if (requested == 0) {
                setMultiLevelInternal(node, 0);
            } else {
                SkillNode parent = node.getParent();
                if (parent != null) {
                    addMigratedWithParents(parent.getId(), 1);
                }
                setMultiLevelInternal(node, requested);
            }
        } else if (requested > 0) {
            addMigratedWithParents(canonical, 1);
        } else {
            removeCanonicalUnlocks(canonical);
        }
        recomputeTelekinesisTier();
    }

    @Override
    public void unlockAll() {
        for (SkillNode node : SkillNode.all()) {
            // Apex attunement is earned with items and can never be granted by QA.
            if (node.isApex()) {
                continue;
            }
            unlockedSkills.add(node.getId());
            if (node.isMultiLevel()) {
                skillLevels.put(node.getId(), node.getMaxLevel());
            }
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
        recomputeTelekinesisTier();
    }

    @Override
    public int resetSkills() {
        long refund = 0;
        SkillNode retainedApex = null;
        for (SkillNode node : SkillNode.all()) {
            if (node.isApex()) {
                if (retainedApex == null && isUnlocked(node.getId())) {
                    retainedApex = node;
                }
                continue; // The heart/diamonds are consumed; attunement is permanent.
            }
            refund += node.getTotalCost(getCanonicalLevel(node.getId()));
        }
        unlockedSkills.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        if (retainedApex != null) {
            unlockedSkills.add(retainedApex.getId());
        }
        skillLevels.clear();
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
    public boolean hasAirDashed() {
        return hasAirDashed;
    }

    @Override
    public void setHasAirDashed(boolean hasAirDashed) {
        this.hasAirDashed = hasAirDashed;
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

    /**
     * Legacy compatibility view: zero locked, one Telekinesis I, two
     * Telekinesis II, and three when the separate Megalith node is also owned.
     * Gameplay code uses {@link #getSkillLevel(String)} for actual levels.
     */
    @Override
    public int getTelekinesisTier() {
        return deriveTelekinesisTier();
    }

    /** Legacy migration entry point; explicit node levels are never downgraded. */
    @Override
    public void setTelekinesisTier(int tier) {
        int requested = Math.max(0, Math.min(3, tier));
        int level = Math.min(MAX_TELEKINESIS_LEVEL, requested);
        if (level > getCanonicalLevel(SkillNode.TELEKINESIS.getId())) {
            setSkillLevel(SkillNode.TELEKINESIS.getId(), level);
        }
        if (requested >= 3) {
            addMigratedWithParents(SkillNode.MINING_MEGALITH.getId(), 1);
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
        boolean apex = ApexComboKeybinds.isApexKeybind(abilityId);
        if ((ability == null && !apex) || keyCode < 0 || keyCode > 65535) {
            return;
        }
        String id = apex ? ApexComboKeybinds.ID : ability.getId();
        if (keyCode == 0) {
            abilityKeybinds.remove(id);
            return;
        }
        abilityKeybinds.entrySet().removeIf(entry -> entry.getValue() == keyCode);
        abilityKeybinds.put(id, keyCode);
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
        if (other == null) {
            return;
        }
        unlockedSkills.clear();
        skillLevels.clear();
        Map<String, Integer> otherLevels = other.getSkillLevels();
        Set<String> sourceIds = other.getUnlockedSkills();
        Set<String> snapshotIds = new HashSet<>();
        if (sourceIds != null) {
            snapshotIds.addAll(sourceIds);
        }
        if (other instanceof SkillDataImpl implementation) {
            // The public level map contains consolidated multi-level nodes only.
            // Include raw keys so a hidden level-only Apex conflict also fails closed.
            snapshotIds.addAll(implementation.skillLevels.keySet());
        }
        boolean invalidApexSnapshot = hasAmbiguousApexSnapshot(snapshotIds);
        for (String id : sourceIds) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node == null || (invalidApexSnapshot && node.isApex())) {
                continue;
            }
            int level = otherLevels.getOrDefault(node.getId(),
                    Math.max(other.getSkillLevel(id), SkillNode.requiredLevel(id)));
            addMigratedWithParents(node.getId(), Math.max(1, level));
        }
        if (invalidApexSnapshot) {
            removeApexState();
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
        setHasAirDashed(other.hasAirDashed());
        setCritCycle(other.getCritCycle());
        setMiningAbilitySelection(other.getMiningAbilitySelection());
        recomputeTelekinesisTier();
        for (MagicStance stance : MagicStance.values()) {
            setRadialWheel(stance, other.getRadialWheel(stance));
        }
        setAbilityKeybinds(other.getAbilityKeybinds());
    }

    private int deriveTelekinesisTier() {
        int level = getCanonicalLevel(SkillNode.TELEKINESIS.getId());
        if (level >= MAX_TELEKINESIS_LEVEL && isUnlocked(SkillNode.MINING_MEGALITH.getId())) {
            return 3;
        }
        return level;
    }

    private void recomputeTelekinesisTier() {
        telekinesisTier = deriveTelekinesisTier();
    }

    private void addMigratedWithParents(String id) {
        addMigratedWithParents(id, SkillNode.requiredLevel(id));
    }

    /** Adds a canonical node and its parents without granting unrelated new tiers. */
    private void addMigratedWithParents(String id, int minimumLevel) {
        SkillNode node = SkillNode.canonicalNode(id);
        if (node == null) {
            return;
        }
        int required = Math.max(minimumLevel, SkillNode.requiredLevel(id));
        if (node.isApex() && (isUnlocked(node.getId()) || hasOtherApexUnlocked(node))) {
            return;
        }
        if (node.isMultiLevel()) {
            int target = Math.max(getCanonicalLevel(node.getId()), required);
            setMultiLevelInternal(node, target);
        } else {
            unlockedSkills.add(node.getId());
        }

        SkillNode parent = node.getParent();
        // Flight predates Double Jump II. Keep old Flight-only saves without
        // silently granting the newly inserted prerequisite node.
        if (node == SkillNode.CHAR_FLIGHT && parent == SkillNode.CHAR_DOUBLE_JUMP_2
                && !unlockedSkills.contains(SkillNode.CHAR_DOUBLE_JUMP_2.getId())) {
            parent = parent.getParent();
        }
        if (parent != null) {
            int parentMinimum = node.getRequiredParentLevel();
            addMigratedWithParents(parent.getId(), parentMinimum);
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
    }

    private void setMultiLevelInternal(SkillNode node, int level) {
        int clamped = Math.max(0, Math.min(node.getMaxLevel(), level));
        removeCanonicalUnlocks(node.getId());
        if (clamped > 0) {
            unlockedSkills.add(node.getId());
            skillLevels.put(node.getId(), clamped);
        }
    }

    private void removeCanonicalUnlocks(String canonical) {
        unlockedSkills.removeIf(id -> canonical.equals(SkillNode.canonicalId(id)));
        skillLevels.remove(canonical);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        ListTag unlocked = new ListTag();
        getUnlockedSkills().stream().sorted().forEach(id -> unlocked.add(StringTag.valueOf(id)));
        tag.put(UNLOCKED_KEY, unlocked);
        CompoundTag levelsTag = new CompoundTag();
        getSkillLevels().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> levelsTag.putInt(entry.getKey(), entry.getValue()));
        tag.put(SKILL_LEVELS_KEY, levelsTag);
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
        tag.putBoolean(HAS_AIR_DASHED_KEY, hasAirDashed);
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
        tag.putInt(ABILITY_KEYBINDS_VERSION_KEY, ABILITY_KEYBINDS_VERSION);
        return tag;
    }

    private boolean hasOtherApexUnlocked(SkillNode requested) {
        for (String id : unlockedSkills) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isApex() && node != requested) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAmbiguousApexSnapshot(Iterable<String> ids) {
        Set<String> apexIds = new HashSet<>();
        if (ids != null) {
            for (String id : ids) {
                SkillNode node = SkillNode.canonicalNode(id);
                if (node != null && node.isApex()) {
                    apexIds.add(node.getId());
                }
            }
        }
        return apexIds.size() > 1;
    }

    private void removeApexState() {
        unlockedSkills.removeIf(id -> {
            SkillNode node = SkillNode.canonicalNode(id);
            return node != null && node.isApex();
        });
        skillLevels.keySet().removeIf(id -> {
            SkillNode node = SkillNode.canonicalNode(id);
            return node != null && node.isApex();
        });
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
        skillLevels.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        Map<String, Integer> savedLevels = readSkillLevels(tag);
        boolean explicitTelekinesis = savedLevels.containsKey(SkillNode.TELEKINESIS.getId());
        boolean unifiedTelekinesis = false;
        ListTag unlocked = tag.getList(UNLOCKED_KEY, Tag.TAG_STRING);
        Set<String> savedApexIds = new HashSet<>();
        for (int i = 0; i < unlocked.size(); i++) {
            SkillNode node = SkillNode.canonicalNode(unlocked.getString(i));
            if (node != null && node.isApex()) {
                savedApexIds.add(node.getId());
            }
        }
        // Apex nodes are not multi-level, so readSkillLevels intentionally
        // omits them. Inspect the raw compound too: a level-only Apex entry is
        // still part of an ambiguous save and must not be ignored.
        for (String id : tag.getCompound(SKILL_LEVELS_KEY).getAllKeys()) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isApex()) {
                savedApexIds.add(node.getId());
            }
        }
        // Multiple Apex IDs are a corrupt/ambiguous snapshot. Do not silently
        // keep whichever one happened to be visited first.
        boolean invalidApexSnapshot = savedApexIds.size() > 1;
        for (int i = 0; i < unlocked.size(); i++) {
            String id = unlocked.getString(i);
            SkillNode node = SkillNode.canonicalNode(id);
            if (invalidApexSnapshot && node != null && node.isApex()) {
                continue;
            }
            explicitTelekinesis |= isExplicitTelekinesisId(id);
            unifiedTelekinesis |= LEGACY_QUARRY_NODE.equals(id) || LEGACY_ARSENAL_NODE.equals(id);
            addMigratedWithParents(id, SkillNode.requiredLevel(id));
        }
        // The new level compound is authoritative when present; old explicit
        // IDs above have already supplied compatible fallback levels.
        for (Map.Entry<String, Integer> entry : savedLevels.entrySet()) {
            SkillNode node = SkillNode.canonicalNode(entry.getKey());
            if (invalidApexSnapshot && node != null && node.isApex()) {
                continue;
            }
            if (entry.getValue() > 0) {
                addMigratedWithParents(entry.getKey(), entry.getValue());
            }
        }
        if (invalidApexSnapshot) {
            unlockedSkills.removeIf(id -> {
                SkillNode node = SkillNode.canonicalNode(id);
                return node != null && node.isApex();
            });
            skillLevels.keySet().removeIf(id -> {
                SkillNode node = SkillNode.canonicalNode(id);
                return node != null && node.isApex();
            });
        }
        unlockedSkills.add(SkillTree.ROOT_ID);
        skillPoints = Math.max(0, tag.getInt(POINTS_KEY));
        int savedTier = tag.contains(TELEKINESIS_TIER_KEY) ? tag.getInt(TELEKINESIS_TIER_KEY) : 0;
        // Explicit old node IDs describe the purchased levels themselves. A
        // derived tier must not silently grant a later node. Only the former
        // unified-node save shape may use its saved tier for migration.
        if (savedTier > 0 && unifiedTelekinesis && !explicitTelekinesis) {
            int migratedLevel = Math.min(MAX_TELEKINESIS_LEVEL, savedTier);
            if (migratedLevel > getCanonicalLevel(SkillNode.TELEKINESIS.getId())) {
                setSkillLevel(SkillNode.TELEKINESIS.getId(), migratedLevel);
            }
            if (savedTier >= 3) {
                addMigratedWithParents(SkillNode.MINING_MEGALITH.getId(), 1);
            }
        }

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
        setHasAirDashed(tag.getBoolean(HAS_AIR_DASHED_KEY));
        setCritCycle(tag.getInt(CRIT_CYCLE_KEY));
        setMiningAbilitySelection(tag.getInt(MINING_ABILITY_SELECTION_KEY));

        telekinesisTier = deriveTelekinesisTier();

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
            if ((RadialAbility.byId(abilityId) != null || ApexComboKeybinds.isApexKeybind(abilityId))
                    && keyCode > 0 && keyCode <= 65535) {
                keybinds.put(abilityId, keyCode);
            }
        }
        if (tag.contains(ABILITY_KEYBINDS_KEY)) {
            // Saves written before the Combat spells have an empty/older
            // keybind compound. Add only free defaults; never steal a key
            // explicitly assigned to an older ability during this migration.
            if (tag.getInt(ABILITY_KEYBINDS_VERSION_KEY) < ABILITY_KEYBINDS_VERSION) {
                mergeFreeDefaultKeybinds(keybinds);
            }
            setAbilityKeybinds(keybinds);
        } else {
            abilityKeybinds.clear();
            abilityKeybinds.putAll(RadialAbility.defaultKeybinds());
        }
    }

    private static void mergeFreeDefaultKeybinds(Map<String, Integer> keybinds) {
        for (Map.Entry<String, Integer> entry : RadialAbility.defaultKeybinds().entrySet()) {
            boolean abilityBound = keybinds.containsKey(entry.getKey());
            boolean keyUsed = keybinds.containsValue(entry.getValue());
            if (!abilityBound && !keyUsed) {
                keybinds.put(entry.getKey(), entry.getValue());
            }
        }
    }

    private static boolean isExplicitTelekinesisId(String id) {
        return "mining_quarry".equals(id) || "mining_arsenal".equals(id)
                || SkillNode.TELEKINESIS.getId().equals(id);
    }

    private static Map<String, Integer> readSkillLevels(CompoundTag tag) {
        Map<String, Integer> result = new HashMap<>();
        CompoundTag levels = tag.getCompound(SKILL_LEVELS_KEY);
        for (String id : levels.getAllKeys()) {
            String canonical = SkillNode.canonicalId(id);
            SkillNode node = canonical == null ? null : SkillNode.byId(canonical);
            if (node != null && node.isMultiLevel()) {
                int saved = Math.max(0, Math.min(node.getMaxLevel(), levels.getInt(id)));
                if (saved > 0) {
                    int required = SkillNode.requiredLevel(id);
                    result.merge(canonical, Math.max(saved, required), Math::max);
                }
            }
        }
        return result;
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
