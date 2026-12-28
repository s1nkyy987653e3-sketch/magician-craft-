package magiciancraft.skills;

import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Static definition of a skill node. Coordinates are virtual tree pixels on a
 * uniform 22-pixel grid, relative to the root at {@code (0, 0)}.
 */
public enum SkillNode {
    ROOT("root", null, SkillCategory.CORE, 0, 0, 0xFFD700, 0, true, Effect.NONE),

    MANA_ROOT("mana_root", "root", SkillCategory.MANA, 0, -66, 0xFF8C00, 0, false, Effect.NONE),
    MANA_MAX_1("mana_max_1", "mana_root", SkillCategory.MANA, -22, -88, 0x2E7D32, 1, false, Effect.MANA_MAX),
    MANA_MAX_2("mana_max_2", "mana_max_1", SkillCategory.MANA, -22, -110, 0x2E7D32, 2, false, Effect.MANA_MAX),
    MANA_MAX_3("mana_max_3", "mana_max_2", SkillCategory.MANA, -22, -132, 0x2E7D32, 3, false, Effect.MANA_MAX),
    MANA_MAX_4("mana_max_4", "mana_max_3", SkillCategory.MANA, -22, -154, 0x2E7D32, 4, false, Effect.MANA_MAX),
    MANA_MAX_5("mana_max_5", "mana_max_4", SkillCategory.MANA, -22, -176, 0x2E7D32, 5, false, Effect.MANA_MAX),
    MANA_REGEN_1("mana_regen_1", "mana_root", SkillCategory.MANA, 22, -88, 0x00838F, 1, false, Effect.MANA_REGEN),
    MANA_REGEN_2("mana_regen_2", "mana_regen_1", SkillCategory.MANA, 22, -110, 0x00838F, 2, false, Effect.MANA_REGEN),
    MANA_REGEN_3("mana_regen_3", "mana_regen_2", SkillCategory.MANA, 22, -132, 0x00838F, 3, false, Effect.MANA_REGEN),
    MANA_REGEN_4("mana_regen_4", "mana_regen_3", SkillCategory.MANA, 22, -154, 0x00838F, 4, false, Effect.MANA_REGEN),
    MANA_REGEN_5("mana_regen_5", "mana_regen_4", SkillCategory.MANA, 22, -176, 0x00838F, 5, false, Effect.MANA_REGEN),

    CHAR_ROOT("char_root", "root", SkillCategory.CHARACTER, 0, 66, 0xFF8C00, 0, false, Effect.NONE),
    CHAR_SPEED_1("char_speed_1", "char_root", SkillCategory.CHARACTER, -22, 88, 0x8E24AA, 1, false, Effect.MOVEMENT_SPEED),
    CHAR_SPEED_2("char_speed_2", "char_speed_1", SkillCategory.CHARACTER, -22, 110, 0x8E24AA, 2, false, Effect.MOVEMENT_SPEED),
    CHAR_SPEED_3("char_speed_3", "char_speed_2", SkillCategory.CHARACTER, -22, 132, 0x8E24AA, 3, false, Effect.MOVEMENT_SPEED),
    CHAR_JUMP_1("char_jump_1", "char_root", SkillCategory.CHARACTER, 0, 88, 0x424242, 1, false, Effect.JUMP_BOOST),
    CHAR_JUMP_2("char_jump_2", "char_jump_1", SkillCategory.CHARACTER, 0, 110, 0x424242, 2, false, Effect.JUMP_BOOST),
    CHAR_JUMP_3("char_jump_3", "char_jump_2", SkillCategory.CHARACTER, 0, 132, 0x424242, 3, false, Effect.JUMP_BOOST),
    CHAR_PERKS_1("char_perks_1", "char_root", SkillCategory.CHARACTER, 22, 88, 0xFFF176, 1, false, Effect.CHARACTER_PERK),
    CHAR_PERKS_2("char_perks_2", "char_perks_1", SkillCategory.CHARACTER, 22, 110, 0xFFF176, 2, false, Effect.CHARACTER_PERK),
    CHAR_PERKS_3("char_perks_3", "char_perks_2", SkillCategory.CHARACTER, 22, 132, 0xFFF176, 3, false, Effect.CHARACTER_PERK),

    COMBAT_ROOT("combat_root", "root", SkillCategory.COMBAT, -66, 0, 0xFF8C00, 0, false, Effect.NONE),
    // Four rows (chains) by four columns (tiers), all on the same 22px grid.
    COMBAT_FIST_1("combat_fist_1", "combat_root", SkillCategory.COMBAT, -88, -33, 0xC62828, 1, false, Effect.FIST_AND_ATTACK_DAMAGE),
    COMBAT_FIST_2("combat_fist_2", "combat_fist_1", SkillCategory.COMBAT, -110, -33, 0xC62828, 2, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_3("combat_fist_3", "combat_fist_2", SkillCategory.COMBAT, -132, -33, 0xC62828, 3, false, Effect.FIST_DAMAGE),
    COMBAT_FIST_4("combat_fist_4", "combat_fist_3", SkillCategory.COMBAT, -154, -33, 0xC62828, 4, false, Effect.FIST_DAMAGE),
    COMBAT_LEVITATION_1("combat_levitation_1", "combat_root", SkillCategory.COMBAT, -88, -11, 0x7CB342, 1, false, Effect.LEVITATION),
    COMBAT_LEVITATION_2("combat_levitation_2", "combat_levitation_1", SkillCategory.COMBAT, -110, -11, 0x7CB342, 2, false, Effect.LEVITATION),
    COMBAT_LEVITATION_3("combat_levitation_3", "combat_levitation_2", SkillCategory.COMBAT, -132, -11, 0x7CB342, 3, false, Effect.LEVITATION),
    COMBAT_LEVITATION_4("combat_levitation_4", "combat_levitation_3", SkillCategory.COMBAT, -154, -11, 0x7CB342, 4, false, Effect.LEVITATION),
    COMBAT_SLAM_1("combat_slam_1", "combat_root", SkillCategory.COMBAT, -88, 11, 0x4FC3F7, 1, false, Effect.SLAM),
    COMBAT_SLAM_2("combat_slam_2", "combat_slam_1", SkillCategory.COMBAT, -110, 11, 0x4FC3F7, 2, false, Effect.SLAM),
    COMBAT_SLAM_3("combat_slam_3", "combat_slam_2", SkillCategory.COMBAT, -132, 11, 0x4FC3F7, 3, false, Effect.SLAM),
    COMBAT_SLAM_4("combat_slam_4", "combat_slam_3", SkillCategory.COMBAT, -154, 11, 0x4FC3F7, 4, false, Effect.SLAM),
    COMBAT_INCINERATION_1("combat_incineration_1", "combat_root", SkillCategory.COMBAT, -88, 33, 0x795548, 1, false, Effect.INCINERATION),
    COMBAT_INCINERATION_2("combat_incineration_2", "combat_incineration_1", SkillCategory.COMBAT, -110, 33, 0x795548, 2, false, Effect.INCINERATION),
    COMBAT_INCINERATION_3("combat_incineration_3", "combat_incineration_2", SkillCategory.COMBAT, -132, 33, 0x795548, 3, false, Effect.INCINERATION),
    COMBAT_INCINERATION_4("combat_incineration_4", "combat_incineration_3", SkillCategory.COMBAT, -154, 33, 0x795548, 5, false, Effect.INCINERATION),

    MINING_ROOT("mining_root", "root", SkillCategory.MINING, 66, 0, 0xFF8C00, 0, false, Effect.NONE),
    MINING_SPEED_1("mining_speed_1", "mining_root", SkillCategory.MINING, 88, -22, 0x9FA8DA, 1, false, Effect.MINING_SPEED),
    MINING_SPEED_2("mining_speed_2", "mining_speed_1", SkillCategory.MINING, 110, -22, 0x9FA8DA, 2, false, Effect.MINING_SPEED),
    MINING_SPEED_3("mining_speed_3", "mining_speed_2", SkillCategory.MINING, 132, -22, 0x9FA8DA, 3, false, Effect.MINING_SPEED),
    MINING_SPEED_4("mining_speed_4", "mining_speed_3", SkillCategory.MINING, 154, -22, 0x9FA8DA, 4, false, Effect.MINING_SPEED),
    MINING_ABILITIES_1("mining_abilities_1", "mining_root", SkillCategory.MINING, 88, 0, 0x00838F, 1, false, Effect.MINING_TITAN_SLAM),
    MINING_ABILITIES_2("mining_abilities_2", "mining_abilities_1", SkillCategory.MINING, 110, 0, 0x00838F, 2, false, Effect.MINING_TELEKINESIS),
    MINING_ABILITIES_3("mining_abilities_3", "mining_abilities_2", SkillCategory.MINING, 132, 0, 0x00838F, 4, false, Effect.MINING_RAPID_FISTS),
    MINING_HARDNESS_1("mining_hardness_1", "mining_root", SkillCategory.MINING, 88, 22, 0xD7CCC8, 1, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_2("mining_hardness_2", "mining_hardness_1", SkillCategory.MINING, 110, 22, 0xD7CCC8, 2, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_3("mining_hardness_3", "mining_hardness_2", SkillCategory.MINING, 132, 22, 0xD7CCC8, 3, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_4("mining_hardness_4", "mining_hardness_3", SkillCategory.MINING, 154, 22, 0xD7CCC8, 5, false, Effect.BARE_HAND_MINING);

    /* Source-compatible aliases for code compiled against the previous tree. */
    @Deprecated public static final SkillNode CHAR_SPEED = CHAR_SPEED_1;
    @Deprecated public static final SkillNode CHAR_JUMP = CHAR_JUMP_1;
    @Deprecated public static final SkillNode CHAR_ABILITIES_1 = CHAR_PERKS_1;
    @Deprecated public static final SkillNode COMBAT_DAMAGE = COMBAT_FIST_1;
    @Deprecated public static final SkillNode COMBAT_ABILITIES_1 = COMBAT_ROOT;
    @Deprecated public static final SkillNode COMBAT_FIST_5 = COMBAT_FIST_4;
    @Deprecated public static final SkillNode COMBAT_LEVITATION_5 = COMBAT_LEVITATION_4;
    @Deprecated public static final SkillNode COMBAT_SLAM_5 = COMBAT_SLAM_4;
    @Deprecated public static final SkillNode COMBAT_INCINERATION_5 = COMBAT_INCINERATION_4;
    @Deprecated public static final SkillNode MINING_SPEED = MINING_SPEED_1;

    /** Effects which need a server-side implementation. Other effects are intentional stubs. */
    public enum Effect {
        NONE,
        MANA_MAX,
        MANA_REGEN,
        MOVEMENT_SPEED,
        JUMP_BOOST,
        CHARACTER_PERK,
        ATTACK_DAMAGE,
        FIST_DAMAGE,
        FIST_AND_ATTACK_DAMAGE,
        LEVITATION,
        SLAM,
        INCINERATION,
        MINING_SPEED,
        MINING_TITAN_SLAM,
        MINING_TELEKINESIS,
        MINING_RAPID_FISTS,
        MINING_TELEKINETIC_ARSENAL,
        BARE_HAND_MINING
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
        alias(byId, "char_speed", CHAR_SPEED_1);
        alias(byId, "char_jump", CHAR_JUMP_1);
        alias(byId, "char_abilities_1", CHAR_PERKS_1);
        alias(byId, "combat_damage", COMBAT_FIST_1);
        alias(byId, "combat_abilities_1", COMBAT_ROOT);
        alias(byId, "combat_fist_5", COMBAT_FIST_4);
        alias(byId, "combat_levitation_5", COMBAT_LEVITATION_4);
        alias(byId, "combat_slam_5", COMBAT_SLAM_4);
        alias(byId, "combat_incineration_5", COMBAT_INCINERATION_4);
        alias(byId, "mining_speed", MINING_SPEED_1);
        // Saves from the split-node implementation migrate to the unified node.
        alias(byId, "mining_abilities_4", MINING_ABILITIES_2);
        BY_ID = Collections.unmodifiableMap(byId);
        ALL = List.of(values());
    }

    private static void alias(Map<String, SkillNode> byId, String oldId, SkillNode target) {
        byId.put(oldId, target);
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

    /** Legacy grid-named accessor; the value is a virtual tree pixel. */
    public int getGridX() {
        return gridX;
    }

    /** Legacy grid-named accessor; the value is a virtual tree pixel. */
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

    /** Cost of the next purchase for a node with sequential upgrade tiers. */
    public int getCost(int currentTier) {
        if (this == MINING_ABILITIES_2) {
            return currentTier <= 0 ? 2 : 10;
        }
        return cost;
    }

    /** Returns the numeric upgrade tier, or zero for a non-tier node. */
    public int getTier() {
        if (this == MINING_ABILITIES_2) {
            return 1;
        }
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
                case FIST_DAMAGE, FIST_AND_ATTACK_DAMAGE -> "F";
                case LEVITATION -> "L";
                case SLAM -> "S";
                case INCINERATION -> "I";
                case MINING_SPEED -> "S";
                case MINING_TITAN_SLAM -> "T";
                case MINING_TELEKINESIS -> "Q";
                case MINING_RAPID_FISTS -> "R";
                case MINING_TELEKINETIC_ARSENAL -> "A";
                case BARE_HAND_MINING -> "H";
                case JUMP_BOOST -> "J";
                case CHARACTER_PERK -> "P";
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

    /** Returns the canonical ID used in saves and network snapshots. */
    public static String canonicalId(String id) {
        SkillNode node = byId(id);
        return node == null ? null : node.getId();
    }

    public static List<SkillNode> all() {
        return ALL;
    }
}
