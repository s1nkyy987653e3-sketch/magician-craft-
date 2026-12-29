package magiciancraft.skills;

/** Shared tier lookups for tree-driven stats and combat abilities. */
public final class SkillTiers {
    private SkillTiers() {
    }

    /** Returns the highest unlocked tier, or zero when the branch is locked. */
    public static int highestTier(SkillData data, String baseId, int maxTier) {
        int highest = 0;
        for (int tier = 1; tier <= maxTier; tier++) {
            if (data.isUnlocked(baseId + "_" + tier)) {
                highest = tier;
            }
        }
        return highest;
    }

    /** Counts unlocked nodes, matching the attribute modifiers applied by the tree. */
    public static int unlockedCount(SkillData data, String baseId, int maxTier) {
        int count = 0;
        for (int tier = 1; tier <= maxTier; tier++) {
            if (data.isUnlocked(baseId + "_" + tier)) {
                count++;
            }
        }
        return count;
    }
}
