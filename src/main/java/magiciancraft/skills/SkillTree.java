package magiciancraft.skills;

import java.util.Set;

/** Server- and client-shared rules for reading and unlocking the skill tree. */
public final class SkillTree {
    public static final String ROOT_ID = "root";
    public static final String MINING_SPEED_ID = "mining_speed_1";
    @Deprecated
    public static final String LEGACY_MINING_SPEED_ID = "mining_speed";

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

    /**
     * Checks all rules which must be enforced by the server. The client uses the
     * same method only to decide which buttons look available.
     */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints) {
        if (node == null || node.isAutoUnlocked() || isUnlocked(node, unlocked)) {
            return false;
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
}
