package magiciancraft.skills;

import magiciancraft.combo.ApexComboKeybinds;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared, stable ability identifiers used by both radial wheels and keybinds. */
public enum RadialAbility {
    TITAN_SLAM("titan_slam", MagicStance.MINING, "mining_titan_slam", 0),
    TELEKINETIC_QUARRY("telekinetic_quarry", MagicStance.MINING, "mining_telekinesis", 1),
    RAPID_FISTS("rapid_fists", MagicStance.MINING, "mining_rapid_fists", 0),
    LEVITATION("levitation", MagicStance.COMBAT, "combat_levitation_1", 0),
    SLAM("slam", MagicStance.COMBAT, "combat_slam_1", 0),
    INCINERATION("incineration", MagicStance.COMBAT, "combat_incineration_1", 0),
    MANA_BLADE("mana_blade", MagicStance.COMBAT, "combat_mana_blade", 0),
    FROST_NOVA("frost_nova", MagicStance.COMBAT, "combat_frost_nova", 0),
    TELEKINETIC_ARSENAL("telekinetic_arsenal", MagicStance.COMBAT, "mining_telekinesis", 2),
    DASH("dash", MagicStance.COMBAT, "char_dash", 0),
    DOUBLE_JUMP("double_jump", MagicStance.COMBAT, "char_double_jump", 0),
    FLIGHT("flight", MagicStance.COMBAT, "char_flight", 0),
    EARTH_RUPTURE("earth_rupture", MagicStance.COMBAT, "char_earth_rupture", 0),
    MEGALITH("megalith", MagicStance.COMBAT, "mining_megalith", 2),
    /** Mana-channel abilities are intentionally usable from either stance. */
    MEDITATION("meditation", MagicStance.MINING, "mana_meditation", 0),
    LIGHT_ORB("light_orb", MagicStance.MINING, "mana_light_orb", 0);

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
        return data != null && isUnlocked(data.getUnlockedSkills(), data.getTelekinesisTier(),
                data.getSkillLevels());
    }

    /** Client snapshot variant; the server still checks again before casting. */
    public boolean isUnlocked(Set<String> unlocked, int telekinesisTier) {
        Map<String, Integer> levels = new java.util.HashMap<>();
        if (telekinesisTier > 0) {
            levels.put(SkillNode.TELEKINESIS.getId(), telekinesisTier);
        }
        return isUnlocked(unlocked, telekinesisTier, levels);
    }

    /** Client snapshot variant with consolidated-node levels. */
    public boolean isUnlocked(Set<String> unlocked, int telekinesisTier,
                              Map<String, Integer> levels) {
        if (unlocked == null) {
            return false;
        }
        if (this == MEGALITH) {
            return SkillTree.isUnlocked(SkillNode.MINING_MEGALITH, unlocked, levels)
                    && SkillTree.getLevel(SkillNode.TELEKINESIS, unlocked, levels)
                    >= requiredTelekinesisTier;
        }
        if ("mining_telekinesis".equals(nodeId)) {
            return SkillTree.getLevel(SkillNode.TELEKINESIS, unlocked, levels)
                    >= requiredTelekinesisTier;
        }
        SkillNode node = SkillNode.canonicalNode(nodeId);
        return node != null && SkillTree.isUnlocked(node, unlocked, levels);
    }

    public boolean isStanceIndependent() {
        return this == MEDITATION || this == LIGHT_ORB;
    }

    public boolean isValidForStance(MagicStance stance) {
        return isStanceIndependent() || this.stance == stance;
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
            if (ability.isValidForStance(stance)) {
                result.add(ability);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Non-conflicting fallback keys for the two new Combat spells. */
    public static Map<String, Integer> defaultKeybinds() {
        // J and K for the spells; Z belongs only to the dedicated Apex control.
        return Map.of(MANA_BLADE.getId(), 74, FROST_NOVA.getId(), 75,
                ApexComboKeybinds.ID, ApexComboKeybinds.DEFAULT_KEY_CODE);
    }

    /** Useful initial bindings; locked entries are hidden until unlocked. */
    public static List<String> defaultWheel(MagicStance stance) {
        List<String> wheel = new ArrayList<>(Collections.nCopies(WHEEL_SLOTS, ""));
        if (stance == MagicStance.MINING) {
            wheel.set(0, TITAN_SLAM.id);
            wheel.set(1, TELEKINETIC_QUARRY.id);
            wheel.set(2, RAPID_FISTS.id);
            wheel.set(3, MEDITATION.id);
            wheel.set(4, LIGHT_ORB.id);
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
