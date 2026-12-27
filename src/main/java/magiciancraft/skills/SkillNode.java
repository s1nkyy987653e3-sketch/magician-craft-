package magiciancraft.skills;

import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Static definition of a skill node. Coordinates are virtual tree pixels
 * relative to the root, matching the skill-tree sketch rather than grid cells.
 */
public enum SkillNode {
    ROOT("root", null, SkillCategory.CORE, 0, 0, 0xFFD700, 0, true, Effect.NONE),

    MANA_ROOT("mana_root", "root", SkillCategory.MANA, 80, -40, 0xFF8C00, 0, false, Effect.NONE),
    MANA_MAX_1("mana_max_1", "mana_root", SkillCategory.MANA, 70, -85, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_MAX_2("mana_max_2", "mana_max_1", SkillCategory.MANA, 60, -125, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_MAX_3("mana_max_3", "mana_max_2", SkillCategory.MANA, 55, -170, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_MAX_4("mana_max_4", "mana_max_3", SkillCategory.MANA, 45, -210, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_MAX_5("mana_max_5", "mana_max_4", SkillCategory.MANA, 55, -255, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_REGEN_1("mana_regen_1", "mana_root", SkillCategory.MANA, 120, -65, 0x00838F, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_2("mana_regen_2", "mana_regen_1", SkillCategory.MANA, 145, -95, 0x00838F, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_3("mana_regen_3", "mana_regen_2", SkillCategory.MANA, 160, -140, 0x00838F, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_4("mana_regen_4", "mana_regen_3", SkillCategory.MANA, 185, -180, 0x00838F, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_5("mana_regen_5", "mana_regen_4", SkillCategory.MANA, 205, -220, 0x00838F, 1, false, Effect.MANA_REGEN),

    CHAR_ROOT("char_root", "root", SkillCategory.CHARACTER, -15, 70, 0xFF8C00, 0, false, Effect.NONE),
    CHAR_SPEED("char_speed", "char_root", SkillCategory.CHARACTER, -45, 105, 0x8E24AA, 1, false, Effect.MOVEMENT_SPEED),
    CHAR_JUMP("char_jump", "char_root", SkillCategory.CHARACTER, -15, 125, 0x424242, 1, false, Effect.NONE),
    CHAR_ABILITIES_1("char_abilities_1", "char_root", SkillCategory.CHARACTER, 20, 100, 0xFFF176, 1, false, Effect.NONE),

    COMBAT_ROOT("combat_root", "root", SkillCategory.COMBAT, -80, 5, 0xFF8C00, 0, false, Effect.NONE),
    // The sketch specifies the four ability chains, not these two existing
    // prerequisites. Keep them on a short rail above the combat hub so saved
    // skills and their progression are not discarded.
    COMBAT_DAMAGE("combat_damage", "combat_root", SkillCategory.COMBAT, -80, -75, 0xC62828, 1, false, Effect.ATTACK_DAMAGE),
    COMBAT_ABILITIES_1("combat_abilities_1", "combat_root", SkillCategory.COMBAT, -80, -40, 0xFF8C00, 1, false, Effect.NONE),

    COMBAT_FIST_1("combat_fist_1", "combat_damage", SkillCategory.COMBAT, -120, -25, 0xC62828, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_2("combat_fist_2", "combat_fist_1", SkillCategory.COMBAT, -145, -55, 0xC62828, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_3("combat_fist_3", "combat_fist_2", SkillCategory.COMBAT, -165, -85, 0xC62828, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_4("combat_fist_4", "combat_fist_3", SkillCategory.COMBAT, -200, -100, 0xC62828, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_5("combat_fist_5", "combat_fist_4", SkillCategory.COMBAT, -210, -140, 0xC62828, 1, false, Effect.FIST_DAMAGE),

    COMBAT_LEVITATION_1("combat_levitation_1", "combat_abilities_1", SkillCategory.COMBAT, -130, -10, 0x7CB342, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_2("combat_levitation_2", "combat_levitation_1", SkillCategory.COMBAT, -170, -10, 0x7CB342, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_3("combat_levitation_3", "combat_levitation_2", SkillCategory.COMBAT, -205, -25, 0x7CB342, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_4("combat_levitation_4", "combat_levitation_3", SkillCategory.COMBAT, -240, -35, 0x7CB342, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_5("combat_levitation_5", "combat_levitation_4", SkillCategory.COMBAT, -270, -45, 0x7CB342, 1, false, Effect.LEVITATION),

    COMBAT_SLAM_1("combat_slam_1", "combat_abilities_1", SkillCategory.COMBAT, -115, 35, 0x4FC3F7, 1, false, Effect.SLAM),
    COMBAT_SLAM_2("combat_slam_2", "combat_slam_1", SkillCategory.COMBAT, -145, 70, 0x4FC3F7, 1, false, Effect.SLAM),
    COMBAT_SLAM_3("combat_slam_3", "combat_slam_2", SkillCategory.COMBAT, -175, 100, 0x4FC3F7, 1, false, Effect.SLAM),
    COMBAT_SLAM_4("combat_slam_4", "combat_slam_3", SkillCategory.COMBAT, -195, 140, 0x4FC3F7, 1, false, Effect.SLAM),
    COMBAT_SLAM_5("combat_slam_5", "combat_slam_4", SkillCategory.COMBAT, -210, 175, 0x4FC3F7, 1, false, Effect.SLAM),

    COMBAT_INCINERATION_1("combat_incineration_1", "combat_abilities_1", SkillCategory.COMBAT, -95, 50, 0x795548, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_2("combat_incineration_2", "combat_incineration_1", SkillCategory.COMBAT, -100, 95, 0x795548, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_3("combat_incineration_3", "combat_incineration_2", SkillCategory.COMBAT, -110, 140, 0x795548, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_4("combat_incineration_4", "combat_incineration_3", SkillCategory.COMBAT, -125, 180, 0x795548, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_5("combat_incineration_5", "combat_incineration_4", SkillCategory.COMBAT, -130, 225, 0x795548, 1, false, Effect.INCINERATION),

    MINING_ROOT("mining_root", "root", SkillCategory.MINING, 100, 10, 0xFF8C00, 0, false, Effect.NONE),
    // Only three mining nodes exist. Fill the upper offshoot in declaration
    // order and leave the unspecified lower positions empty rather than
    // inventing new skill IDs or effects.
    MINING_SPEED("mining_speed", "mining_root", SkillCategory.MINING, 130, -5, 0x9FA8DA, 1, false, Effect.MINING_SPEED),
    MINING_ABILITIES_1("mining_abilities_1", "mining_root", SkillCategory.MINING, 155, -20, 0x9FA8DA, 1, false, Effect.NONE),
    MINING_HARDNESS_1("mining_hardness_1", "mining_root", SkillCategory.MINING, 180, -20, 0x9FA8DA, 1, false, Effect.NONE);

    /** Effects which need a server-side implementation. Other effects are intentional stubs. */
    public enum Effect {
        NONE,
        MANA_MAX,
        MANA_REGEN,
        MOVEMENT_SPEED,
        ATTACK_DAMAGE,
        FIST_DAMAGE,
        LEVITATION,
        SLAM,
        INCINERATION,
        MINING_SPEED
    }

    private static final Map<String, SkillNode> BY_ID;
    private static final List<SkillNode> ALL;

    static {
        Map<String, SkillNode> byId = new HashMap<>();
        for (SkillNode node : values()) {
            if (byId.put(node.id, node) != null) {
                throw new IllegalStateException("Duplicate skill id: " + node.id);
            }
        }
        BY_ID = Collections.unmodifiableMap(byId);
        ALL = List.of(values());
    }

    private final String id;
    private final String parentId;
    private final SkillCategory category;
    private final int gridX;
    private final int gridY;
    private final int color;
    private final int cost;
    private final boolean autoUnlocked;
    private final Effect effect;

    SkillNode(String id, String parentId, SkillCategory category, int gridX, int gridY,
              int color, int cost, boolean autoUnlocked, Effect effect) {
        this.id = id;
        this.parentId = parentId;
        this.category = category;
        this.gridX = gridX;
        this.gridY = gridY;
        this.color = color;
        this.cost = cost;
        this.autoUnlocked = autoUnlocked;
        this.effect = effect;
    }

    public String getId() {
        return id;
    }

    public String getParentId() {
        return parentId;
    }

    public SkillNode getParent() {
        return parentId == null ? null : byId(parentId);
    }

    public SkillCategory getCategory() {
        return category;
    }

    /** Legacy grid-named accessor; the value is now a virtual tree pixel. */
    public int getGridX() {
        return gridX;
    }

    /** Legacy grid-named accessor; the value is now a virtual tree pixel. */
    public int getGridY() {
        return gridY;
    }

    public int getX() {
        return gridX;
    }

    public int getY() {
        return gridY;
    }

    /** RGB colour used by the client renderer. */
    public int getColor() {
        return color;
    }

    public int getCost() {
        return cost;
    }

    /** Returns the numeric upgrade tier, or zero for a non-tier node. */
    public int getTier() {
        String[] parts = id.split("_");
        if (parts.length == 0) {
            return 0;
        }
        String last = parts[parts.length - 1];
        if (!last.matches("[1-5]")) {
            return 0;
        }
        return Integer.parseInt(last);
    }

    public boolean isAutoUnlocked() {
        return autoUnlocked;
    }

    public Effect getEffect() {
        return effect;
    }

    public Component getTitle() {
        return Component.translatable("skill.magiciancraft." + id + ".title");
    }

    public Component getDescription() {
        return Component.translatable("skill.magiciancraft." + id + ".description");
    }

    /** Short glyph drawn inside the square node button. */
    public String getGlyph() {
        if (this == ROOT) {
            return "R";
        }
        if ("root".equals(parentId)) {
            return switch (category) {
                case MANA -> "M";
                case CHARACTER -> "C";
                case COMBAT -> "X";
                case MINING -> "D";
                case CORE -> "*";
            };
        }
        if (getTier() > 0) {
            return switch (effect) {
                case MANA_MAX -> "M";
                case MANA_REGEN -> "R";
                case FIST_DAMAGE -> "F";
                case LEVITATION -> "L";
                case SLAM -> "S";
                case INCINERATION -> "I";
                default -> branchGlyph();
            };
        }
        return branchGlyph();
    }

    private String branchGlyph() {
        String[] parts = id.split("_");
        return parts.length > 1 ? parts[1].substring(0, 1).toUpperCase(Locale.ROOT) : "?";
    }

    public static SkillNode byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static List<SkillNode> all() {
        return ALL;
    }
}
