package magiciancraft.skills;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Shared rules for reading and unlocking the skill tree, including node levels. */
public final class SkillTree {
    public static final String ROOT_ID = "root";
    public static final String MINING_SPEED_ID = "mining_speed_1";
    @Deprecated
    public static final String LEGACY_MINING_SPEED_ID = "mining_speed";
    public static final String LEGACY_ARSENAL_NODE_ID = "mining_abilities_4";

    private SkillTree() {
    }

    public static boolean isUnlocked(SkillNode node, Set<String> unlocked) {
        return isUnlocked(node, unlocked, Map.of());
    }

    /** Set-based snapshot variant with optional consolidated-node levels. */
    public static boolean isUnlocked(SkillNode node, Set<String> unlocked,
                                     Map<String, Integer> levels) {
        if (node == null) {
            return false;
        }
        if (node.isAutoUnlocked()) {
            return true;
        }
        if (unlocked == null || (node.isApex() && countApexUnlocks(unlocked) > 1)) {
            return false;
        }
        // Keep the requested legacy node's required level. For example, an
        // old mining_arsenal ID means level two, while the canonical
        // mining_telekinesis widget is unlocked at any purchased level.
        return getLevel(node, unlocked, levels) >= SkillNode.requiredLevel(node.getId());
    }

    public static boolean isUnlocked(SkillNode node, SkillData data) {
        return node != null && data != null && data.isUnlocked(node.getId());
    }

    /** Returns the purchased level represented by a client/server snapshot. */
    public static int getLevel(SkillNode node, Set<String> unlocked,
                               Map<String, Integer> levels) {
        if (node == null || unlocked == null) {
            return 0;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null) {
            return 0;
        }
        if (canonical.isAutoUnlocked()) {
            return canonical.getMaxLevel();
        }
        String canonicalId = canonical.getId();
        boolean present = false;
        int inferred = 0;
        for (String id : unlocked) {
            if (canonicalId.equals(SkillNode.canonicalId(id))) {
                present = true;
                inferred = Math.max(inferred, SkillNode.requiredLevel(id));
            }
        }
        if (!present) {
            return 0;
        }
        Integer explicit = levels == null ? null : levels.get(canonicalId);
        int clampedInferred = Math.max(1, Math.min(canonical.getMaxLevel(), inferred));
        if (explicit != null) {
            return Math.max(clampedInferred,
                    Math.max(0, Math.min(canonical.getMaxLevel(), explicit)));
        }
        return clampedInferred;
    }

    /** Fog-of-war visibility is independent of the available point balance. */
    public static boolean isVisible(SkillNode node, Set<String> unlocked) {
        return isVisible(node, unlocked, Map.of());
    }

    public static boolean isVisible(SkillNode node, Set<String> unlocked,
                                    Map<String, Integer> levels) {
        if (node == null) {
            return false;
        }
        if (node.isAutoUnlocked() || isUnlocked(node, unlocked, levels)) {
            return true;
        }
        SkillNode canonical = canonical(node);
        SkillNode parent = canonical == null ? null : canonical.getParent();
        if (parent == null) {
            return false;
        }
        int required = canonical.getRequiredParentLevel();
        return getLevel(parent, unlocked, levels) >= required;
    }

    public static boolean isVisible(SkillNode node, Set<String> unlocked, int availablePoints) {
        return isVisible(node, unlocked);
    }

    /** A multi-level node remains purchasable until its next level is maxed. */
    public static boolean canUnlock(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return false;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null || canonical.isAutoUnlocked()
                || (canonical.isApex() && countApexUnlocks(data.getUnlockedSkills()) > 0)) {
            return false;
        }
        int current = data.getSkillLevel(canonical.getId());
        if (canonical.isMultiLevel() ? current >= canonical.getMaxLevel()
                : data.isUnlocked(canonical.getId())) {
            return false;
        }
        return isParentUnlocked(canonical, data)
                && data.getSkillPoints() >= getCost(canonical, data);
    }

    /** Combined server-side requirement check, including the next catalyst cost. */
    public static boolean canUnlock(SkillNode node, SkillData data, int availableDiamonds) {
        return canUnlock(node, data)
                && availableDiamonds >= getDiamondCost(node, data);
    }

    /** Combined client snapshot check used by the skill tree buttons. */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints,
                                    Map<String, Integer> levels, int availableDiamonds) {
        return canUnlock(node, unlocked, availablePoints, levels)
                && availableDiamonds >= getDiamondCost(node, unlocked, levels);
    }

    /**
     * Diamond catalysts belong to a particular purchase, not to the whole node.
     * Thus earlier levels and an already-maxed node never charge diamonds again.
     */
    public static int getDiamondCost(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return 0;
        }
        SkillNode canonical = canonical(node);
        return canonical == null ? 0
                : getDiamondCost(canonical, data.getSkillLevel(canonical.getId()));
    }

    /** Diamond cost for a client skill/level snapshot. */
    public static int getDiamondCost(SkillNode node, Set<String> unlocked,
                                     Map<String, Integer> levels) {
        SkillNode canonical = canonical(node);
        return canonical == null ? 0
                : getDiamondCost(canonical, getLevel(canonical, unlocked, levels));
    }

    /** Returns the catalyst price for buying the level after {@code currentLevel}. */
    public static int getDiamondCost(SkillNode node, int currentLevel) {
        SkillNode canonical = canonical(node);
        if (canonical == null || canonical.isAutoUnlocked()) {
            return 0;
        }
        int current = Math.max(0, Math.min(canonical.getMaxLevel(), currentLevel));
        if (canonical.isMultiLevel() ? current >= canonical.getMaxLevel() : current > 0) {
            return 0;
        }
        int nextLevel = current + 1;
        if (canonical == SkillNode.CHAR_FLIGHT && nextLevel == 1) {
            return 1;
        }
        if (canonical == SkillNode.MINING_MEGALITH && nextLevel == 2) {
            return 2;
        }
        if (canonical.isApex() && nextLevel == 1) {
            return 3;
        }
        if ((canonical == SkillNode.MANA_SHIELD || canonical == SkillNode.MANA_MEDITATION)
                && nextLevel == 3) {
            return 1;
        }
        return 0;
    }

    /** Set-based compatibility API; explicit node ids remain authoritative. */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints) {
        return canUnlock(node, unlocked, availablePoints, Map.of());
    }

    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints,
                                    Map<String, Integer> levels) {
        if (node == null || unlocked == null) {
            return false;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null || canonical.isAutoUnlocked()
                || (canonical.isApex() && countApexUnlocks(unlocked) > 0)) {
            return false;
        }
        int current = getLevel(canonical, unlocked, levels);
        if (canonical.isMultiLevel() ? current >= canonical.getMaxLevel()
                : isUnlocked(canonical, unlocked, levels)) {
            return false;
        }
        return isParentUnlocked(canonical, unlocked, levels)
                && availablePoints >= getCost(canonical, unlocked, levels);
    }

    public static boolean canUnlock(String id, Set<String> unlocked, int availablePoints) {
        return canUnlock(SkillNode.canonicalNode(id), unlocked, availablePoints);
    }

    /** Retained for older callers; the tier supplies only Telekinesis level data. */
    public static boolean canUnlock(SkillNode node, Set<String> unlocked, int availablePoints,
                                    int telekinesisTier) {
        Map<String, Integer> levels = new HashMap<>();
        if (telekinesisTier > 0) {
            levels.put(SkillNode.TELEKINESIS.getId(), Math.min(2, telekinesisTier));
        }
        return canUnlock(node, unlocked, availablePoints, levels);
    }

    public static int getCost(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return 0;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null) {
            return 0;
        }
        if (!canonical.isMultiLevel()) {
            return canonical.getCost();
        }
        int current = data.getSkillLevel(canonical.getId());
        return current >= canonical.getMaxLevel() ? 0 : canonical.getLevelCost(current + 1);
    }

    public static int getCost(SkillNode node, Set<String> unlocked,
                              Map<String, Integer> levels) {
        if (node == null) {
            return 0;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null) {
            return 0;
        }
        if (!canonical.isMultiLevel()) {
            return canonical.getCost();
        }
        int current = getLevel(canonical, unlocked, levels);
        return current >= canonical.getMaxLevel() ? 0 : canonical.getLevelCost(current + 1);
    }

    public static int getNextLevel(SkillNode node, SkillData data) {
        if (node == null || data == null) {
            return 0;
        }
        SkillNode canonical = canonical(node);
        if (canonical == null || !canonical.isMultiLevel()) {
            return canonical == null ? 0 : 1;
        }
        return Math.min(canonical.getMaxLevel(), data.getSkillLevel(canonical.getId()) + 1);
    }

    /** Counts distinct Apex nodes in a snapshot, rejecting malformed multi-attunement saves. */
    public static int countApexUnlocks(Iterable<String> unlocked) {
        if (unlocked == null) {
            return 0;
        }
        int count = 0;
        for (String id : unlocked) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isApex()) {
                count++;
            }
        }
        return count;
    }

    private static SkillNode canonical(SkillNode node) {
        return node == null ? null : SkillNode.canonicalNode(node.getId());
    }

    private static boolean isParentUnlocked(SkillNode node, SkillData data) {
        SkillNode parent = node.getParent();
        if (parent == null) {
            return true;
        }
        return data.getSkillLevel(parent.getId()) >= node.getRequiredParentLevel();
    }

    private static boolean isParentUnlocked(SkillNode node, Set<String> unlocked,
                                            Map<String, Integer> levels) {
        SkillNode parent = node.getParent();
        if (parent == null) {
            return true;
        }
        return getLevel(parent, unlocked, levels) >= node.getRequiredParentLevel();
    }
}
