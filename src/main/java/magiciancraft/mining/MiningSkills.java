package magiciancraft.mining;

import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillTiers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** Shared, server-safe rules for mining tiers and active mining abilities. */
public final class MiningSkills {
    public static final int MAX_SPEED_TIER = 4;
    public static final int MAX_HARDNESS_TIER = 4;
    public static final float SPEED_BONUS_PER_TIER = 0.05F;

    private static final Set<String> TIER_ONE = Set.of(
            "minecraft:stone", "minecraft:cobblestone", "minecraft:mossy_cobblestone",
            "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:polished_deepslate",
            "minecraft:chiseled_deepslate", "minecraft:deepslate_bricks", "minecraft:deepslate_tiles",
            "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:chiseled_sandstone",
            "minecraft:cut_sandstone", "minecraft:smooth_sandstone",
            "minecraft:granite", "minecraft:polished_granite", "minecraft:diorite",
            "minecraft:polished_diorite", "minecraft:andesite", "minecraft:polished_andesite",
            // Tier 0 is only logs, leaves, and planks. Dirt/sand/gravel use Tier 1.
            "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt",
            "minecraft:podzol", "minecraft:mycelium", "minecraft:dirt_path",
            "minecraft:sand", "minecraft:red_sand", "minecraft:gravel", "minecraft:clay",
            "minecraft:soul_sand", "minecraft:soul_soil", "minecraft:terracotta");
    private static final Set<String> TIER_TWO = Set.of(
            "minecraft:coal_ore", "minecraft:deepslate_coal_ore",
            "minecraft:iron_ore", "minecraft:deepslate_iron_ore",
            "minecraft:copper_ore", "minecraft:deepslate_copper_ore",
            "minecraft:nether_quartz_ore");
    private static final Set<String> TIER_THREE = Set.of(
            "minecraft:gold_ore", "minecraft:deepslate_gold_ore",
            "minecraft:diamond_ore", "minecraft:deepslate_diamond_ore",
            "minecraft:redstone_ore", "minecraft:deepslate_redstone_ore",
            "minecraft:lit_redstone_ore", "minecraft:deepslate_lit_redstone_ore",
            "minecraft:lapis_ore", "minecraft:deepslate_lapis_ore",
            "minecraft:emerald_ore", "minecraft:deepslate_emerald_ore",
            "minecraft:nether_gold_ore");
    private static final Set<String> TIER_FOUR = Set.of(
            "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:ancient_debris");

    private MiningSkills() {
    }

    /** Active abilities are ordered exactly as the three occupied middle-row cells. */
    public enum Ability {
        TITAN_SLAM("mining_abilities_1", 10.0F),
        TELEKINETIC_QUARRY("mining_abilities_2", 15.0F),
        RAPID_FISTS("mining_abilities_3", 20.0F);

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

    /** Returns the explicitly assigned bare-hand tier for a registry id. */
    public static int requiredHarvestTier(String blockId) {
        if (blockId == null) {
            return 0;
        }
        if (!blockId.startsWith("minecraft:")) {
            // Unknown modded content must never inherit an unrestricted tier.
            return MAX_HARDNESS_TIER;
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
        // Colored terracotta belongs to the same soft-block Tier 1 family.
        return blockId.startsWith("minecraft:") && blockId.endsWith("_terracotta") ? 1 : 0;
    }

    /**
     * Resolves the actual mining requirement, including vanilla block tags.
     * Logs, leaves, and planks are the only Tier 0 blocks. Unknown/modded blocks
     * safely default to Tier 4 instead of inheriting an unrestricted Tier 0.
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
        int explicit = requiredHarvestTier(id);
        return explicit > 0 ? explicit : MAX_HARDNESS_TIER;
    }

    /** Whether an empty main hand may break and harvest this block at the supplied tier. */
    public static boolean canHarvestEmptyHand(BlockState state, int tier) {
        return state != null && !state.isAir() && tier >= requiredMineTier(state);
    }
}
