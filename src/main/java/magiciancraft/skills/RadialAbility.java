package magiciancraft.skills;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Shared, stable ability identifiers used by both radial wheels. */
public enum RadialAbility {
    TITAN_SLAM("titan_slam", MagicStance.MINING, "mining_abilities_1", 0),
    TELEKINETIC_QUARRY("telekinetic_quarry", MagicStance.MINING, "mining_abilities_2", 1),
    RAPID_FISTS("rapid_fists", MagicStance.MINING, "mining_abilities_3", 0),
    LEVITATION("levitation", MagicStance.COMBAT, "combat_levitation_1", 0),
    SLAM("slam", MagicStance.COMBAT, "combat_slam_1", 0),
    INCINERATION("incineration", MagicStance.COMBAT, "combat_incineration_1", 0),
    TELEKINETIC_ARSENAL("telekinetic_arsenal", MagicStance.COMBAT, "mining_abilities_2", 2);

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
        if (unlocked == null || !unlocked.contains(nodeId)) {
            return false;
        }
        return requiredTelekinesisTier <= 0 || telekinesisTier >= requiredTelekinesisTier;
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
        }
        return wheel;
    }
}
