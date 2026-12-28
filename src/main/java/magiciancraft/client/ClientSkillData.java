package magiciancraft.client;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Client-side snapshot used by screens; never authoritative for unlocks or XP. */
public final class ClientSkillData {
    private static Set<String> unlockedSkills = Set.of(SkillTree.ROOT_ID);
    private static int skillPoints;
    private static Map<ExperienceCategory, CategoryExperience> experience = defaultExperience();
    private static int miningAbilitySelection;
    private static MagicStance magicStance = MagicStance.MINING;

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
        Set<String> copy = new HashSet<>();
        copy.add(SkillTree.ROOT_ID);
        for (String id : ids) {
            String canonical = SkillNode.canonicalId(id);
            if (canonical != null) {
                copy.add(canonical);
            }
        }
        unlockedSkills = Set.copyOf(copy);
        skillPoints = Math.max(0, points);
        miningAbilitySelection = Math.max(0, Math.min(3, selection));
        magicStance = stance == null ? MagicStance.MINING : stance;
        EnumMap<ExperienceCategory, CategoryExperience> progress =
                new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            progress.put(category, values.getOrDefault(category, CategoryExperience.EMPTY));
        }
        experience = Collections.unmodifiableMap(progress);
    }

    public static synchronized Set<String> getUnlockedSkills() {
        return Set.copyOf(unlockedSkills);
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

    public static synchronized CategoryExperience getProgress(ExperienceCategory category) {
        return experience.getOrDefault(category, CategoryExperience.EMPTY);
    }

    public static synchronized Map<ExperienceCategory, CategoryExperience> getAllProgress() {
        return Collections.unmodifiableMap(new EnumMap<>(experience));
    }

    public static synchronized void clear() {
        unlockedSkills = Set.of(SkillTree.ROOT_ID);
        skillPoints = 0;
        experience = defaultExperience();
        miningAbilitySelection = 0;
        magicStance = MagicStance.MINING;
    }
}
