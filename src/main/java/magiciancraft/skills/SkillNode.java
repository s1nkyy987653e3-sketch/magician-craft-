package magiciancraft.skills;

import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stable skill identifiers, prerequisites, costs and tree coordinates.
 *
 * <p>The old explicit Mana Shield and Telekinesis nodes remain as deprecated
 * enum constants for source compatibility with older integrations. They are
 * not part of {@link #all()}: the current tree has one widget per consolidated
 * node and stores its purchased level separately.</p>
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

    /** Legacy explicit shield nodes; migrated to MANA_SHIELD's levels. */
    @Deprecated MANA_SHIELD_1("mana_shield_1", "mana_root", SkillCategory.MANA, 44, -88, 0x00BCD4, 5, false, Effect.MANA_SHIELD),
    @Deprecated MANA_SHIELD_2("mana_shield_2", "mana_shield_1", SkillCategory.MANA, 44, -110, 0x00BCD4, 10, false, Effect.MANA_SHIELD),
    @Deprecated MANA_SHIELD_3("mana_shield_3", "mana_shield_2", SkillCategory.MANA, 44, -132, 0x00BCD4, 15, false, Effect.MANA_SHIELD),
    /** One sequential three-level shield widget: 5 / 10 / 15 points. */
    MANA_SHIELD("mana_shield", "mana_root", SkillCategory.MANA, 44, -88, 0x00BCD4, 5, false, Effect.MANA_SHIELD, 3, 5, 10, 15),

    /** Three purchased Meditation levels share one widget. */
    @Deprecated MANA_MEDITATION_1("mana_meditation_1", "mana_root", SkillCategory.MANA, 66, -88, 0x9C27B0, 1, false, Effect.MANA_MEDITATION),
    @Deprecated MANA_MEDITATION_2("mana_meditation_2", "mana_meditation_1", SkillCategory.MANA, 66, -110, 0x9C27B0, 3, false, Effect.MANA_MEDITATION),
    @Deprecated MANA_MEDITATION_3("mana_meditation_3", "mana_meditation_2", SkillCategory.MANA, 66, -132, 0x9C27B0, 6, false, Effect.MANA_MEDITATION),
    MANA_MEDITATION("mana_meditation", "mana_root", SkillCategory.MANA, 66, -88, 0x9C27B0, 1, false, Effect.MANA_MEDITATION, 3, 1, 3, 6),
    /** Three purchased Light Orb levels share one widget. */
    @Deprecated MANA_LIGHT_ORB_1("mana_light_orb_1", "mana_root", SkillCategory.MANA, 88, -88, 0xFFD54A, 1, false, Effect.MANA_LIGHT_ORB),
    @Deprecated MANA_LIGHT_ORB_2("mana_light_orb_2", "mana_light_orb_1", SkillCategory.MANA, 88, -110, 0xFFD54A, 2, false, Effect.MANA_LIGHT_ORB),
    @Deprecated MANA_LIGHT_ORB_3("mana_light_orb_3", "mana_light_orb_2", SkillCategory.MANA, 88, -132, 0xFFD54A, 3, false, Effect.MANA_LIGHT_ORB),
    MANA_LIGHT_ORB("mana_light_orb", "mana_root", SkillCategory.MANA, 88, -88, 0xFFD54A, 1, false, Effect.MANA_LIGHT_ORB, 3, 1, 2, 3),

    CHAR_ROOT("char_root", "root", SkillCategory.CHARACTER, 0, 66, 0xFF8C00, 0, false, Effect.NONE),
    CHAR_SPEED_1("char_speed_1", "char_root", SkillCategory.CHARACTER, -22, 88, 0x8E24AA, 1, false, Effect.MOVEMENT_SPEED),
    CHAR_SPEED_2("char_speed_2", "char_speed_1", SkillCategory.CHARACTER, -22, 110, 0x8E24AA, 2, false, Effect.MOVEMENT_SPEED),
    CHAR_SPEED_3("char_speed_3", "char_speed_2", SkillCategory.CHARACTER, -22, 132, 0x8E24AA, 3, false, Effect.MOVEMENT_SPEED),
    CHAR_DASH("char_dash", "char_root", SkillCategory.CHARACTER, 22, 88, 0xFFF176, 1, false, Effect.CHAR_DASH),
    /** Independent Character ability; it does not require the Jump/Flight chain. */
    CHAR_EARTH_RUPTURE("char_earth_rupture", "char_root", SkillCategory.CHARACTER, -44, 88, 0x8D6E63, 3, false, Effect.CHAR_EARTH_RUPTURE),
    CHAR_SOFT_LANDING("char_soft_landing", "char_dash", SkillCategory.CHARACTER, 22, 110, 0xFFF176, 2, false, Effect.CHAR_SOFT_LANDING),
    CHAR_DOUBLE_JUMP("char_double_jump", "char_soft_landing", SkillCategory.CHARACTER, 22, 132, 0xFFF176, 3, false, Effect.CHAR_DOUBLE_JUMP),
    CHAR_DOUBLE_JUMP_2("char_double_jump_2", "char_double_jump", SkillCategory.CHARACTER, 22, 154, 0xFFF176, 4, false, Effect.CHAR_DOUBLE_JUMP),
    CHAR_FLIGHT("char_flight", "char_double_jump_2", SkillCategory.CHARACTER, 22, 176, 0xFFF176, 4, false, Effect.CHAR_FLIGHT),

    COMBAT_ROOT("combat_root", "root", SkillCategory.COMBAT, -66, 0, 0xFF8C00, 0, false, Effect.NONE),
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
    /** Directional magic blade and its linked area-control spell. */
    COMBAT_MANA_BLADE("combat_mana_blade", "combat_root", SkillCategory.COMBAT, -88, 55, 0x00BCD4, 2, false, Effect.NONE),
    COMBAT_FROST_NOVA("combat_frost_nova", "combat_mana_blade", SkillCategory.COMBAT, -110, 55, 0x64B5F6, 3, false, Effect.NONE),

    MINING_ROOT("mining_root", "root", SkillCategory.MINING, 66, 0, 0xFF8C00, 0, false, Effect.NONE),
    /** Server-authoritative access to the pylon crafting and activation network. */
    MINING_ARCHITECTURE("mining_architecture", "mining_root", SkillCategory.MINING, 66, 66, 0x5C6BC0, 3, false, Effect.MINING_PYLONS),
    MINING_SPEED_1("mining_speed_1", "mining_root", SkillCategory.MINING, 88, -22, 0x9FA8DA, 1, false, Effect.MINING_SPEED),
    MINING_SPEED_2("mining_speed_2", "mining_speed_1", SkillCategory.MINING, 110, -22, 0x9FA8DA, 2, false, Effect.MINING_SPEED),
    MINING_SPEED_3("mining_speed_3", "mining_speed_2", SkillCategory.MINING, 132, -22, 0x9FA8DA, 3, false, Effect.MINING_SPEED),
    MINING_SPEED_4("mining_speed_4", "mining_speed_3", SkillCategory.MINING, 154, -22, 0x9FA8DA, 4, false, Effect.MINING_SPEED),
    MINING_HARDNESS_1("mining_hardness_1", "mining_root", SkillCategory.MINING, 88, 22, 0xD7CCC8, 1, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_2("mining_hardness_2", "mining_hardness_1", SkillCategory.MINING, 110, 22, 0xD7CCC8, 2, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_3("mining_hardness_3", "mining_hardness_2", SkillCategory.MINING, 132, 22, 0xD7CCC8, 3, false, Effect.BARE_HAND_MINING),
    MINING_HARDNESS_4("mining_hardness_4", "mining_hardness_3", SkillCategory.MINING, 154, 22, 0xD7CCC8, 5, false, Effect.BARE_HAND_MINING),

    /** Brute Force / Slam is independent of the Telekinesis chain. */
    MINING_BRUTE_FORCE("mining_brute_force", "mining_root", SkillCategory.MINING, 66, 44, 0xEF6C00, 1, false, Effect.NONE),
    MINING_TITAN_SLAM("mining_titan_slam", "mining_brute_force", SkillCategory.MINING, 88, 44, 0xEF6C00, 1, false, Effect.MINING_TITAN_SLAM),
    MINING_RAPID_FISTS("mining_rapid_fists", "mining_brute_force", SkillCategory.MINING, 110, 44, 0xEF6C00, 4, false, Effect.MINING_RAPID_FISTS),
    MINING_ITEM_MAGNET("mining_item_magnet", "mining_brute_force", SkillCategory.MINING, 132, 44, 0xEF6C00, 2, false, Effect.MINING_ITEM_MAGNET),

    /** Legacy explicit Telekinesis nodes; migrated to TELEKINESIS levels. */
    @Deprecated MINING_QUARRY("mining_quarry", "mining_root", SkillCategory.MINING, 88, 0, 0x00838F, 2, false, Effect.MINING_TELEKINESIS),
    @Deprecated MINING_ARSENAL("mining_arsenal", "mining_quarry", SkillCategory.MINING, 110, 0, 0x00838F, 10, false, Effect.MINING_TELEKINETIC_ARSENAL),
    /** One sequential two-level Telekinesis widget: 2 / 10 points. */
    TELEKINESIS("mining_telekinesis", "mining_root", SkillCategory.MINING, 88, 0, 0x00838F, 2, false, Effect.MINING_TELEKINESIS, 2, 2, 10),
    /** Megalith is separate, but its parent must be Telekinesis level two. */
    @Deprecated MINING_MEGALITH_1("mining_megalith_1", "mining_telekinesis", SkillCategory.MINING, 132, 0, 0xFFB300, 10, false, Effect.MINING_MEGALITH),
    @Deprecated MINING_MEGALITH_2("mining_megalith_2", "mining_megalith_1", SkillCategory.MINING, 154, 0, 0xFFB300, 10, false, Effect.MINING_MEGALITH),
    /** One two-level widget: 3x3 Tier 1 and 5x4 Tier 2. */
    MINING_MEGALITH("mining_megalith", "mining_telekinesis", SkillCategory.MINING, 132, 0, 0xFFB300, 10, false, Effect.MINING_MEGALITH, 2, 10, 10),

    /** Mutually exclusive Apex finishers; their item transaction is server-owned. */
    APEX_WIND_SQUALL("apex_wind_squall", "root", SkillCategory.COMBAT, -66, 198, 0x62E6FF, 0, false, Effect.NONE),
    APEX_WATER_MAELSTROM("apex_water_maelstrom", "root", SkillCategory.COMBAT, 0, 198, 0x4F8CFF, 0, false, Effect.NONE),
    APEX_VOID_COLLAPSE("apex_void_collapse", "root", SkillCategory.COMBAT, 66, 198, 0xB47CFF, 0, false, Effect.NONE);

    /* Source-compatible names for callers of the former tree. */
    @Deprecated public static final SkillNode CHAR_SPEED = CHAR_SPEED_1;
    @Deprecated public static final SkillNode CHAR_JUMP = CHAR_DASH;
    @Deprecated public static final SkillNode CHAR_JUMP_1 = CHAR_DASH;
    @Deprecated public static final SkillNode CHAR_JUMP_2 = CHAR_SOFT_LANDING;
    @Deprecated public static final SkillNode CHAR_JUMP_3 = CHAR_DOUBLE_JUMP;
    @Deprecated public static final SkillNode CHAR_PERKS_1 = CHAR_DASH;
    @Deprecated public static final SkillNode CHAR_PERKS_2 = CHAR_SOFT_LANDING;
    @Deprecated public static final SkillNode CHAR_PERKS_3 = CHAR_DOUBLE_JUMP;
    @Deprecated public static final SkillNode CHAR_ABILITIES_1 = CHAR_DASH;
    @Deprecated public static final SkillNode COMBAT_DAMAGE = COMBAT_FIST_1;
    @Deprecated public static final SkillNode COMBAT_ABILITIES_1 = COMBAT_ROOT;
    @Deprecated public static final SkillNode COMBAT_FIST_5 = COMBAT_FIST_4;
    @Deprecated public static final SkillNode COMBAT_LEVITATION_5 = COMBAT_LEVITATION_4;
    @Deprecated public static final SkillNode COMBAT_SLAM_5 = COMBAT_SLAM_4;
    @Deprecated public static final SkillNode COMBAT_INCINERATION_5 = COMBAT_INCINERATION_4;
    @Deprecated public static final SkillNode MINING_SPEED = MINING_SPEED_1;
    @Deprecated public static final SkillNode MINING_ABILITIES_1 = MINING_TITAN_SLAM;
    @Deprecated public static final SkillNode MINING_ABILITIES_2 = MINING_QUARRY;
    @Deprecated public static final SkillNode MINING_ABILITIES_3 = MINING_RAPID_FISTS;
    @Deprecated public static final SkillNode MINING_ABILITIES_4 = MINING_ARSENAL;

    public enum Effect {
        NONE,
        MANA_MAX,
        MANA_REGEN,
        MANA_SHIELD,
        MANA_MEDITATION,
        MANA_LIGHT_ORB,
        MOVEMENT_SPEED,
        @Deprecated JUMP_BOOST,
        @Deprecated CHARACTER_PERK,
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
        MINING_MEGALITH,
        MINING_ITEM_MAGNET,
        MINING_PYLONS,
        CHAR_DASH,
        CHAR_EARTH_RUPTURE,
        CHAR_SOFT_LANDING,
        CHAR_DOUBLE_JUMP,
        CHAR_FLIGHT,
        BARE_HAND_MINING
    }

    private static final Map<String, SkillNode> BY_ID;
    private static final Map<String, SkillNode> CANONICAL_BY_ID;
    private static final List<SkillNode> ALL;

    static {
        Map<String, SkillNode> byId = new HashMap<>();
        for (SkillNode node : values()) {
            if (byId.put(node.id, node) != null) {
                throw new IllegalStateException("Duplicate skill id: " + node.id);
            }
        }
        alias(byId, "mana_hub", MANA_ROOT);
        alias(byId, "mining_hub", MINING_ROOT);
        alias(byId, "character_hub", CHAR_ROOT);
        alias(byId, "combat_hub", COMBAT_ROOT);
        alias(byId, "char_speed", CHAR_SPEED_1);
        alias(byId, "char_jump", CHAR_DASH);
        alias(byId, "char_jump_1", CHAR_DASH);
        alias(byId, "char_jump_2", CHAR_SOFT_LANDING);
        alias(byId, "char_jump_3", CHAR_DOUBLE_JUMP);
        alias(byId, "char_perks", CHAR_DASH);
        alias(byId, "char_perks_1", CHAR_DASH);
        alias(byId, "char_perks_2", CHAR_SOFT_LANDING);
        alias(byId, "char_perks_3", CHAR_DOUBLE_JUMP);
        alias(byId, "char_abilities_1", CHAR_DASH);
        alias(byId, "combat_damage", COMBAT_FIST_1);
        alias(byId, "combat_abilities_1", COMBAT_ROOT);
        alias(byId, "combat_fist_5", COMBAT_FIST_4);
        alias(byId, "combat_levitation_5", COMBAT_LEVITATION_4);
        alias(byId, "combat_slam_5", COMBAT_SLAM_4);
        alias(byId, "combat_incineration_5", COMBAT_INCINERATION_4);
        alias(byId, "mining_speed", MINING_SPEED_1);
        alias(byId, "mining_abilities_1", MINING_TITAN_SLAM);
        alias(byId, "mining_abilities_2", MINING_QUARRY);
        alias(byId, "mining_abilities_3", MINING_RAPID_FISTS);
        alias(byId, "mining_abilities_4", MINING_ARSENAL);
        BY_ID = Collections.unmodifiableMap(byId);

        Map<String, SkillNode> canonicalById = new HashMap<>(byId);
        for (SkillNode node : values()) {
            canonicalById.put(node.id, node);
        }
        // These IDs are save/packet aliases, not additional tree widgets.
        alias(canonicalById, "mining_quarry", TELEKINESIS);
        alias(canonicalById, "mining_arsenal", TELEKINESIS);
        alias(canonicalById, "mining_abilities_2", TELEKINESIS);
        alias(canonicalById, "mining_abilities_4", TELEKINESIS);
        alias(canonicalById, "mana_shield_1", MANA_SHIELD);
        alias(canonicalById, "mana_shield_2", MANA_SHIELD);
        alias(canonicalById, "mana_shield_3", MANA_SHIELD);
        alias(canonicalById, "mining_megalith_1", MINING_MEGALITH);
        alias(canonicalById, "mining_megalith_2", MINING_MEGALITH);
        alias(canonicalById, "mana_meditation_1", MANA_MEDITATION);
        alias(canonicalById, "mana_meditation_2", MANA_MEDITATION);
        alias(canonicalById, "mana_meditation_3", MANA_MEDITATION);
        alias(canonicalById, "mana_light_orb_1", MANA_LIGHT_ORB);
        alias(canonicalById, "mana_light_orb_2", MANA_LIGHT_ORB);
        alias(canonicalById, "mana_light_orb_3", MANA_LIGHT_ORB);
        CANONICAL_BY_ID = Collections.unmodifiableMap(canonicalById);
        ALL = List.of(values()).stream()
                .filter(node -> !isLegacyLevelId(node.getId()))
                .toList();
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
    private final int maxLevel;
    private final int[] levelCosts;

    SkillNode(String id, String parentId, SkillCategory category, int gridX, int gridY,
              int color, int cost, boolean autoUnlocked, Effect effect) {
        this(id, parentId, category, gridX, gridY, color, cost, autoUnlocked, effect, 1, cost);
    }

    SkillNode(String id, String parentId, SkillCategory category, int gridX, int gridY,
              int color, int cost, boolean autoUnlocked, Effect effect,
              int maxLevel, int... levelCosts) {
        this.id = id;
        this.parentId = parentId;
        this.category = category;
        this.gridX = gridX;
        this.gridY = gridY;
        this.color = color;
        this.cost = cost;
        this.autoUnlocked = autoUnlocked;
        this.effect = effect;
        this.maxLevel = maxLevel;
        this.levelCosts = levelCosts.clone();
        if (this.levelCosts.length != maxLevel || this.levelCosts[0] != cost) {
            throw new IllegalArgumentException("Invalid level costs for " + id);
        }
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

    /** Number of levels of the parent required by this node. */
    public int getRequiredParentLevel() {
        return this == MINING_MEGALITH ? 2 : 1;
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

    public int getX() {
        return gridX;
    }

    public int getY() {
        return gridY;
    }

    public int getColor() {
        return color;
    }

    /** Price of the first level (or the fixed price of an ordinary node). */
    public int getCost() {
        return levelCosts[0];
    }

    /** Returns the price of one specific purchased level. */
    public int getLevelCost(int level) {
        if (level < 1 || level > maxLevel) {
            throw new IllegalArgumentException("Invalid skill level: " + level);
        }
        return levelCosts[level - 1];
    }

    /** Total points required to reach {@code level} from zero. */
    public int getTotalCost(int level) {
        int clamped = Math.max(0, Math.min(maxLevel, level));
        int total = 0;
        for (int i = 0; i < clamped; i++) {
            total += levelCosts[i];
        }
        return total;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public boolean isMultiLevel() {
        return maxLevel > 1;
    }

    /** Apex nodes use a separate permanent, mutually exclusive attunement. */
    public boolean isApex() {
        return this == APEX_WIND_SQUALL || this == APEX_WATER_MAELSTROM
                || this == APEX_VOID_COLLAPSE;
    }

    /** Compatibility overload; returns the next level's price, or zero when maxed. */
    @Deprecated
    public int getCost(int currentLevel) {
        if (!isMultiLevel()) {
            return cost;
        }
        if (currentLevel >= maxLevel) {
            return 0;
        }
        return levelCosts[Math.max(0, currentLevel)];
    }

    /** Legacy display tier. Consolidated nodes use their purchased level instead. */
    public int getTier() {
        if (isMultiLevel()) {
            return 0;
        }
        if (this == MINING_QUARRY) {
            return 1;
        }
        if (this == MINING_ARSENAL) {
            return 2;
        }
        if (this == CHAR_DASH) {
            return 1;
        }
        if (this == CHAR_SOFT_LANDING) {
            return 2;
        }
        if (this == CHAR_DOUBLE_JUMP) {
            return 3;
        }
        if (this == CHAR_DOUBLE_JUMP_2) {
            return 4;
        }
        if (this == CHAR_FLIGHT) {
            return 5;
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

    public String getGlyph() {
        if (this == ROOT) {
            return "R";
        }
        if (this == APEX_WIND_SQUALL) {
            return "W";
        }
        if (this == APEX_WATER_MAELSTROM) {
            return "M";
        }
        if (this == APEX_VOID_COLLAPSE) {
            return "V";
        }
        if (this == CHAR_DASH) {
            return "D";
        }
        if (this == CHAR_SOFT_LANDING) {
            return "L";
        }
        if (this == CHAR_DOUBLE_JUMP || this == CHAR_DOUBLE_JUMP_2) {
            return "J";
        }
        if (this == CHAR_FLIGHT) {
            return "F";
        }
        if (this == CHAR_EARTH_RUPTURE) {
            return "E";
        }
        if (this == MANA_MEDITATION || this == MANA_MEDITATION_1
                || this == MANA_MEDITATION_2 || this == MANA_MEDITATION_3) {
            return "R";
        }
        if (this == MANA_LIGHT_ORB || this == MANA_LIGHT_ORB_1
                || this == MANA_LIGHT_ORB_2 || this == MANA_LIGHT_ORB_3) {
            return "O";
        }
        if (this == MINING_ITEM_MAGNET) {
            return "I";
        }
        if (this == MINING_ARCHITECTURE) {
            return "P";
        }
        if (this == MANA_SHIELD || this == MANA_SHIELD_1
                || this == MANA_SHIELD_2 || this == MANA_SHIELD_3) {
            return "S";
        }
        if (this == TELEKINESIS) {
            return "T";
        }
        if (this == MINING_MEGALITH) {
            return "M";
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
                case MINING_MEGALITH -> "M";
                case MINING_ITEM_MAGNET -> "I";
                case MANA_MEDITATION -> "R";
                case MANA_LIGHT_ORB -> "O";
                case CHAR_EARTH_RUPTURE -> "E";
                case BARE_HAND_MINING -> "H";
                default -> branchGlyph();
            };
        }
        return branchGlyph();
    }

    private String branchGlyph() {
        String[] parts = id.split("_");
        return parts.length > 1 ? parts[1].substring(0, 1).toUpperCase(Locale.ROOT) : "?";
    }

    /** Raw lookup retained for callers of the former explicit node constants. */
    public static SkillNode byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    /** Resolves any old or new identifier to the node used by the current tree. */
    public static SkillNode canonicalNode(String id) {
        String canonical = canonicalId(id);
        return canonical == null ? null : BY_ID.get(canonical);
    }

    public static String canonicalId(String id) {
        SkillNode node = id == null ? null : CANONICAL_BY_ID.get(id);
        return node == null ? null : node.getId();
    }

    /** Minimum level represented by a legacy level-specific identifier. */
    public static int requiredLevel(String id) {
        if (id == null) {
            return 1;
        }
        return switch (id) {
            case "mining_arsenal", "mining_abilities_4", "mana_shield_2",
                    "mining_megalith_2", "mana_meditation_2", "mana_light_orb_2" -> 2;
            case "mana_shield_3", "mana_meditation_3", "mana_light_orb_3" -> 3;
            default -> 1;
        };
    }

    /** Whether an identifier names one particular level of a consolidated node. */
    public static boolean isLegacyLevelId(String id) {
        if (id == null) {
            return false;
        }
        return switch (id) {
            case "mining_quarry", "mining_arsenal", "mining_abilities_2",
                    "mining_abilities_4", "mana_shield_1", "mana_shield_2",
                    "mana_shield_3", "mining_megalith_1", "mining_megalith_2",
                    "mana_meditation_1", "mana_meditation_2", "mana_meditation_3",
                    "mana_light_orb_1", "mana_light_orb_2", "mana_light_orb_3" -> true;
            default -> false;
        };
    }

    /** Canonical nodes shown by the skill tree, excluding legacy aliases. */
    public static List<SkillNode> all() {
        return ALL;
    }
}
