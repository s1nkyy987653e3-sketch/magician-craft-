package magiciancraft.mining;

import magiciancraft.skills.SkillDataImpl;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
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
    void miningSpeedPassiveRequiresManaMode() {
        SkillDataImpl data = new SkillDataImpl();
        data.unlock("mining_speed_4");
        assertEquals(1.0F, MiningSkills.speedMultiplier(data));
        data.setManaActive(true);
        assertEquals(1.20F, MiningSkills.speedMultiplier(data));
        data.setCurrentMana(0.0F);
        assertEquals(1.0F, MiningSkills.speedMultiplier(data));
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
        assertEquals("mining_titan_slam", MiningSkills.Ability.TITAN_SLAM.getNodeId());
        assertEquals("mining_telekinesis", MiningSkills.Ability.TELEKINETIC_QUARRY.getNodeId());
        assertEquals("mining_rapid_fists", MiningSkills.Ability.RAPID_FISTS.getNodeId());
        assertEquals("mining_telekinesis", MiningSkills.Ability.TELEKINETIC_ARSENAL.getNodeId());
        assertEquals("mining_megalith", MiningSkills.Ability.MEGALITH.getNodeId());
        assertEquals(5, MiningSkills.Ability.values().length);
        assertEquals(2, MiningSkills.Ability.TELEKINETIC_ARSENAL.getRequiredTelekinesisTier());
        assertEquals(2, MiningSkills.Ability.MEGALITH.getRequiredTelekinesisTier());
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY,
                MiningSkills.Ability.byNodeId("mining_quarry"));
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY,
                MiningSkills.Ability.byNodeId("mining_abilities_2"));
        assertEquals(MiningSkills.Ability.TELEKINETIC_ARSENAL,
                MiningSkills.Ability.byNodeId("mining_abilities_4"));
        assertEquals(10.0F, MiningSkills.Ability.TITAN_SLAM.getManaCost());
        assertEquals(15.0F, MiningSkills.Ability.TELEKINETIC_QUARRY.getManaCost());
        assertEquals(20.0F, MiningSkills.Ability.RAPID_FISTS.getManaCost());
        assertEquals(35.0F, MiningSkills.Ability.TELEKINETIC_ARSENAL.getManaCost());
        assertEquals(40.0F, MiningSkills.Ability.MEGALITH.getManaCost());
        assertEquals(MiningSkills.Ability.TITAN_SLAM, MiningSkills.Ability.bySelection(0));
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY, MiningSkills.Ability.bySelection(1));
        assertEquals(MiningSkills.Ability.RAPID_FISTS, MiningSkills.Ability.bySelection(2));
        assertEquals(MiningSkills.Ability.TELEKINETIC_ARSENAL, MiningSkills.Ability.bySelection(3));
        assertEquals(MiningSkills.Ability.MEGALITH, MiningSkills.Ability.bySelection(4));
        assertNull(MiningSkills.Ability.bySelection(-1));
        assertNull(MiningSkills.Ability.bySelection(5));
        assertNull(MiningSkills.Ability.byNodeId("mining_speed_1"));
    }

    @Test
    void sharedTelekinesisLookupUsesThePurchasedLevel() {
        assertNull(MiningSkills.Ability.byNodeId("mining_telekinesis"));
        SkillDataImpl data = new SkillDataImpl();
        data.unlock("mining_telekinesis");
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY,
                MiningSkills.Ability.byNodeId("mining_telekinesis", data));
        data.unlock("mining_telekinesis");
        assertEquals(MiningSkills.Ability.TELEKINETIC_ARSENAL,
                MiningSkills.Ability.byNodeId("mining_telekinesis", data));
        assertEquals(MiningSkills.Ability.TELEKINETIC_QUARRY,
                MiningSkills.Ability.byNodeId("mining_quarry", data));
    }

    @Test
    void explicitMiningChainUnlocksIndependently() {
        SkillDataImpl data = new SkillDataImpl();
        assertFalse(MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data));
        data.unlock("mining_quarry");
        assertEquals(1, data.getTelekinesisTier());
        assertTrue(MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data));
        assertFalse(MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data));
        assertFalse(MiningSkills.Ability.MEGALITH.isUnlocked(data));

        data.unlock("mining_arsenal");
        assertEquals(2, data.getTelekinesisTier());
        assertTrue(MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data));
        assertFalse(MiningSkills.Ability.MEGALITH.isUnlocked(data));

        data.unlock("mining_megalith");
        assertEquals(3, data.getTelekinesisTier());
        assertTrue(MiningSkills.Ability.MEGALITH.isUnlocked(data));
    }

    @Test
    void legacyUnifiedTierMigratesToTheExplicitChain() {
        SkillDataImpl data = new SkillDataImpl();
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("mining_abilities_2"));
        tag.put("UnlockedSkills", ids);
        tag.putInt("TelekinesisTier", 2);
        data.deserializeNBT(tag);

        assertEquals(2, data.getTelekinesisTier());
        assertTrue(data.isUnlocked("mining_quarry"));
        assertTrue(data.isUnlocked("mining_arsenal"));
        assertFalse(data.isUnlocked("mining_megalith"));
        assertFalse(data.getUnlockedSkills().contains("mining_abilities_2"));
    }

    @Test
    void telekinesisExclusionsDoNotRejectSolidGrassOrSnowBlocks() {
        assertTrue(MiningSkills.isNonTerrainId("minecraft:grass"));
        assertTrue(MiningSkills.isNonTerrainId("minecraft:tall_grass"));
        assertTrue(MiningSkills.isNonTerrainId("minecraft:torch"));
        assertTrue(MiningSkills.isNonTerrainId("minecraft:snow"));
        assertTrue(MiningSkills.isNonTerrainId("minecraft:water"));
        assertFalse(MiningSkills.isNonTerrainId("minecraft:grass_block"));
        assertFalse(MiningSkills.isNonTerrainId("minecraft:snow_block"));
        assertFalse(MiningSkills.isNonTerrainId("minecraft:stone"));
    }

    @Test
    void abilityBalanceAndMegalithSafetyConstantsAreExplicit() {
        assertEquals(35.0F, TelekineticArsenalManager.ACTIVATION_MANA_COST);
        assertEquals(400, TelekineticArsenalManager.COOLDOWN_TICKS);
        assertEquals(40.0F, TelekineticMegalithManager.MANA_COST);
        assertEquals(300, TelekineticMegalithManager.COOLDOWN_TICKS);
        assertEquals(80, TelekineticMegalithManager.STUN_DURATION_TICKS);
        assertEquals(18.0D, TelekineticMegalithManager.LANDING_RANGE);
        assertEquals(3.0F, TelekineticMegalithManager.VISUAL_SCALE);
        assertEquals(10, magiciancraft.skills.SkillNode.MINING_MEGALITH.getCost());
    }

    @Test
    void selectionIsClampedAndPersisted() {
        SkillDataImpl data = new SkillDataImpl();
        data.setMiningAbilitySelection(99);
        assertEquals(4, data.getMiningAbilitySelection());
        data.setMiningAbilitySelection(-4);
        assertEquals(0, data.getMiningAbilitySelection());
        data.setMiningAbilitySelection(4);
        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(data.serializeNBT());
        assertEquals(4, loaded.getMiningAbilitySelection());
    }
}
