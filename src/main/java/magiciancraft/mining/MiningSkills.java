package magiciancraft.mining;

import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillTiers;
import net.minecraft.core.BlockPos;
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

    /** Blocks which are intentionally available with bare hands at Tier 0. */
    private static final Set<String> TIER_ZERO = Set.of(
            "minecraft:dirt", "minecraft:grass_block", "minecraft:sand",
            "minecraft:gravel", "minecraft:clay", "minecraft:snow", "minecraft:snow_block");
    private static final Set<String> TIER_ONE = Set.of(
            "minecraft:stone", "minecraft:cobblestone", "minecraft:mossy_cobblestone",
            "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:polished_deepslate",
            "minecraft:chiseled_deepslate", "minecraft:deepslate_bricks", "minecraft:deepslate_tiles",
            "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:chiseled_sandstone",
            "minecraft:cut_sandstone", "minecraft:smooth_sandstone", "minecraft:smooth_stone",
            "minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks",
            "minecraft:chiseled_stone_bricks", "minecraft:granite", "minecraft:polished_granite",
            "minecraft:diorite", "minecraft:polished_diorite", "minecraft:andesite",
            "minecraft:polished_andesite", "minecraft:netherrack", "minecraft:terracotta",
            // Keep unrelated landscape variants on their previous tier unless
            // their actual position-aware destroy speed makes them fragile.
            "minecraft:red_sand", "minecraft:coarse_dirt", "minecraft:rooted_dirt",
            "minecraft:podzol", "minecraft:mycelium", "minecraft:dirt_path",
            "minecraft:soul_sand", "minecraft:soul_soil");
    private static final Set<String> TIER_TWO = Set.of(
            "minecraft:coal_ore", "minecraft:deepslate_coal_ore",
            "minecraft:iron_ore", "minecraft:deepslate_iron_ore",
            "minecraft:copper_ore", "minecraft:deepslate_copper_ore",
            "minecraft:lapis_ore", "minecraft:deepslate_lapis_ore",
            // Keep the existing vanilla quartz ore family in the same tier.
            "minecraft:nether_quartz_ore");
    private static final Set<String> TIER_THREE = Set.of(
            "minecraft:gold_ore", "minecraft:deepslate_gold_ore",
            "minecraft:diamond_ore", "minecraft:deepslate_diamond_ore",
            "minecraft:redstone_ore", "minecraft:deepslate_redstone_ore",
            "minecraft:lit_redstone_ore", "minecraft:deepslate_lit_redstone_ore",
            "minecraft:emerald_ore", "minecraft:deepslate_emerald_ore",
            "minecraft:nether_gold_ore");
    private static final Set<String> TIER_FOUR = Set.of(
            "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:ancient_debris",
            "minecraft:netherite_block");

    private MiningSkills() {
    }

    /** Active abilities are ordered exactly as the four middle-row cells. */
    public enum Ability {
        TITAN_SLAM("mining_abilities_1", 10.0F),
        TELEKINETIC_QUARRY("mining_abilities_2", 15.0F),
        RAPID_FISTS("mining_abilities_3", 20.0F),
        TELEKINETIC_ARSENAL("mining_abilities_4", 35.0F);

        private final String nodeId;
        private final float manaCost;

        Ability(String nodeId, float manaCost) {
            this.nodeId = nodeId;
            this.manaCost = manaCost;
        }

        public String getNodeId() {
            return nodeId;
        }

        public float getManaCost() {
            return manaCost;
        }

        public static Ability bySelection(int selection) {
            return selection >= 0 && selection < values().length ? values()[selection] : null;
        }

        public static Ability byNodeId(String id) {
            for (Ability ability : values()) {
                if (ability.nodeId.equals(id)) {
                    return ability;
                }
            }
            return null;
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

    /** Tier one is +5%, tier two +10%, tier three +15%, and tier four caps at +20%. */
    public static float speedMultiplier(int tier) {
        int clamped = Math.max(0, Math.min(MAX_SPEED_TIER, tier));
        return 1.0F + clamped * SPEED_BONUS_PER_TIER;
    }

    /**
     * Returns the explicitly assigned bare-hand tier for a registry id.
     *
     * <p>The zero fallback for an unlisted vanilla id is retained for callers
     * which only have a registry name. Actual extraction uses
     * {@link #requiredMineTier(BlockState)}, which treats unlisted content as
     * Tier 4 instead of accidentally making every unknown block free.</p>
     */
    public static int requiredHarvestTier(String blockId) {
        if (blockId == null) {
            return 0;
        }
        if (!blockId.startsWith("minecraft:")) {
            // Unknown modded content must never inherit an unrestricted tier.
            return MAX_HARDNESS_TIER;
        }
        if (TIER_ZERO.contains(blockId)) {
            return 0;
        }
        if (TIER_ONE.contains(blockId) || isColoredTerracotta(blockId)) {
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

    /** Whether an id has an explicit tier rather than the safe unknown-block fallback. */
    public static boolean hasExplicitHarvestTier(String blockId) {
        if (blockId == null || !blockId.startsWith("minecraft:")) {
            return false;
        }
        return TIER_ZERO.contains(blockId) || TIER_ONE.contains(blockId)
                || TIER_TWO.contains(blockId) || TIER_THREE.contains(blockId)
                || TIER_FOUR.contains(blockId) || isColoredTerracotta(blockId)
                || blockId.equals("minecraft:bedrock");
    }

    private static boolean isColoredTerracotta(String blockId) {
        return blockId.startsWith("minecraft:") && blockId.endsWith("_terracotta");
    }

    /**
     * Resolves the actual mining requirement, including vanilla block tags.
     * Logs, leaves, planks, and the common landscape surfaces are Tier 0.
     * Unknown/modded blocks safely default to Tier 4.
     */
    public static int requiredMineTier(BlockState state) {
        if (state == null || state.isAir()) {
            return MAX_HARDNESS_TIER;
        }
        if (state.is(Blocks.BEDROCK)) {
            return Integer.MAX_VALUE;
        }
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.PLANKS)) {
            return 0;
        }
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return hasExplicitHarvestTier(id) ? requiredHarvestTier(id) : MAX_HARDNESS_TIER;
    }

    /** Whether a non-negative destroy speed qualifies for the Tier 0 fragile rule. */
    public static boolean isFragileDestroySpeed(float destroySpeed) {
        return Float.isFinite(destroySpeed) && destroySpeed >= 0.0F
                && destroySpeed <= FRAGILE_DESTROY_SPEED;
    }

    /** Position-aware variant used for fragile blocks and modded destroy-speed overrides. */
    public static int requiredMineTier(BlockState state, Level level, BlockPos pos) {
        if (state == null || state.isAir()) {
            return MAX_HARDNESS_TIER;
        }
        if (level != null && pos != null) {
            float destroySpeed = state.getDestroySpeed(level, pos);
            if (!Float.isFinite(destroySpeed) || destroySpeed < 0.0F) {
                return Integer.MAX_VALUE;
            }
            if (isFragileDestroySpeed(destroySpeed)) {
                return 0;
            }
        }
        return requiredMineTier(state);
    }

    public static boolean hasExplicitHarvestTier(BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        if (state.is(Blocks.BEDROCK) || state.is(BlockTags.LOGS)
                || state.is(BlockTags.LEAVES) || state.is(BlockTags.PLANKS)) {
            return true;
        }
        return hasExplicitHarvestTier(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** Whether an empty main hand may break and harvest this block at the supplied tier. */
    public static boolean canHarvestEmptyHand(BlockState state, int tier) {
        return state != null && !state.isAir() && tier >= requiredMineTier(state);
    }

    /** Position-aware empty-hand check, including the Tier 0 fragile-block rule. */
    public static boolean canHarvestEmptyHand(BlockState state, int tier, Level level, BlockPos pos) {
        return state != null && !state.isAir() && tier >= requiredMineTier(state, level, pos);
    }
}
