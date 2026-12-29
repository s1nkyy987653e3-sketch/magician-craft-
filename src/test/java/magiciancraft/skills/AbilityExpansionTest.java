package magiciancraft.skills;

import io.netty.buffer.Unpooled;
import magiciancraft.mining.MegalithShape;
import magiciancraft.network.MeditationC2SPacket;
import magiciancraft.network.MegalithTargetS2CPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityExpansionTest {
    @Test
    void pureBalanceHelpersCoverEveryTier() {
        assertEquals(0, AbilityMath.lightOrbCount(0));
        assertEquals(1, AbilityMath.lightOrbCount(1));
        assertEquals(3, AbilityMath.lightOrbCount(2));
        assertEquals(5, AbilityMath.lightOrbCount(3));
        assertEquals(5, AbilityMath.lightOrbCount(99));
        assertEquals(50.0F, AbilityMath.meditationAmount(1));
        assertEquals(100.0F, AbilityMath.meditationAmount(2));
        assertEquals(250.0F, AbilityMath.meditationAmount(3));
        assertEquals(0.0F, AbilityMath.meditationAmount(0));
        assertEquals(100, AbilityMath.remainingCooldown(10, 10, 100));
        assertEquals(0, AbilityMath.remainingCooldown(10, 110, 100));
    }

    @Test
    void megalithShapesUseTheSelectedFootprint() {
        MegalithShape first = MegalithShape.forTier(1);
        assertEquals(3, first.getWidth());
        assertEquals(3, first.getDepth());
        assertEquals(3.0D, first.getThickness());
        assertEquals(-1, first.getMinX());
        assertEquals(1, first.getMaxX());
        assertTrue(first.isBorder(-1, 0));
        assertFalse(first.isBorder(0, 0));

        MegalithShape second = MegalithShape.forTier(2);
        assertEquals(5, second.getWidth());
        assertEquals(4, second.getDepth());
        assertEquals(1.5D, second.getThickness());
        assertEquals(-2, second.getMinX());
        assertEquals(2, second.getMaxX());
        assertEquals(-2, second.getMinZ());
        assertEquals(1, second.getMaxZ());
        assertEquals(7, second.getStunWidth());
        assertEquals(6, second.getStunDepth());
    }

    @Test
    void legacyExpansionIdsMigrateToPurchasedLevelsWithoutDuplicateWidgets() {
        CompoundTag tag = new CompoundTag();
        ListTag ids = new ListTag();
        for (String id : new String[] {"mana_meditation_3", "mana_light_orb_2",
                "mining_megalith_2"}) {
            ids.add(StringTag.valueOf(id));
        }
        tag.put("UnlockedSkills", ids);
        SkillDataImpl data = new SkillDataImpl();
        data.deserializeNBT(tag);

        assertEquals(3, data.getSkillLevel("mana_meditation"));
        assertEquals(2, data.getSkillLevel("mana_light_orb"));
        assertEquals(2, data.getSkillLevel("mining_megalith"));
        assertEquals(2, data.getSkillLevel("mining_telekinesis"));
        assertFalse(data.getUnlockedSkills().contains("mana_meditation_3"));
        assertFalse(data.getUnlockedSkills().contains("mana_light_orb_2"));
        assertFalse(data.getUnlockedSkills().contains("mining_megalith_2"));
        assertEquals(1, SkillNode.all().stream()
                .filter(node -> node == SkillNode.MANA_MEDITATION).count());
        assertEquals(1, SkillNode.all().stream()
                .filter(node -> node == SkillNode.MANA_LIGHT_ORB).count());
        assertEquals(1, SkillNode.all().stream()
                .filter(node -> node == SkillNode.MINING_MEGALITH).count());
    }

    @Test
    void consolidatedExpansionPurchasesSequentialLevels() {
        SkillDataImpl data = new SkillDataImpl();
        data.unlock("mana_root");
        data.unlock("mana_meditation");
        data.unlock("mana_meditation");
        data.unlock("mana_meditation");
        assertEquals(3, data.getSkillLevel("mana_meditation"));
        data.unlock("mana_light_orb");
        data.unlock("mana_light_orb");
        assertEquals(2, data.getSkillLevel("mana_light_orb"));

        data.unlock("mining_root");
        data.unlock("mining_telekinesis");
        data.unlock("mining_telekinesis");
        data.unlock("mining_megalith");
        data.unlock("mining_megalith");
        assertEquals(2, data.getSkillLevel("mining_megalith"));
        assertEquals(2, data.getSkillLevel("mining_telekinesis"));
    }

    @Test
    void stanceIndependentAbilitiesKeepEightSlotWheels() {
        assertTrue(RadialAbility.MEDITATION.isValidForStance(MagicStance.MINING));
        assertTrue(RadialAbility.MEDITATION.isValidForStance(MagicStance.COMBAT));
        assertTrue(RadialAbility.LIGHT_ORB.isValidForStance(MagicStance.MINING));
        assertTrue(RadialAbility.LIGHT_ORB.isValidForStance(MagicStance.COMBAT));
        assertEquals(8, RadialAbility.defaultWheel(MagicStance.COMBAT).size());
        assertEquals(8, RadialAbility.defaultWheel(MagicStance.MINING).size());
        assertTrue(RadialAbility.forStance(MagicStance.COMBAT).contains(RadialAbility.MEDITATION));
        assertTrue(RadialAbility.forStance(MagicStance.COMBAT).contains(RadialAbility.LIGHT_ORB));
    }

    @Test
    void meditationAndMegalithPacketsRoundTripTheirServerOwnedState() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MeditationC2SPacket.encode(new MeditationC2SPacket(
                    MeditationC2SPacket.Action.START), buffer);
            assertEquals(MeditationC2SPacket.Action.START,
                    MeditationC2SPacket.decode(buffer).getAction());

            MegalithTargetS2CPacket packet = new MegalithTargetS2CPacket(
                    true, new BlockPos(4, 70, -3),
                    MegalithTargetS2CPacket.Phase.SCALING, 2);
            MegalithTargetS2CPacket.encode(packet, buffer);
            MegalithTargetS2CPacket decoded = MegalithTargetS2CPacket.decode(buffer);
            assertEquals(2, decoded.getTier());
            assertEquals(MegalithTargetS2CPacket.Phase.SCALING, decoded.getPhase());
            assertEquals(new BlockPos(4, 70, -3), decoded.getLandingPos());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
