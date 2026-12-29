package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadialAbilityTest {
    @Test
    void megalithIsACombatWheelAbilityWithoutChangingItsProgressionNode() {
        assertEquals(MagicStance.COMBAT, RadialAbility.MEGALITH.getStance());
        assertEquals("mining_megalith", RadialAbility.MEGALITH.getNodeId());
        assertTrue(RadialAbility.defaultWheel(MagicStance.COMBAT).contains("megalith"));
        assertFalse(RadialAbility.defaultWheel(MagicStance.MINING).contains("megalith"));
        assertTrue(RadialAbility.forStance(MagicStance.COMBAT).contains(RadialAbility.MEGALITH));
        assertFalse(RadialAbility.forStance(MagicStance.MINING).contains(RadialAbility.MEGALITH));
    }

    @Test
    void legacyMiningWheelEntryMovesToCombatOnLoad() {
        CompoundTag tag = new CompoundTag();
        ListTag mining = new ListTag();
        ListTag combat = new ListTag();
        for (int slot = 0; slot < RadialAbility.WHEEL_SLOTS; slot++) {
            mining.add(StringTag.valueOf(slot == 3 ? "megalith" : ""));
            combat.add(StringTag.valueOf(""));
        }
        tag.put("MiningRadialWheel", mining);
        tag.put("CombatRadialWheel", combat);

        SkillDataImpl data = new SkillDataImpl();
        data.deserializeNBT(tag);

        assertFalse(data.getRadialWheel(MagicStance.MINING).contains("megalith"));
        assertEquals("megalith", data.getRadialWheel(MagicStance.COMBAT).get(0));
    }
}
