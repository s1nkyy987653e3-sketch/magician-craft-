package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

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
    void syncPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncSkillsS2CPacket.encode(new SyncSkillsS2CPacket(
                    Set.of("root", "mana_root"), 4,
                    Map.of(
                            ExperienceCategory.COMBAT, new CategoryExperience(75.5F, 2),
                            ExperienceCategory.MANA, new CategoryExperience(20.0F, 1),
                            ExperienceCategory.CHARACTER, new CategoryExperience(5.0F, 0),
                            ExperienceCategory.MINING, new CategoryExperience(12.0F, 1))), buffer);
            SyncSkillsS2CPacket decoded = SyncSkillsS2CPacket.decode(buffer);
            assertEquals(Set.of("root", "mana_root"), decoded.getUnlockedSkills());
            assertEquals(4, decoded.getSkillPoints());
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
