package magiciancraft.client;

import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Client-side snapshot used by screens; never authoritative for unlocks or XP. */
public final class ClientSkillData {
    private static final int MAX_MINING_SELECTION = 4;
    private static Set<String> unlockedSkills = Set.of(SkillTree.ROOT_ID);
    private static Map<String, Integer> skillLevels = Map.of();
    private static int skillPoints;
    private static Map<ExperienceCategory, CategoryExperience> experience = defaultExperience();
    private static int miningAbilitySelection;
    private static MagicStance magicStance = MagicStance.MINING;
    private static int telekinesisTier;
    private static EnumMap<MagicStance, List<String>> radialWheels = defaultWheels();
    private static Map<String, Integer> abilityKeybinds = RadialAbility.defaultKeybinds();

    private ClientSkillData() {
    }

    private static Map<ExperienceCategory, CategoryExperience> defaultExperience() {
        EnumMap<ExperienceCategory, CategoryExperience> result =
                new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            result.put(category, CategoryExperience.EMPTY);
        }
        return Collections.unmodifiableMap(result);
    }

    private static EnumMap<MagicStance, List<String>> defaultWheels() {
        EnumMap<MagicStance, List<String>> result = new EnumMap<>(MagicStance.class);
        for (MagicStance stance : MagicStance.values()) {
            result.put(stance, List.copyOf(RadialAbility.defaultWheel(stance)));
        }
        return result;
    }

    public static synchronized void update(Collection<String> ids, int points) {
        update(ids, points, Collections.emptyMap());
    }

    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values) {
        update(ids, points, values, 0, MagicStance.MINING);
    }

    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values,
                                           int selection) {
        update(ids, points, values, selection, MagicStance.MINING);
    }

    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values,
                                           int selection, MagicStance stance) {
        update(ids, points, values, selection, stance, inferTelekinesisTier(ids, Map.of()),
                RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(), Map.of());
    }

    /** Compatibility overload for callers which do not yet have keybinds or levels. */
    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values,
                                           int selection, MagicStance stance, int tier,
                                           List<String> miningWheel, List<String> combatWheel) {
        update(ids, points, values, selection, stance, tier, miningWheel, combatWheel, Map.of(), Map.of());
    }

    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values,
                                           int selection, MagicStance stance, int tier,
                                           List<String> miningWheel, List<String> combatWheel,
                                           Map<String, Integer> keybinds) {
        update(ids, points, values, selection, stance, tier, miningWheel, combatWheel,
                keybinds, Map.of());
    }

    /** Full authoritative snapshot, including consolidated-node levels. */
    public static synchronized void update(Collection<String> ids, int points,
                                           Map<ExperienceCategory, CategoryExperience> values,
                                           int selection, MagicStance stance, int tier,
                                           List<String> miningWheel, List<String> combatWheel,
                                           Map<String, Integer> keybinds,
                                           Map<String, Integer> levels) {
        Set<String> copy = new HashSet<>();
        copy.add(SkillTree.ROOT_ID);
        if (ids != null) {
            for (String id : ids) {
                String canonical = SkillNode.canonicalId(id);
                if (canonical != null) {
                    copy.add(canonical);
                }
            }
        }
        unlockedSkills = Set.copyOf(copy);
        Map<String, Integer> mergedLevels = inferSkillLevels(ids);
        if (levels != null) {
            for (Map.Entry<String, Integer> entry : levels.entrySet()) {
                SkillNode node = SkillNode.canonicalNode(entry.getKey());
                if (node != null && node.isMultiLevel() && entry.getValue() != null
                        && entry.getValue() > 0) {
                    mergedLevels.merge(node.getId(), Math.min(node.getMaxLevel(), entry.getValue()),
                            Math::max);
                }
            }
        }
        if (tier > 0) {
            mergedLevels.put(SkillNode.TELEKINESIS.getId(), Math.max(
                    mergedLevels.getOrDefault(SkillNode.TELEKINESIS.getId(), 0),
                    Math.min(2, tier)));
        }
        skillLevels = normalizeSkillLevels(copy, mergedLevels);
        skillPoints = Math.max(0, points);
        miningAbilitySelection = Math.max(0, Math.min(MAX_MINING_SELECTION, selection));
        magicStance = stance == null ? MagicStance.MINING : stance;
        telekinesisTier = tier > 0 ? Math.min(3, tier)
                : inferTelekinesisTier(copy, skillLevels);
        radialWheels = new EnumMap<>(MagicStance.class);
        for (MagicStance stanceValue : MagicStance.values()) {
            radialWheels.put(stanceValue, normalizeWheel(
                    stanceValue == MagicStance.COMBAT ? combatWheel : miningWheel, stanceValue));
        }
        abilityKeybinds = normalizeKeybinds(keybinds);
        EnumMap<ExperienceCategory, CategoryExperience> progress =
                new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            progress.put(category, values.getOrDefault(category, CategoryExperience.EMPTY));
        }
        experience = Collections.unmodifiableMap(progress);
    }

    private static Map<String, Integer> inferSkillLevels(Collection<String> ids) {
        Map<String, Integer> result = new HashMap<>();
        if (ids == null) {
            return result;
        }
        for (String id : ids) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isMultiLevel()) {
                int level = Math.max(result.getOrDefault(node.getId(), 0),
                        SkillNode.requiredLevel(id));
                result.put(node.getId(), Math.min(node.getMaxLevel(), level));
            }
        }
        if (containsCanonical(ids, "mining_megalith")) {
            result.put(SkillNode.TELEKINESIS.getId(), 2);
        }
        return result;
    }

    private static Map<String, Integer> normalizeSkillLevels(Set<String> ids,
                                                              Map<String, Integer> supplied) {
        Map<String, Integer> result = new HashMap<>();
        for (String id : ids) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isMultiLevel()) {
                int inferred = SkillNode.requiredLevel(id);
                int level = supplied == null ? inferred : supplied.getOrDefault(node.getId(), inferred);
                result.put(node.getId(), Math.max(inferred, Math.min(node.getMaxLevel(), level)));
            }
        }
        if (supplied != null) {
            for (Map.Entry<String, Integer> entry : supplied.entrySet()) {
                SkillNode node = SkillNode.canonicalNode(entry.getKey());
                if (node != null && node.isMultiLevel() && ids.contains(node.getId())
                        && entry.getValue() != null && entry.getValue() > 0) {
                    result.put(node.getId(), Math.max(result.getOrDefault(node.getId(), 0),
                            Math.min(node.getMaxLevel(), entry.getValue())));
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static int inferTelekinesisTier(Collection<String> ids, Map<String, Integer> levels) {
        // Keep the legacy tier-three compatibility view for Megalith. The
        // consolidated Telekinesis node itself remains capped at level two.
        if (containsCanonical(ids, "mining_megalith")) {
            return 3;
        }
        Integer supplied = levels == null ? null : levels.get(SkillNode.TELEKINESIS.getId());
        if (supplied != null) {
            return supplied;
        }
        if (containsCanonical(ids, "mining_arsenal") || containsCanonical(ids, "mining_abilities_4")) {
            return 2;
        }
        return containsCanonical(ids, "mining_quarry") || containsCanonical(ids, "mining_abilities_2")
                || containsCanonical(ids, "mining_telekinesis") ? 1 : 0;
    }

    private static boolean containsCanonical(Collection<String> ids, String id) {
        String canonical = SkillNode.canonicalId(id);
        for (String candidate : ids) {
            if (id.equals(candidate) || (canonical != null && canonical.equals(SkillNode.canonicalId(candidate)))) {
                return true;
            }
        }
        return false;
    }

    private static List<String> normalizeWheel(List<String> wheel, MagicStance stance) {
        if (wheel == null || wheel.size() != RadialAbility.WHEEL_SLOTS) {
            return List.copyOf(RadialAbility.defaultWheel(stance));
        }
        List<String> copy = new ArrayList<>(RadialAbility.WHEEL_SLOTS);
        for (String id : wheel) {
            copy.add(id == null ? "" : id);
        }
        return List.copyOf(copy);
    }

    private static Map<String, Integer> normalizeKeybinds(Map<String, Integer> keybinds) {
        if (keybinds == null || keybinds.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> copy = new HashMap<>();
        for (Map.Entry<String, Integer> entry : keybinds.entrySet()) {
            if ((RadialAbility.byId(entry.getKey()) != null
                    || ApexComboKeybinds.isApexKeybind(entry.getKey()))
                    && entry.getValue() != null && entry.getValue() > 0 && entry.getValue() <= 65535) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return Collections.unmodifiableMap(copy);
    }

    public static synchronized Set<String> getUnlockedSkills() {
        return Set.copyOf(unlockedSkills);
    }

    public static synchronized Map<String, Integer> getSkillLevels() {
        return Collections.unmodifiableMap(new HashMap<>(skillLevels));
    }

    public static synchronized int getSkillLevel(String id) {
        String canonical = SkillNode.canonicalId(id);
        if (canonical == null) {
            return 0;
        }
        return skillLevels.getOrDefault(canonical, unlockedSkills.contains(canonical) ? 1 : 0);
    }

    public static synchronized boolean isSkillUnlocked(SkillNode node) {
        return node != null && getSkillLevel(node.getId()) >= SkillNode.requiredLevel(node.getId());
    }

    public static synchronized int getSkillPoints() {
        return skillPoints;
    }

    public static synchronized int getMiningAbilitySelection() {
        return miningAbilitySelection;
    }

    public static synchronized MagicStance getMagicStance() {
        return magicStance;
    }

    public static synchronized int getTelekinesisTier() {
        return telekinesisTier;
    }

    public static synchronized List<String> getRadialWheel(MagicStance stance) {
        MagicStance safe = stance == null ? MagicStance.MINING : stance;
        return List.copyOf(radialWheels.getOrDefault(safe, RadialAbility.defaultWheel(safe)));
    }

    public static synchronized Map<String, Integer> getAbilityKeybinds() {
        return Collections.unmodifiableMap(new HashMap<>(abilityKeybinds));
    }

    public static synchronized int getAbilityKeybind(String abilityId) {
        return abilityKeybinds.getOrDefault(abilityId, 0);
    }

    public static synchronized boolean isAbilityUnlocked(RadialAbility ability) {
        return ability != null && ability.isUnlocked(getUnlockedSkills(), getTelekinesisTier(),
                getSkillLevels());
    }

    /** Optimistic editor update; the next server snapshot is authoritative. */
    public static synchronized void updateRadialWheel(MagicStance stance, List<String> wheel) {
        if (stance != null && wheel != null && wheel.size() == RadialAbility.WHEEL_SLOTS) {
            radialWheels.put(stance, normalizeWheel(wheel, stance));
        }
    }

    /** Optimistic keybind editor update; the server snapshot confirms it. */
    public static synchronized void updateAbilityKeybind(String abilityId, int keyCode) {
        if (RadialAbility.byId(abilityId) == null && !ApexComboKeybinds.isApexKeybind(abilityId)) {
            return;
        }
        Map<String, Integer> copy = new HashMap<>(abilityKeybinds);
        if (keyCode <= 0) {
            copy.remove(abilityId);
        } else if (keyCode <= 65535) {
            copy.entrySet().removeIf(entry -> entry.getValue() == keyCode);
            copy.put(abilityId, keyCode);
        }
        abilityKeybinds = Collections.unmodifiableMap(copy);
    }

    public static synchronized CategoryExperience getProgress(ExperienceCategory category) {
        return experience.getOrDefault(category, CategoryExperience.EMPTY);
    }

    public static synchronized Map<ExperienceCategory, CategoryExperience> getAllProgress() {
        return Collections.unmodifiableMap(new EnumMap<>(experience));
    }

    public static synchronized void clear() {
        unlockedSkills = Set.of(SkillTree.ROOT_ID);
        skillLevels = Map.of();
        skillPoints = 0;
        experience = defaultExperience();
        miningAbilitySelection = 0;
        magicStance = MagicStance.MINING;
        telekinesisTier = 0;
        radialWheels = defaultWheels();
        abilityKeybinds = RadialAbility.defaultKeybinds();
    }
}
