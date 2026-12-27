package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    void syncPacketRoundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SyncSkillsS2CPacket.encode(new SyncSkillsS2CPacket(
                    Set.of("root", "mana_root"), 4,
                    Map.of(ExperienceCategory.COMBAT, new CategoryExperience(75.5F, 2))), buffer);
            SyncSkillsS2CPacket decoded = SyncSkillsS2CPacket.decode(buffer);
            assertEquals(Set.of("root", "mana_root"), decoded.getUnlockedSkills());
            assertEquals(4, decoded.getSkillPoints());
            assertEquals(new CategoryExperience(75.5F, 2),
                    decoded.getProgress(ExperienceCategory.COMBAT));
        } finally {
            buffer.release();
        }
    }
}
