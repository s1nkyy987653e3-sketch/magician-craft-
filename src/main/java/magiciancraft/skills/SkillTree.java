package magiciancraft.skills;

import java.util.Set;

/** Server- and client-shared rules for reading and unlocking the skill tree. */
public final class SkillTree {
    public static final String ROOT_ID = "root";
    public static final String MINING_SPEED_ID = "mining_speed_1";
    @Deprecated
    public static final String LEGACY_MINING_SPEED_ID = "mining_speed";
    public static final String LEGACY_ARSENAL_NODE_ID = "mining_abilities_4";

    private SkillTree() {
    }

    public static boolean isUnlocked(SkillNode node, Set<String> unlocked) {
        if (node == null) {
            return false;
        }
        if (node.isAutoUnlocked()) {
            return true;
        }
        if (unlocked == null) {
            return false;
        }
        for (String id : unlocked) {
            if (node.getId().equals(SkillNode.canonicalId(id))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isUnlocked(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return false;
        }
        if (node == SkillNode.MINING_ABILITIES_2) {
            return data.getTelekinesisTier() >= 1 && data.isUnlocked(node.getId());
        }
        return isUnlocked(node, data.getUnlockedSkills());
    }

    /** Data-aware variant used by the server and the unified-node GUI. */
    public static boolean canUnlock(SkillNode node, SkillData data) {
        if (node == null || data == null || node.isAutoUnlocked()) {
            return false;
        }
        if (node == SkillNode.MINING_ABILITIES_2) {
            int tier = data.getTelekinesisTier();
            if (tier == 0 && data.isUnlocked(node.getId())) {
                tier = 1;
            }
            return canUnlockTelekinesis(node, tier,
                    data.isUnlocked(node.getId()), isParentUnlocked(node, data),
                    data.getSkillPoints());
        }
        if (isUnlocked(node, data)) {
            return false;
        }
        return isParentUnlocked(node, data) && data.getSkillPoints() >= node.getCost();
    }

    /**
     * Set-based compatibility API. A legacy Arsenal id is enough to infer tier
     * two; current saves use the explicit tier stored in {@link SkillData}.
     */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints) {
        if (node == null || node.isAutoUnlocked() || isUnlocked(node, unlocked)
                && node != SkillNode.MINING_ABILITIES_2) {
            return false;
        }
        if (node == SkillNode.MINING_ABILITIES_2) {
            int tier = unlocked != null && unlocked.contains(LEGACY_ARSENAL_NODE_ID) ? 2
                    : isUnlocked(node, unlocked) ? 1 : 0;
            return canUnlockTelekinesis(node, tier, isUnlocked(node, unlocked),
                    isParentUnlocked(node, unlocked), availablePoints);
        }
        SkillNode parent = node.getParent();
        if (parent != null && !isUnlocked(parent, unlocked)) {
            return false;
        }
        return availablePoints >= node.getCost();
    }

    public static boolean canUnlock(String id, Set<String> unlocked, int availablePoints) {
        return canUnlock(SkillNode.byId(id), unlocked, availablePoints);
    }

    /** Set-based variant with an explicit unified-telekinesis tier for clients. */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints,
                                    int telekinesisTier) {
        if (node == SkillNode.MINING_ABILITIES_2) {
            return canUnlockTelekinesis(node, telekinesisTier, isUnlocked(node, unlocked),
                    isParentUnlocked(node, unlocked), availablePoints);
        }
        return canUnlock(node, unlocked, availablePoints);
    }

    public static int getCost(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return 0;
        }
        if (node == SkillNode.MINING_ABILITIES_2) {
            int tier = data.getTelekinesisTier();
            if (tier == 0 && data.isUnlocked(node.getId())) {
                tier = 1;
            }
            return node.getCost(tier);
        }
        return node.getCost();
    }

    private static boolean canUnlockTelekinesis(SkillNode node, int tier, boolean owned,
                                                 boolean parentUnlocked, int availablePoints) {
        if (tier >= 2 || !parentUnlocked) {
            return false;
        }
        if (tier == 0) {
            return !owned && availablePoints >= node.getCost(0);
        }
        return owned && availablePoints >= node.getCost(1);
    }

    private static boolean isParentUnlocked(SkillNode node, SkillData data) {
        SkillNode parent = node.getParent();
        return parent == null || isUnlocked(parent, data);
    }

    private static boolean isParentUnlocked(SkillNode node, Set<String> unlocked) {
        SkillNode parent = node.getParent();
        return parent == null || isUnlocked(parent, unlocked);
    }
}
