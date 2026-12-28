package magiciancraft.mining;

import magiciancraft.skills.SkillDataImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiningSkillsTest {
    @Test
    void speedTiersHaveExactCappedMultipliers() {
        assertEquals(1.0F, MiningSkills.speedMultiplier(-1));
        assertEquals(1.0F, MiningSkills.speedMultiplier(0));
        assertEquals(1.05F, MiningSkills.speedMultiplier(1));
        assertEquals(1.10F, MiningSkills.speedMultiplier(2));
        assertEquals(1.15F, MiningSkills.speedMultiplier(3));
        assertEquals(1.20F, MiningSkills.speedMultiplier(4));
        assertEquals(1.20F, MiningSkills.speedMultiplier(99));
    }

    @Test
    void bareHandTiersCoverRequestedBlockFamilies() {
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:stone"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:cobblestone"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:deepslate"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:cobbled_deepslate"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:sandstone"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:granite"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:diorite"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:andesite"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:netherrack"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:terracotta"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:coal_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:iron_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:copper_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:gold_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:diamond_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:redstone_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:lapis_ore"));
        assertEquals(2, MiningSkills.requiredHarvestTier("minecraft:emerald_ore"));
        assertEquals(3, MiningSkills.requiredHarvestTier("minecraft:deepslate_coal_ore"));
        assertEquals(3, MiningSkills.requiredHarvestTier("minecraft:deepslate_iron_ore"));
        assertEquals(3, MiningSkills.requiredHarvestTier("minecraft:deepslate_gold_ore"));
        assertEquals(3, MiningSkills.requiredHarvestTier("minecraft:deepslate_diamond_ore"));
        assertEquals(1, MiningSkills.requiredHarvestTier("minecraft:basalt"));
        assertEquals(3, MiningSkills.requiredHarvestTier("minecraft:iron_block"));
        assertEquals(4, MiningSkills.requiredHarvestTier("minecraft:obsidian"));
        assertEquals(4, MiningSkills.requiredHarvestTier("minecraft:crying_obsidian"));
        assertEquals(4, MiningSkills.requiredHarvestTier("minecraft:ancient_debris"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:dirt"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:grass_block"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:sand"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:gravel"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:clay"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:snow_block"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:leaves"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:oak_planks"));
        assertEquals(4, MiningSkills.requiredHarvestTier("minecraft:netherite_block"));
        assertEquals(Integer.MAX_VALUE, MiningSkills.requiredHarvestTier("minecraft:bedrock"));
        assertEquals(4, MiningSkills.requiredHarvestTier("example:unknown_block"));
    }

    @Test
    void fragileDestroySpeedBoundaryIsInclusiveAndRejectsInvalidValues() {
        assertTrue(MiningSkills.isFragileDestroySpeed(0.0F));
        assertTrue(MiningSkills.isFragileDestroySpeed(0.25F));
        assertFalse(MiningSkills.isFragileDestroySpeed(-0.01F));
        assertFalse(MiningSkills.isFragileDestroySpeed(0.2501F));
        assertFalse(MiningSkills.isFragileDestroySpeed(Float.NaN));
        assertFalse(MiningSkills.isFragileDestroySpeed(Float.POSITIVE_INFINITY));
    }

    @Test
    void universalHardnessBoundariesAndSoftFamilies() {
        assertEquals(1, MiningSkills.tierForHardness(2.0F));
        assertEquals(2, MiningSkills.tierForHardness(3.5F));
        assertEquals(3, MiningSkills.tierForHardness(5.0F));
        assertEquals(4, MiningSkills.tierForHardness(5.01F));
        assertEquals(Integer.MAX_VALUE, MiningSkills.tierForHardness(-1.0F));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:white_wool"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:white_carpet"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:hay_block"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:glass"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:white_stained_glass"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:oak_slab"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:oak_stairs"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:oak_fence"));
        assertEquals(0, MiningSkills.requiredHarvestTier("minecraft:poppy"));
        assertEquals(Integer.MAX_VALUE, MiningSkills.requiredHarvestTier("minecraft:bedrock"));
        assertEquals(Integer.MAX_VALUE, MiningSkills.requiredHarvestTier("minecraft:end_portal_frame"));
    }

    @Test
    void highestUnlockedTierControlsSpeedAndHardness() {
        SkillDataImpl data = new SkillDataImpl();
        assertEquals(0, MiningSkills.speedTier(data));
        assertEquals(0, MiningSkills.hardnessTier(data));
        data.unlock("mining_speed_1");
        data.unlock("mining_speed_3");
        data.unlock("mining_hardness_2");
        data.unlock("mining_hardness_4");
        assertEquals(3, MiningSkills.speedTier(data));
        assertEquals(4, MiningSkills.hardnessTier(data));
    }

    @Test
    void abilitiesHaveStableIdsCostsAndSelectionBounds() {
        assertEquals("mining_abilities_1", MiningSkills.Ability.TITAN_SLAM.getNodeId());
        assertEquals("mining_abilities_2", MiningSkills.Ability.TELEKINETIC_QUARRY.getNodeId());
        assertEquals("mining_abilities_3", MiningSkills.Ability.RAPID_FISTS.getNodeId());
        assertEquals(4, MiningSkills.Ability.values().length);
        assertEquals("mining_abilities_2", MiningSkills.Ability.TELEKINETIC_ARSENAL.getNodeId());
        assertEquals(2, MiningSkills.Ability.TELEKINETIC_ARSENAL.getRequiredTelekinesisTier());
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY,
                MiningSkills.Ability.byNodeId("mining_abilities_2"));
        assertNull(MiningSkills.Ability.byNodeId("mining_abilities_4"));
        assertEquals(10.0F, MiningSkills.Ability.TITAN_SLAM.getManaCost());
        assertEquals(15.0F, MiningSkills.Ability.TELEKINETIC_QUARRY.getManaCost());
        assertEquals(20.0F, MiningSkills.Ability.RAPID_FISTS.getManaCost());
        assertEquals(35.0F, MiningSkills.Ability.TELEKINETIC_ARSENAL.getManaCost());
        assertEquals(MiningSkills.Ability.TITAN_SLAM, MiningSkills.Ability.bySelection(0));
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY, MiningSkills.Ability.bySelection(1));
        assertEquals(MiningSkills.Ability.RAPID_FISTS, MiningSkills.Ability.bySelection(2));
        assertEquals(MiningSkills.Ability.TELEKINETIC_ARSENAL, MiningSkills.Ability.bySelection(3));
        assertNull(MiningSkills.Ability.bySelection(-1));
        assertNull(MiningSkills.Ability.bySelection(4));
        assertNull(MiningSkills.Ability.byNodeId("mining_speed_1"));
    }

    @Test
    void unifiedTelekinesisNodeGatesEachTier() {
        SkillDataImpl data = new SkillDataImpl();
        data.unlock("mining_abilities_2");
        assertEquals(1, data.getTelekinesisTier());
        assertTrue(MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data));
        assertFalse(MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data));
        data.setTelekinesisTier(2);
        assertTrue(MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data));
    }

    @Test
    void selectionIsClampedAndPersisted() {
        SkillDataImpl data = new SkillDataImpl();
        data.setMiningAbilitySelection(99);
        assertEquals(3, data.getMiningAbilitySelection());
        data.setMiningAbilitySelection(-4);
        assertEquals(0, data.getMiningAbilitySelection());
        data.setMiningAbilitySelection(1);
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(data.serializeNBT());
        assertEquals(1, loaded.getMiningAbilitySelection());
    }
}
