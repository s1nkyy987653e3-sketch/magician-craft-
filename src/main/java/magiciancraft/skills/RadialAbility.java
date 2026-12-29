package magiciancraft.skills;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Shared, stable ability identifiers used by both radial wheels and keybinds. */
public enum RadialAbility {
    TITAN_SLAM("titan_slam", MagicStance.MINING, "mining_titan_slam", 0),
    TELEKINETIC_QUARRY("telekinetic_quarry", MagicStance.MINING, "mining_quarry", 1),
    RAPID_FISTS("rapid_fists", MagicStance.MINING, "mining_rapid_fists", 0),
    LEVITATION("levitation", MagicStance.COMBAT, "combat_levitation_1", 0),
    SLAM("slam", MagicStance.COMBAT, "combat_slam_1", 0),
    INCINERATION("incineration", MagicStance.COMBAT, "combat_incineration_1", 0),
    TELEKINETIC_ARSENAL("telekinetic_arsenal", MagicStance.COMBAT, "mining_arsenal", 2),
    DASH("dash", MagicStance.COMBAT, "char_dash", 0),
    DOUBLE_JUMP("double_jump", MagicStance.COMBAT, "char_double_jump", 0),
    FLIGHT("flight", MagicStance.COMBAT, "char_flight", 0),
    MEGALITH("megalith", MagicStance.COMBAT, "mining_megalith", 3);

    public static final int WHEEL_SLOTS = 8;

    private final String id;
    private final MagicStance stance;
    private final String nodeId;
    private final int requiredTelekinesisTier;

    RadialAbility(String id, MagicStance stance, String nodeId, int requiredTelekinesisTier) {
        this.id = id;
        this.stance = stance;
        this.nodeId = nodeId;
        this.requiredTelekinesisTier = requiredTelekinesisTier;
    }

    public String getId() {
        return id;
    }

    public MagicStance getStance() {
        return stance;
    }

    public String getNodeId() {
        return nodeId;
    }

    public int getRequiredTelekinesisTier() {
        return requiredTelekinesisTier;
    }

    public String getTitleKey() {
        return "ability.magiciancraft." + id;
    }

    public String getShortTitleKey() {
        return "ability.magiciancraft." + id + ".short";
    }

    /** Checks unlocks using the server capability snapshot. */
    public boolean isUnlocked(SkillData data) {
        return data != null && isUnlocked(data.getUnlockedSkills(), data.getTelekinesisTier());
    }

    /** Client snapshot variant; the server still checks again before casting. */
    public boolean isUnlocked(Set<String> unlocked, int telekinesisTier) {
        if (unlocked == null) {
            return false;
        }
        // Accept legacy aliases in set-based snapshots too. The explicit node
        // and its parent chain, rather than a duplicated tier value, decide
        // whether this ability is available.
        for (String id : unlocked) {
            if (nodeId.equals(SkillNode.canonicalId(id))) {
                return true;
            }
        }
        return false;
    }

    public boolean isValidForStance(MagicStance stance) {
        return this.stance == stance;
    }

    public static RadialAbility byId(String id) {
        if (id != null) {
            for (RadialAbility ability : values()) {
                if (ability.id.equals(id)) {
                    return ability;
                }
            }
        }
        return null;
    }

    public static List<RadialAbility> forStance(MagicStance stance) {
        if (stance == null) {
            return List.of();
        }
        List<RadialAbility> result = new ArrayList<>();
        for (RadialAbility ability : values()) {
            if (ability.stance == stance) {
                result.add(ability);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Useful initial bindings; locked entries are hidden until unlocked. */
    public static List<String> defaultWheel(MagicStance stance) {
        List<String> wheel = new ArrayList<>(Collections.nCopies(WHEEL_SLOTS, ""));
        if (stance == MagicStance.MINING) {
            wheel.set(0, TITAN_SLAM.id);
            wheel.set(1, TELEKINETIC_QUARRY.id);
            wheel.set(2, RAPID_FISTS.id);
        } else if (stance == MagicStance.COMBAT) {
            wheel.set(0, LEVITATION.id);
            wheel.set(1, SLAM.id);
            wheel.set(2, INCINERATION.id);
            wheel.set(3, TELEKINETIC_ARSENAL.id);
            wheel.set(4, DASH.id);
            wheel.set(5, DOUBLE_JUMP.id);
            wheel.set(6, FLIGHT.id);
            wheel.set(7, MEGALITH.id);
        }
        return wheel;
    }
}
