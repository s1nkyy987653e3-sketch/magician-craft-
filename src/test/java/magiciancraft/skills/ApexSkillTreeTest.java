package magiciancraft.skills;

import magiciancraft.combo.ApexComboKeybinds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApexSkillTreeTest {
    @Test
    void apexNodesHaveExactItemCatalystCost() {
        for (SkillNode node : new SkillNode[] {SkillNode.APEX_WIND_SQUALL,
                SkillNode.APEX_WATER_MAELSTROM, SkillNode.APEX_VOID_COLLAPSE}) {
            assertTrue(node.isApex());
            assertEquals(0, node.getCost());
            assertEquals(switch (node) {
                case APEX_WIND_SQUALL -> "W";
                case APEX_WATER_MAELSTROM -> "M";
                case APEX_VOID_COLLAPSE -> "V";
                default -> throw new IllegalArgumentException("not an Apex node");
            }, node.getGlyph());
            assertEquals(3, SkillTree.getDiamondCost(node, 0));
            assertTrue(SkillTree.canUnlock(node, Set.of(SkillTree.ROOT_ID), 0,
                    java.util.Map.of(), 3));
            assertFalse(SkillTree.canUnlock(node, Set.of(SkillTree.ROOT_ID), 0,
                    java.util.Map.of(), 2));
        }
    }

    @Test
    void anyExistingApexUnlockRejectsEveryLaterPurchase() {
        Set<String> wind = Set.of(SkillTree.ROOT_ID, SkillNode.APEX_WIND_SQUALL.getId());
        assertFalse(SkillTree.canUnlock(SkillNode.APEX_WATER_MAELSTROM, wind, 100,
                java.util.Map.of(), 3));
        assertFalse(SkillTree.canUnlock(SkillNode.APEX_VOID_COLLAPSE, wind, 100,
                java.util.Map.of(), 3));

        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(100);
        data.unlock(SkillNode.APEX_WIND_SQUALL.getId());
        data.unlock(SkillNode.APEX_WATER_MAELSTROM.getId());
        data.unlock(SkillNode.APEX_VOID_COLLAPSE.getId());
        assertTrue(data.isUnlocked(SkillNode.APEX_WIND_SQUALL.getId()));
        assertFalse(data.isUnlocked(SkillNode.APEX_WATER_MAELSTROM.getId()));
        assertFalse(data.isUnlocked(SkillNode.APEX_VOID_COLLAPSE.getId()));
        assertEquals(100, data.getSkillPoints());
    }

    @Test
    void malformedMultipleApexSnapshotFailsClosed() {
        Set<String> invalid = Set.of(SkillTree.ROOT_ID, SkillNode.APEX_WIND_SQUALL.getId(),
                SkillNode.APEX_VOID_COLLAPSE.getId());
        assertEquals(2, SkillTree.countApexUnlocks(invalid));
        assertFalse(SkillTree.isUnlocked(SkillNode.APEX_WIND_SQUALL, invalid));
        assertFalse(SkillTree.isUnlocked(SkillNode.APEX_VOID_COLLAPSE, invalid));
        assertFalse(SkillTree.canUnlock(SkillNode.APEX_WATER_MAELSTROM, invalid, 100,
                java.util.Map.of(), 3));
    }

    @Test
    void ordinaryPurchaseCannotGrantApexAttunement() {
        SkillDataImpl data = new SkillDataImpl();
        data.addPoints(100);
        assertFalse(SkillManager.purchase(data, SkillNode.APEX_WIND_SQUALL));
        assertFalse(data.isUnlocked(SkillNode.APEX_WIND_SQUALL.getId()));
        assertEquals(100, data.getSkillPoints());
    }

    @Test
    void ambiguousApexSaveFailsClosedInsteadOfChoosingOne() {
        CompoundTag tag = new CompoundTag();
        ListTag unlocked = new ListTag();
        unlocked.add(StringTag.valueOf(SkillNode.APEX_WIND_SQUALL.getId()));
        unlocked.add(StringTag.valueOf(SkillNode.APEX_VOID_COLLAPSE.getId()));
        tag.put("UnlockedSkills", unlocked);
        SkillDataImpl data = new SkillDataImpl();
        data.deserializeNBT(tag);
        assertFalse(data.isUnlocked(SkillNode.APEX_WIND_SQUALL.getId()));
        assertFalse(data.isUnlocked(SkillNode.APEX_VOID_COLLAPSE.getId()));
        assertEquals(0, SkillTree.countApexUnlocks(data.getUnlockedSkills()));
    }

    @Test
    void apexLevelOnlyConflictAlsoFailsClosed() {
        CompoundTag tag = new CompoundTag();
        ListTag unlocked = new ListTag();
        unlocked.add(StringTag.valueOf(SkillNode.APEX_WIND_SQUALL.getId()));
        tag.put("UnlockedSkills", unlocked);
        CompoundTag levels = new CompoundTag();
        levels.putInt(SkillNode.APEX_VOID_COLLAPSE.getId(), 1);
        tag.put("SkillLevels", levels);
        SkillDataImpl data = new SkillDataImpl();
        data.deserializeNBT(tag);
        assertEquals(0, SkillTree.countApexUnlocks(data.getUnlockedSkills()));
    }

    @Test
    void cloneCopyDropsAmbiguousApexSnapshot() throws ReflectiveOperationException {
        SkillDataImpl source = new SkillDataImpl();
        Field field = SkillDataImpl.class.getDeclaredField("unlockedSkills");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Set<String> rawUnlocks = (Set<String>) field.get(source);
        rawUnlocks.add(SkillNode.APEX_WIND_SQUALL.getId());
        rawUnlocks.add(SkillNode.APEX_VOID_COLLAPSE.getId());

        SkillDataImpl copy = new SkillDataImpl();
        copy.copyFrom(source);
        assertEquals(0, SkillTree.countApexUnlocks(copy.getUnlockedSkills()));
    }

    @Test
    void cloneCopyDropsLevelOnlyApexConflict() throws ReflectiveOperationException {
        SkillDataImpl source = new SkillDataImpl();
        source.unlock(SkillNode.APEX_WIND_SQUALL.getId());
        Field field = SkillDataImpl.class.getDeclaredField("skillLevels");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<String, Integer> rawLevels =
                (java.util.Map<String, Integer>) field.get(source);
        rawLevels.put(SkillNode.APEX_VOID_COLLAPSE.getId(), 1);

        SkillDataImpl copy = new SkillDataImpl();
        copy.copyFrom(source);
        assertEquals(0, SkillTree.countApexUnlocks(copy.getUnlockedSkills()));
    }

    @Test
    void explicitApexUnbindSurvivesNbtReload() {
        SkillDataImpl data = new SkillDataImpl();
        data.setAbilityKeybind(ApexComboKeybinds.ID, 90);
        data.setAbilityKeybind(ApexComboKeybinds.ID, 0);
        CompoundTag saved = data.serializeNBT();

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(saved);
        assertEquals(0, loaded.getAbilityKeybinds().getOrDefault(ApexComboKeybinds.ID, 0));
        assertFalse(loaded.getAbilityKeybinds().containsKey(ApexComboKeybinds.ID));

        loaded.deserializeNBT(saved);
        assertFalse(loaded.getAbilityKeybinds().containsKey(ApexComboKeybinds.ID));
    }

    @Test
    void qaAndResetNeverGrantOrErasePermanentAttunement() {
        SkillDataImpl qa = new SkillDataImpl();
        qa.unlockAll();
        assertFalse(qa.isUnlocked(SkillNode.APEX_WIND_SQUALL.getId()));
        assertFalse(qa.isUnlocked(SkillNode.APEX_WATER_MAELSTROM.getId()));
        assertFalse(qa.isUnlocked(SkillNode.APEX_VOID_COLLAPSE.getId()));

        SkillDataImpl data = new SkillDataImpl();
        data.unlock(SkillNode.APEX_VOID_COLLAPSE.getId());
        data.resetSkills();
        assertTrue(data.isUnlocked(SkillNode.APEX_VOID_COLLAPSE.getId()));
        assertFalse(data.isUnlocked(SkillNode.APEX_WIND_SQUALL.getId()));
    }
}
