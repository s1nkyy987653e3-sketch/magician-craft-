package magiciancraft.mining;

import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillTiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** Shared, server-safe rules for mining tiers and active mining abilities. */
public final class MiningSkills {
    public static final int MAX_SPEED_TIER = 4;
    public static final int MAX_HARDNESS_TIER = 4;
    public static final float SPEED_BONUS_PER_TIER = 0.05F;
    public static final float FRAGILE_DESTROY_SPEED = 0.25F;
    public static final float TIER_ZERO_DESTROY_SPEED = 1.5F;
    public static final float TIER_ONE_HARDNESS = 2.0F;
    public static final float TIER_TWO_HARDNESS = 3.5F;
    public static final float TIER_THREE_HARDNESS = 5.0F;

    /** Explicit soft families which must remain available without a pickaxe. */
    private static final Set<String> TIER_ZERO = Set.of(
            "minecraft:dirt", "minecraft:grass_block", "minecraft:sand", "minecraft:red_sand",
            "minecraft:gravel", "minecraft:clay", "minecraft:snow", "minecraft:snow_block",
            "minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:podzol",
            "minecraft:mycelium", "minecraft:dirt_path", "minecraft:soul_sand", "minecraft:soul_soil",
            "minecraft:hay_block", "minecraft:glass", "minecraft:tinted_glass",
            "minecraft:glass_pane", "minecraft:pumpkin", "minecraft:carved_pumpkin",
            "minecraft:jack_o_lantern", "minecraft:melon", "minecraft:crafting_table",
            "minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel",
            "minecraft:torch", "minecraft:wall_torch", "minecraft:soul_torch",
            "minecraft:soul_wall_torch", "minecraft:redstone_torch",
            "minecraft:redstone_wall_torch");
    private static final Set<String> TIER_ONE = Set.of(
            "minecraft:stone", "minecraft:cobblestone", "minecraft:mossy_cobblestone",
            "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:chiseled_sandstone",
            "minecraft:cut_sandstone", "minecraft:smooth_sandstone", "minecraft:smooth_stone",
            "minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks",
            "minecraft:chiseled_stone_bricks", "minecraft:granite", "minecraft:polished_granite",
            "minecraft:diorite", "minecraft:polished_diorite", "minecraft:andesite",
            "minecraft:polished_andesite", "minecraft:netherrack", "minecraft:terracotta",
            "minecraft:basalt", "minecraft:polished_basalt");
    private static final Set<String> TIER_TWO = Set.of(
            "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:polished_deepslate",
            "minecraft:chiseled_deepslate", "minecraft:deepslate_bricks", "minecraft:deepslate_tiles",
            "minecraft:coal_ore", "minecraft:iron_ore", "minecraft:copper_ore",
            "minecraft:lapis_ore", "minecraft:nether_quartz_ore", "minecraft:gold_ore",
            "minecraft:diamond_ore", "minecraft:redstone_ore", "minecraft:lit_redstone_ore",
            "minecraft:emerald_ore", "minecraft:nether_gold_ore");
    private static final Set<String> TIER_THREE = Set.of(
            "minecraft:deepslate_coal_ore", "minecraft:deepslate_iron_ore",
            "minecraft:deepslate_copper_ore", "minecraft:deepslate_lapis_ore",
            "minecraft:deepslate_gold_ore", "minecraft:deepslate_diamond_ore",
            "minecraft:deepslate_redstone_ore", "minecraft:deepslate_lit_redstone_ore",
            "minecraft:deepslate_emerald_ore", "minecraft:coal_block", "minecraft:iron_block",
            "minecraft:diamond_block", "minecraft:emerald_block", "minecraft:redstone_block");
    private static final Set<String> TIER_FOUR = Set.of(
            "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:ancient_debris",
            "minecraft:respawn_anchor", "minecraft:netherite_block");

    private MiningSkills() {
    }

    /** Active abilities; Telekinesis I and II share one consolidated node. */
    public enum Ability {
        TITAN_SLAM("mining_titan_slam", 10.0F, 0),
        TELEKINETIC_QUARRY("mining_telekinesis", 15.0F, 1),
        RAPID_FISTS("mining_rapid_fists", 20.0F, 0),
        TELEKINETIC_ARSENAL("mining_telekinesis", 35.0F, 2),
        MEGALITH("mining_megalith", 40.0F, 2);

        private final String nodeId;
        private final float manaCost;
        private final int requiredTelekinesisTier;

        Ability(String nodeId, float manaCost, int requiredTelekinesisTier) {
            this.nodeId = nodeId;
            this.manaCost = manaCost;
            this.requiredTelekinesisTier = requiredTelekinesisTier;
        }

        public String getNodeId() {
            return nodeId;
        }

        public float getManaCost() {
            return manaCost;
        }

        public int getRequiredTelekinesisTier() {
            return requiredTelekinesisTier;
        }

        public boolean isUnlocked(SkillData data) {
            if (data == null) {
                return false;
            }
            if (this == MEGALITH) {
                return magiciancraft.skills.SkillTree.isUnlocked(
                        magiciancraft.skills.SkillNode.MINING_MEGALITH,
                        data.getUnlockedSkills(), data.getSkillLevels())
                        && magiciancraft.skills.SkillTree.getLevel(
                        magiciancraft.skills.SkillNode.TELEKINESIS,
                        data.getUnlockedSkills(), data.getSkillLevels()) >= 2;
            }
            if ("mining_telekinesis".equals(nodeId)) {
                return magiciancraft.skills.SkillTree.getLevel(
                        magiciancraft.skills.SkillNode.TELEKINESIS,
                        data.getUnlockedSkills(), data.getSkillLevels()) >= requiredTelekinesisTier;
            }
            return data.isUnlocked(nodeId);
        }

        public static Ability bySelection(int selection) {
            return selection >= 0 && selection < values().length ? values()[selection] : null;
        }

        /**
         * Resolves an unambiguous node id. The consolidated Telekinesis id is
         * deliberately not guessed here because it names both Quarry and Arsenal.
         */
        public static Ability byNodeId(String id) {
            if ("mining_quarry".equals(id) || "mining_abilities_2".equals(id)) {
                return TELEKINETIC_QUARRY;
            }
            if ("mining_arsenal".equals(id) || "mining_abilities_4".equals(id)) {
                return TELEKINETIC_ARSENAL;
            }
            if ("mining_telekinesis".equals(id)) {
                return null;
            }
            String canonical = magiciancraft.skills.SkillNode.canonicalId(id);
            for (Ability ability : values()) {
                if (ability.nodeId.equals(canonical) || ability.nodeId.equals(id)) {
                    return ability;
                }
            }
            return null;
        }

        /** Resolves the shared Telekinesis node using its purchased level. */
        public static Ability byNodeId(String id, SkillData data) {
            return data == null ? byNodeId(id)
                    : byNodeId(id, data.getSkillLevel("mining_telekinesis"));
        }

        /** Level-aware variant for client snapshots and legacy callers. */
        public static Ability byNodeId(String id, int telekinesisLevel) {
            if ("mining_telekinesis".equals(id)) {
                if (telekinesisLevel >= 2) {
                    return TELEKINETIC_ARSENAL;
                }
                return telekinesisLevel >= 1 ? TELEKINETIC_QUARRY : null;
            }
            return byNodeId(id);
        }
    }

    /** Highest unlocked bare-hand hardness tier, or zero when the branch is locked. */
    public static int hardnessTier(SkillData data) {
        return data == null ? 0 : SkillTiers.highestTier(data, "mining_hardness", MAX_HARDNESS_TIER);
    }

    /** Highest unlocked mining-speed tier, or zero when the branch is locked. */
    public static int speedTier(SkillData data) {
        return data == null ? 0 : SkillTiers.highestTier(data, "mining_speed", MAX_SPEED_TIER);
    }

    /** Resolves the effective passive multiplier; unlocked nodes are inert outside Mana Mode. */
    public static float speedMultiplier(SkillData data) {
        return data == null || !data.isManaActive() ? 1.0F : speedMultiplier(speedTier(data));
    }

    /** Tier one is +5%, tier two +10%, tier three +15%, and tier four caps at +20%. */
    public static float speedMultiplier(int tier) {
        int clamped = Math.max(0, Math.min(MAX_SPEED_TIER, tier));
        return 1.0F + clamped * SPEED_BONUS_PER_TIER;
    }

    /** Explicit registry-id tiers retained for position-less harvest callbacks. */
    public static int requiredHarvestTier(String blockId) {
        if (blockId == null) {
            return 0;
        }
        if (!blockId.startsWith("minecraft:")) {
            return MAX_HARDNESS_TIER;
        }
        if (blockId.equals("minecraft:bedrock") || blockId.equals("minecraft:end_portal_frame")) {
            return Integer.MAX_VALUE;
        }
        if (isTierZeroId(blockId)) {
            return 0;
        }
        if (TIER_ONE.contains(blockId)) {
            return 1;
        }
        if (TIER_TWO.contains(blockId)) {
            return 2;
        }
        if (TIER_THREE.contains(blockId)) {
            return 3;
        }
        if (TIER_FOUR.contains(blockId)) {
            return 4;
        }
        return 0;
    }

    public static boolean hasExplicitHarvestTier(String blockId) {
        if (blockId == null || !blockId.startsWith("minecraft:")) {
            return false;
        }
        return isTierZeroId(blockId) || TIER_ONE.contains(blockId) || TIER_TWO.contains(blockId)
                || TIER_THREE.contains(blockId) || TIER_FOUR.contains(blockId)
                || blockId.equals("minecraft:bedrock") || blockId.equals("minecraft:end_portal_frame");
    }

    private static boolean isTierZeroId(String blockId) {
        if (TIER_ZERO.contains(blockId)) {
            return true;
        }
        if (blockId == null || !blockId.startsWith("minecraft:")) {
            return false;
        }
        return blockId.endsWith("_wool") || blockId.endsWith("_carpet")
                || blockId.endsWith("_planks") || blockId.endsWith("_log")
                || blockId.endsWith("_wood") || blockId.endsWith("_leaves")
                || blockId.endsWith("_sapling") || blockId.endsWith("_torch")
                || blockId.endsWith("_glass") || blockId.endsWith("_glass_pane")
                || blockId.endsWith("_fence_gate");
    }

    /** Hardness-only fallback for modded or newly added tool-dependent blocks. */
    public static int tierForHardness(float hardness) {
        if (!Float.isFinite(hardness) || hardness < 0.0F) {
            return Integer.MAX_VALUE;
        }
        if (hardness <= TIER_ONE_HARDNESS) {
            return 1;
        }
        if (hardness <= TIER_TWO_HARDNESS) {
            return 2;
        }
        if (hardness <= TIER_THREE_HARDNESS) {
            return 3;
        }
        return 4;
    }

    /** Whether a block is strictly unbreakable by this progression system. */
    public static boolean isUnbreakable(BlockState state, Level level, BlockPos pos) {
        if (state == null || state.isAir() || state.is(Blocks.BEDROCK)
                || state.is(Blocks.END_PORTAL_FRAME)) {
            return true;
        }
        if (level != null && pos != null) {
            float speed = state.getDestroySpeed(level, pos);
            return !Float.isFinite(speed) || speed < 0.0F;
        }
        return false;
    }

    /** Wood, plants, wool, carpet, glass and other soft families are Tier 0. */
    private static boolean isTierZeroFamily(BlockState state) {
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOOL)
                || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.WOODEN_DOORS)
                || state.is(BlockTags.WOODEN_TRAPDOORS) || state.is(BlockTags.WOODEN_BUTTONS)
                || state.is(BlockTags.WOODEN_PRESSURE_PLATES)
                || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.CROPS)) {
            return true;
        }
        return isTierZeroId(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** Resolves the actual mining requirement without a position. */
    public static int requiredMineTier(BlockState state) {
        if (isUnbreakable(state, null, null)) {
            return Integer.MAX_VALUE;
        }
        if (isTierZeroFamily(state)) {
            return 0;
        }
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (hasExplicitHarvestTier(id)) {
            return requiredHarvestTier(id);
        }
        // Without a position there is no reliable destroy-speed value. Keep
        // non-tool blocks droppable; the position-aware path applies the 1.5 rule.
        return state.requiresCorrectToolForDrops() ? MAX_HARDNESS_TIER : 0;
    }

    /**
     * Universal position-aware gate. Soft families are explicitly Tier 0;
     * every other breakable block uses its actual destroy speed, so rocky and
     * metallic content cannot retain an unrelated hand-assigned tier.
     */
    public static int requiredMineTier(BlockState state, Level level, BlockPos pos) {
        if (isUnbreakable(state, level, pos)) {
            return Integer.MAX_VALUE;
        }
        float destroySpeed = level != null && pos != null
                ? state.getDestroySpeed(level, pos) : Float.NaN;
        if (level != null && pos != null && !Float.isFinite(destroySpeed)) {
            return Integer.MAX_VALUE;
        }
        if (isTierZeroFamily(state)) {
            return 0;
        }
        if (level != null && pos != null
                && !state.requiresCorrectToolForDrops() && destroySpeed < TIER_ZERO_DESTROY_SPEED) {
            return 0;
        }
        return level != null && pos != null ? tierForHardness(destroySpeed) : requiredMineTier(state);
    }

    /** @deprecated retained for callers of the old fragile-block helper. */
    @Deprecated
    public static boolean isFragileDestroySpeed(float destroySpeed) {
        return Float.isFinite(destroySpeed) && destroySpeed >= 0.0F
                && destroySpeed <= FRAGILE_DESTROY_SPEED;
    }

    public static boolean hasExplicitHarvestTier(BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        if (state.is(Blocks.BEDROCK) || state.is(Blocks.END_PORTAL_FRAME)) {
            return true;
        }
        if (isTierZeroFamily(state)) {
            return true;
        }
        return hasExplicitHarvestTier(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** Whether empty-hand mining may break and harvest at the supplied tier. */
    public static boolean canHarvestEmptyHand(BlockState state, int tier) {
        return state != null && !state.isAir() && tier >= requiredMineTier(state);
    }

    public static boolean canHarvestEmptyHand(BlockState state, int tier, Level level, BlockPos pos) {
        return state != null && !state.isAir() && tier >= requiredMineTier(state, level, pos);
    }

    /** Solid, full-top terrain required by both telekinesis tiers. */
    public static boolean isSolidTerrain(Level level, BlockPos pos, BlockState state) {
        if (level == null || pos == null || state == null || state.isAir()
                || !state.getFluidState().isEmpty() || isNonTerrain(state)) {
            return false;
        }
        if (isUnbreakable(state, level, pos)) {
            return false;
        }
        float speed = state.getDestroySpeed(level, pos);
        // Hardness/tier authorization belongs to MiningBreak and the player's
        // mining level. Do not impose a second, arbitrary 0.5 cutoff here:
        // solid soft blocks such as snow blocks can be valid telekinesis targets.
        return Float.isFinite(speed) && speed >= 0.0F
                && state.isSolidRender(level, pos)
                && state.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean isNonTerrain(BlockState state) {
        if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.CROPS) || state.is(BlockTags.LEAVES)) {
            return true;
        }
        return isNonTerrainId(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** Plant/fluid/utility exclusions, kept separate from solid-block physics. */
    static boolean isNonTerrainId(String id) {
        if (id == null) {
            return true;
        }
        // "snow" is the snow layer; "snow_block" is a solid full block and
        // must not be excluded by this plant/utility list.
        return id.equals("minecraft:grass") || id.equals("minecraft:tall_grass")
                || id.equals("minecraft:fern") || id.equals("minecraft:large_fern")
                || id.equals("minecraft:dead_bush") || id.equals("minecraft:seagrass")
                || id.equals("minecraft:tall_seagrass") || id.equals("minecraft:kelp")
                || id.equals("minecraft:kelp_plant") || id.equals("minecraft:bamboo")
                || id.equals("minecraft:snow") || id.equals("minecraft:redstone_wire")
                || id.equals("minecraft:redstone") || id.equals("minecraft:repeater")
                || id.equals("minecraft:comparator") || id.equals("minecraft:torch")
                || id.endsWith("_torch") || id.equals("minecraft:water")
                || id.equals("minecraft:lava") || id.equals("minecraft:fire")
                || id.equals("minecraft:soul_fire");
    }
}
