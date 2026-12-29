package magiciancraft.skills;

import java.util.Set;

/**
 * Shared rules for reading and unlocking the explicit skill tree.
 *
 * <p>The old single telekinesis node used to upgrade in place. Quarry, Arsenal
 * and Megalith are now separate nodes, so every unlock follows the ordinary
 * parent-and-points rule. The tier value remains only as a persisted,
 * derived compatibility value for older callers and saves.</p>
 */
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
        return node != null && data != null && isUnlocked(node, data.getUnlockedSkills());
    }

    /**
     * Fog-of-war visibility is deliberately independent of the player's point
     * balance. A node is visible when it is owned, is the root, or its direct
     * parent is owned. Affordability is checked only by {@link #canUnlock}.
     */
    public static boolean isVisible(SkillNode node, Set<String> unlocked) {
        if (node == null) {
            return false;
        }
        if (node.isAutoUnlocked() || isUnlocked(node, unlocked)) {
            return true;
        }
        SkillNode parent = node.getParent();
        return parent != null && isUnlocked(parent, unlocked);
    }

    /**
     * Compatibility overload for older callers. The points argument is ignored:
     * visibility must never deadlock progression when the player has zero points.
     */
    public static boolean isVisible(SkillNode node, Set<String> unlocked, int availablePoints) {
        return isVisible(node, unlocked);
    }

    /** A node is available exactly when its parent is owned and points suffice. */
    public static boolean canUnlock(SkillNode node, SkillData data) {
        if (node == null || data == null || node.isAutoUnlocked() || isUnlocked(node, data)) {

            return false;
        }
        return isParentUnlocked(node, data) && data.getSkillPoints() >= node.getCost();
    }

    /** Set-based compatibility API; explicit node ids remain authoritative. */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints) {
        if (node == null || node.isAutoUnlocked() || isUnlocked(node, unlocked)) {
            return false;
        }
        SkillNode parent = node.getParent();
        return (parent == null || isUnlocked(parent, unlocked)) && availablePoints >= node.getCost();
    }

    public static boolean canUnlock(String id, Set<String> unlocked, int availablePoints) {
        return canUnlock(SkillNode.byId(id), unlocked, availablePoints);
    }

    /**
     * Retained for older client callers. The tier argument no longer turns a
     * locked explicit node into an unlock; it is only used by legacy save
     * migration in {@link SkillDataImpl}.
     */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints,
                                    int telekinesisTier) {
        return canUnlock(node, unlocked, availablePoints);
    }

    public static int getCost(SkillNode node, SkillData data) {
        return node == null || data == null ? 0 : node.getCost();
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
