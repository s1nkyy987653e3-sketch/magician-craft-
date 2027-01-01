package magiciancraft.network;

import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import net.minecraft.core.BlockPos;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
                            ExperienceCategory.MINING, new CategoryExperience(12.0F, 1),
                            ExperienceCategory.MAGIC, new CategoryExperience(33.0F, 2)), 2,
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
                            case MAGIC -> 33.0F;
                        }, switch (category) {
                            case COMBAT, MAGIC -> 2;
                            case MANA, MINING -> 1;
                            case CHARACTER -> 0;
                        }), decoded.getProgress(category));
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void abilityKeybindPacketRoundTripAndBounds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            UpdateAbilityKeybindC2SPacket.encode(new UpdateAbilityKeybindC2SPacket("dash", 65), buffer);
            UpdateAbilityKeybindC2SPacket decoded = UpdateAbilityKeybindC2SPacket.decode(buffer);
            assertEquals("dash", decoded.getAbilityId());
            assertEquals(65, decoded.getKeyCode());
            assertEquals(0, buffer.readableBytes());
            assertThrows(IllegalArgumentException.class,
                    () -> new UpdateAbilityKeybindC2SPacket("dash", 65536));
            CastAbilityKeyC2SPacket.encode(new CastAbilityKeyC2SPacket(65), buffer);
            assertEquals(65, CastAbilityKeyC2SPacket.decode(buffer).getKeyCode());
        } finally {
            buffer.release();
        }
    }

    @Test
    void syncPacketRoundTripsWheelsAndPhysicalKeybinds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            List<String> miningWheel = new ArrayList<>(RadialAbility.defaultWheel(MagicStance.MINING));
            miningWheel.set(7, "megalith");
            List<String> combatWheel = new ArrayList<>(RadialAbility.defaultWheel(MagicStance.COMBAT));
            combatWheel.set(7, "dash");
            Map<String, Integer> keybinds = Map.of("dash", 65, "flight", 66);
            SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                    Set.of("root", "char_dash", "char_double_jump", "char_flight",
                            "mining_quarry", "mining_arsenal"), 7, Map.of(), 4,
                    MagicStance.COMBAT, 2, miningWheel, combatWheel, keybinds);
            SyncSkillsS2CPacket.encode(packet, buffer);
            SyncSkillsS2CPacket decoded = SyncSkillsS2CPacket.decode(buffer);
            assertEquals(4, decoded.getMiningAbilitySelection());
            assertEquals(MagicStance.COMBAT, decoded.getMagicStance());
            assertEquals(2, decoded.getTelekinesisTier());
            assertEquals(miningWheel, decoded.getRadialWheel(MagicStance.MINING));
            assertEquals(combatWheel, decoded.getRadialWheel(MagicStance.COMBAT));
            assertEquals(keybinds, decoded.getAbilityKeybinds());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void syncPacketRoundTripsConsolidatedLevelsAndCanonicalIds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Map<String, Integer> levels = Map.of("mana_shield", 3, "mining_telekinesis", 2);
            SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                    Set.of("root", "mana_root", "mana_shield", "mining_root", "mining_telekinesis"),
                    9, Map.of(), 0, MagicStance.MINING, 2,
                    RadialAbility.defaultWheel(MagicStance.MINING),
                    RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of(), levels);
            SyncSkillsS2CPacket.encode(packet, buffer);
            SyncSkillsS2CPacket decoded = SyncSkillsS2CPacket.decode(buffer);
            assertEquals(levels, decoded.getSkillLevels());
            assertTrue(decoded.getUnlockedSkills().contains("mana_shield"));
            assertTrue(decoded.getUnlockedSkills().contains("mining_telekinesis"));
            assertFalse(decoded.getUnlockedSkills().contains("mana_shield_1"));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void syncPacketRoundTripsDedicatedApexKeybind() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Map<String, Integer> keybinds = Map.of(ApexComboKeybinds.ID,
                    ApexComboKeybinds.DEFAULT_KEY_CODE);
            SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                    Set.of("root", "apex_wind_squall"), 0, Map.of(), 0,
                    MagicStance.COMBAT, 0, RadialAbility.defaultWheel(MagicStance.MINING),
                    RadialAbility.defaultWheel(MagicStance.COMBAT), keybinds);
            SyncSkillsS2CPacket.encode(packet, buffer);
            assertEquals(keybinds, SyncSkillsS2CPacket.decode(buffer).getAbilityKeybinds());
        } finally {
            buffer.release();
        }
    }

    @Test
    void syncPacketDropsAmbiguousApexSnapshot() {
        SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                Set.of("root", "apex_wind_squall", "apex_void_collapse"), 0);
        assertTrue(packet.getUnlockedSkills().contains("root"));
        assertFalse(packet.getUnlockedSkills().contains("apex_wind_squall"));
        assertFalse(packet.getUnlockedSkills().contains("apex_void_collapse"));
    }

    @Test
    void legacySnapshotInfersTheConsolidatedTelekinesisLevel() {
        SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                Set.of("mining_quarry", "mining_arsenal"), 0);
        assertEquals(2, packet.getSkillLevels().get("mining_telekinesis").intValue());
        assertTrue(packet.getUnlockedSkills().contains("mining_telekinesis"));
        assertFalse(packet.getUnlockedSkills().contains("mining_arsenal"));
    }

    @Test
    void megalithSnapshotRetainsLegacyTierThree() {
        SyncSkillsS2CPacket packet = new SyncSkillsS2CPacket(
                Set.of("mining_megalith", "mining_quarry", "mining_arsenal"), 0);
        assertEquals(3, packet.getTelekinesisTier());
        assertEquals(2, packet.getSkillLevels().get("mining_telekinesis").intValue());
    }

    @Test
    void megalithPacketRoundTripConsumesInactivePayload() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MegalithTargetS2CPacket active = new MegalithTargetS2CPacket(
                    true, new BlockPos(12, 64, -8), MegalithTargetS2CPacket.Phase.GLIDING);
            MegalithTargetS2CPacket.encode(active, buffer);
            MegalithTargetS2CPacket decoded = MegalithTargetS2CPacket.decode(buffer);
            assertTrue(decoded.isActive());
            assertEquals(new BlockPos(12, 64, -8), decoded.getLandingPos());
            assertEquals(MegalithTargetS2CPacket.Phase.GLIDING, decoded.getPhase());

            MegalithTargetS2CPacket.encode(MegalithTargetS2CPacket.inactive(), buffer);
            MegalithTargetS2CPacket inactive = MegalithTargetS2CPacket.decode(buffer);
            assertFalse(inactive.isActive());
            assertNull(inactive.getLandingPos());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void manaShieldPacketsRoundTripAndValidateCharges() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            CastManaShieldC2SPacket.encode(new CastManaShieldC2SPacket(), buffer);
            CastManaShieldC2SPacket.decode(buffer);
            assertEquals(0, buffer.readableBytes());

            SyncManaShieldS2CPacket.encode(new SyncManaShieldS2CPacket(true, 4, 5), buffer);
            SyncManaShieldS2CPacket decoded = SyncManaShieldS2CPacket.decode(buffer);
            assertTrue(decoded.isActive());
            assertEquals(4, decoded.getCharges());
            assertEquals(5, decoded.getMaxCharges());

            SyncManaShieldS2CPacket.encode(SyncManaShieldS2CPacket.inactive(), buffer);
            SyncManaShieldS2CPacket inactive = SyncManaShieldS2CPacket.decode(buffer);
            assertFalse(inactive.isActive());
            assertEquals(0, inactive.getCharges());
            assertEquals(0, inactive.getMaxCharges());
            assertEquals(0, buffer.readableBytes());
            assertThrows(IllegalArgumentException.class,
                    () -> new SyncManaShieldS2CPacket(false, 1, 5));
            assertThrows(IllegalArgumentException.class,
                    () -> new SyncManaShieldS2CPacket(true, 6, 5));
        } finally {
            buffer.release();
        }
    }

    @Test
    void arsenalStatePacketRoundTripAndBounds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ArsenalStateS2CPacket.encode(new ArsenalStateS2CPacket(true, 4), buffer);
            ArsenalStateS2CPacket decoded = ArsenalStateS2CPacket.decode(buffer);
            assertTrue(decoded.isActive());
            assertEquals(4, decoded.getRemaining());
            assertEquals(0, buffer.readableBytes());

            ArsenalStateS2CPacket.encode(ArsenalStateS2CPacket.inactive(), buffer);
            ArsenalStateS2CPacket inactive = ArsenalStateS2CPacket.decode(buffer);
            assertFalse(inactive.isActive());
            assertEquals(0, inactive.getRemaining());
            assertEquals(0, buffer.readableBytes());
            assertThrows(IllegalArgumentException.class,
                    () -> new ArsenalStateS2CPacket(true, 6));
            assertThrows(IllegalArgumentException.class,
                    () -> new ArsenalStateS2CPacket(false, 1));
        } finally {
            buffer.release();
        }
    }

    @Test
    void wispGesturePacketRoundTripAndBounds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            WispGestureC2SPacket.encode(new WispGestureC2SPacket(
                    WispGestureC2SPacket.Gesture.DOUBLE_TAP), buffer);
            assertEquals(WispGestureC2SPacket.Gesture.DOUBLE_TAP,
                    WispGestureC2SPacket.decode(buffer).getGesture());
            assertEquals(0, buffer.readableBytes());
            buffer.writeVarInt(99);
            assertThrows(IllegalArgumentException.class,
                    () -> WispGestureC2SPacket.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void abilityCooldownPacketRoundTripAndBounds() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Map<String, SyncAbilityCooldownsS2CPacket.Cooldown> values = Map.of(
                    "dash", new SyncAbilityCooldownsS2CPacket.Cooldown(12, 20),
                    "light_orb", new SyncAbilityCooldownsS2CPacket.Cooldown(0, 40));
            SyncAbilityCooldownsS2CPacket.encode(
                    new SyncAbilityCooldownsS2CPacket(values), buffer);
            SyncAbilityCooldownsS2CPacket decoded = SyncAbilityCooldownsS2CPacket.decode(buffer);
            assertEquals(values, decoded.getCooldowns());
            assertEquals(0, buffer.readableBytes());
            assertThrows(IllegalArgumentException.class,
                    () -> new SyncAbilityCooldownsS2CPacket.Cooldown(21, 20));
            assertThrows(IllegalArgumentException.class,
                    () -> new SyncAbilityCooldownsS2CPacket.Cooldown(-1, 20));
        } finally {
            buffer.release();
        }
    }
}
