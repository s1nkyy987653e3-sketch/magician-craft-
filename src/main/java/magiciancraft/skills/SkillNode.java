package magiciancraft.skills;

import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Static definition of a skill node. Coordinates are grid coordinates relative
 * to the centre of the skill tree screen, not screen pixels.
 */
public enum SkillNode {
    ROOT("root", null, SkillCategory.CORE, 0, 0, 0xD97925, 0, true, Effect.NONE),

    MANA_ROOT("mana_root", "root", SkillCategory.MANA, 0, -1, 0xE3C34A, 0, false, Effect.NONE),
    MANA_MAX_1("mana_max_1", "mana_root", SkillCategory.MANA, -2, -2, 0x8E3B46, 1, false, Effect.MANA_MAX),
    MANA_MAX_2("mana_max_2", "mana_max_1", SkillCategory.MANA, -3, -3, 0x8E3B46, 1, false, Effect.MANA_MAX),
    MANA_MAX_3("mana_max_3", "mana_max_2", SkillCategory.MANA, -3, -4, 0x8E3B46, 1, false, Effect.MANA_MAX),
    MANA_MAX_4("mana_max_4", "mana_max_3", SkillCategory.MANA, -2, -5, 0x8E3B46, 1, false, Effect.MANA_MAX),
    MANA_MAX_5("mana_max_5", "mana_max_4", SkillCategory.MANA, -1, -6, 0x8E3B46, 1, false, Effect.MANA_MAX),
    MANA_REGEN_1("mana_regen_1", "mana_root", SkillCategory.MANA, 2, -2, 0x8E3B46, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_2("mana_regen_2", "mana_regen_1", SkillCategory.MANA, 3, -3, 0x8E3B46, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_3("mana_regen_3", "mana_regen_2", SkillCategory.MANA, 3, -4, 0x8E3B46, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_4("mana_regen_4", "mana_regen_3", SkillCategory.MANA, 2, -5, 0x8E3B46, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_5("mana_regen_5", "mana_regen_4", SkillCategory.MANA, 1, -6, 0x8E3B46, 1, false, Effect.MANA_REGEN),

    CHAR_ROOT("char_root", "root", SkillCategory.CHARACTER, 0, 2, 0xE3C34A, 0, false, Effect.NONE),
    CHAR_SPEED("char_speed", "char_root", SkillCategory.CHARACTER, -2, 3, 0x8E3B46, 1, false, Effect.MOVEMENT_SPEED),
    CHAR_JUMP("char_jump", "char_root", SkillCategory.CHARACTER, 0, 4, 0x8E3B46, 1, false, Effect.NONE),
    CHAR_ABILITIES_1("char_abilities_1", "char_root", SkillCategory.CHARACTER, 2, 4, 0x8E3B46, 1, false, Effect.NONE),

    COMBAT_ROOT("combat_root", "root", SkillCategory.COMBAT, -2, 0, 0xE3C34A, 0, false, Effect.NONE),
    COMBAT_DAMAGE("combat_damage", "combat_root", SkillCategory.COMBAT, -3, -1, 0x8E3B46, 1, false, Effect.ATTACK_DAMAGE),
    COMBAT_ABILITIES_1("combat_abilities_1", "combat_root", SkillCategory.COMBAT, -2, 1, 0x8E3B46, 1, false, Effect.NONE),

    COMBAT_FIST_1("combat_fist_1", "combat_damage", SkillCategory.COMBAT, -3, 1, 0xD95555, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_2("combat_fist_2", "combat_fist_1", SkillCategory.COMBAT, -4, 2, 0xD95555, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_3("combat_fist_3", "combat_fist_2", SkillCategory.COMBAT, -5, 3, 0xD95555, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_4("combat_fist_4", "combat_fist_3", SkillCategory.COMBAT, -6, 4, 0xD95555, 1, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_5("combat_fist_5", "combat_fist_4", SkillCategory.COMBAT, -7, 4, 0xD95555, 1, false, Effect.FIST_DAMAGE),

    COMBAT_LEVITATION_1("combat_levitation_1", "combat_abilities_1", SkillCategory.COMBAT, -3, 0, 0x62B5E5, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_2("combat_levitation_2", "combat_levitation_1", SkillCategory.COMBAT, -4, -1, 0x62B5E5, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_3("combat_levitation_3", "combat_levitation_2", SkillCategory.COMBAT, -5, -2, 0x62B5E5, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_4("combat_levitation_4", "combat_levitation_3", SkillCategory.COMBAT, -6, -2, 0x62B5E5, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_5("combat_levitation_5", "combat_levitation_4", SkillCategory.COMBAT, -7, -3, 0x62B5E5, 1, false, Effect.LEVITATION),

    COMBAT_SLAM_1("combat_slam_1", "combat_abilities_1", SkillCategory.COMBAT, -4, 0, 0xE3C34A, 1, false, Effect.SLAM),
    COMBAT_SLAM_2("combat_slam_2", "combat_slam_1", SkillCategory.COMBAT, -5, -1, 0xE3C34A, 1, false, Effect.SLAM),
    COMBAT_SLAM_3("combat_slam_3", "combat_slam_2", SkillCategory.COMBAT, -6, -1, 0xE3C34A, 1, false, Effect.SLAM),
    COMBAT_SLAM_4("combat_slam_4", "combat_slam_3", SkillCategory.COMBAT, -7, 0, 0xE3C34A, 1, false, Effect.SLAM),
    COMBAT_SLAM_5("combat_slam_5", "combat_slam_4", SkillCategory.COMBAT, -8, 1, 0xE3C34A, 1, false, Effect.SLAM),

    COMBAT_INCINERATION_1("combat_incineration_1", "combat_abilities_1", SkillCategory.COMBAT, -5, 1, 0x9B59B6, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_2("combat_incineration_2", "combat_incineration_1", SkillCategory.COMBAT, -6, 2, 0x9B59B6, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_3("combat_incineration_3", "combat_incineration_2", SkillCategory.COMBAT, -7, 2, 0x9B59B6, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_4("combat_incineration_4", "combat_incineration_3", SkillCategory.COMBAT, -8, 3, 0x9B59B6, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_5("combat_incineration_5", "combat_incineration_4", SkillCategory.COMBAT, -9, 4, 0x9B59B6, 1, false, Effect.INCINERATION),

    MINING_ROOT("mining_root", "root", SkillCategory.MINING, 2, 0, 0xE3C34A, 0, false, Effect.NONE),
    MINING_SPEED("mining_speed", "mining_root", SkillCategory.MINING, 3, -1, 0x8E3B46, 1, false, Effect.MINING_SPEED),
    MINING_ABILITIES_1("mining_abilities_1", "mining_root", SkillCategory.MINING, 3, 1, 0x8E3B46, 1, false, Effect.NONE),
    MINING_HARDNESS_1("mining_hardness_1", "mining_root", SkillCategory.MINING, 4, 2, 0x8E3B46, 1, false, Effect.NONE);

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

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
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
