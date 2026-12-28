package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillPacketTest {
    @Test
    void unlockPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            UnlockSkillC2SPacket.encode(new UnlockSkillC2SPacket("mana_max_1"), buffer);
            assertEquals("mana_max_1", UnlockSkillC2SPacket.decode(buffer).getSkillId());
        } finally {
            buffer.release();
        }
    }

    @Test
    void miningActionPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MiningAbilityC2SPacket.encode(new MiningAbilityC2SPacket(
                    MiningAbilityC2SPacket.Action.CYCLE), buffer);
            assertEquals(MiningAbilityC2SPacket.Action.CYCLE,
                    MiningAbilityC2SPacket.decode(buffer).getAction());
        } finally {
            buffer.release();
        }
    }

    @Test
    void manaPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncManaS2CPacket.encode(new SyncManaS2CPacket(45.0F, 50.0F, 2.0F, true), buffer);
            SyncManaS2CPacket decoded = SyncManaS2CPacket.decode(buffer);
            assertEquals(45.0F, decoded.getCurrentMana());
            assertEquals(50.0F, decoded.getMaxMana());
            assertEquals(2.0F, decoded.getManaRegen());
            assertTrue(decoded.isManaActive());
        } finally {
            buffer.release();
        }
    }

    @Test
    void combatVisualPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            CombatVisualS2CPacket.encode(new CombatVisualS2CPacket(
                    CombatVisualS2CPacket.Kind.SLAM_IMPACT, 0.8F), buffer);
            CombatVisualS2CPacket decoded = CombatVisualS2CPacket.decode(buffer);
            assertEquals(CombatVisualS2CPacket.Kind.SLAM_IMPACT, decoded.getKind());
            assertEquals(0.8F, decoded.getStrength());
        } finally {
            buffer.release();
        }
    }

    @Test
    void miningVisualPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MiningVisualS2CPacket.encode(new MiningVisualS2CPacket(
                    MiningVisualS2CPacket.Kind.TITAN_SLAM, 0.35F), buffer);
            MiningVisualS2CPacket decoded = MiningVisualS2CPacket.decode(buffer);
            assertEquals(MiningVisualS2CPacket.Kind.TITAN_SLAM, decoded.getKind());
            assertEquals(0.35F, decoded.getStrength());
        } finally {
            buffer.release();
        }
    }

    @Test
    void arsenalFireIntentHasNoClientPayload() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            FireArsenalC2SPacket.encode(new FireArsenalC2SPacket(), buffer);
            assertEquals(0, buffer.readableBytes());
            FireArsenalC2SPacket.decode(buffer);
        } finally {
            buffer.release();
        }
    }

    @Test
    void radialUpdateAndCastPacketsRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            List<String> wheel = new ArrayList<>(RadialAbility.defaultWheel(MagicStance.MINING));
            wheel.set(7, "rapid_fists");
            UpdateRadialWheelC2SPacket.encode(
                    new UpdateRadialWheelC2SPacket(MagicStance.MINING, wheel), buffer);
            UpdateRadialWheelC2SPacket update = UpdateRadialWheelC2SPacket.decode(buffer);
            assertEquals(MagicStance.MINING, update.getStance());
            assertEquals(wheel, update.getWheel());
            CastRadialAbilityC2SPacket.encode(new CastRadialAbilityC2SPacket(7), buffer);
            assertEquals(7, CastRadialAbilityC2SPacket.decode(buffer).getSlot());
        } finally {
            buffer.release();
        }
    }

    @Test
    void syncPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncSkillsS2CPacket.encode(new SyncSkillsS2CPacket(
                    Set.of("root", "mana_root"), 4,
                    Map.of(
                            ExperienceCategory.COMBAT, new CategoryExperience(75.5F, 2),
                            ExperienceCategory.MANA, new CategoryExperience(20.0F, 1),
                            ExperienceCategory.CHARACTER, new CategoryExperience(5.0F, 0),
                            ExperienceCategory.MINING, new CategoryExperience(12.0F, 1)), 2,
                    MagicStance.COMBAT), buffer);
            SyncSkillsS2CPacket decoded = SyncSkillsS2CPacket.decode(buffer);
            assertEquals(Set.of("root", "mana_root"), decoded.getUnlockedSkills());
            assertEquals(4, decoded.getSkillPoints());
            assertEquals(2, decoded.getMiningAbilitySelection());
            assertEquals(MagicStance.COMBAT, decoded.getMagicStance());
            for (ExperienceCategory category : ExperienceCategory.values()) {
                assertEquals(new CategoryExperience(
                        switch (category) {
                            case COMBAT -> 75.5F;
                            case MANA -> 20.0F;
                            case CHARACTER -> 5.0F;
                            case MINING -> 12.0F;
                        }, switch (category) {
                            case COMBAT -> 2;
                            case MANA, MINING -> 1;
                            case CHARACTER -> 0;
                        }), decoded.getProgress(category));
            }
        } finally {
            buffer.release();
        }
    }
}
