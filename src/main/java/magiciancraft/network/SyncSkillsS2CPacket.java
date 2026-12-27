package magiciancraft.network;

import magiciancraft.client.network.ClientSkillNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/** Authoritative server-to-client snapshot of the player's skill state. */
public final class SyncSkillsS2CPacket {
    private static final int MAX_SKILLS = 512;

    private final Set<String> unlockedSkills;
    private final int skillPoints;

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints) {
        this.unlockedSkills = Set.copyOf(unlockedSkills);
        this.skillPoints = Math.max(0, skillPoints);
    }

    public Set<String> getUnlockedSkills() {
        return unlockedSkills;
    }

    public int getSkillPoints() {
        return skillPoints;
    }

    public static void encode(SyncSkillsS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.unlockedSkills.size());
        for (String id : packet.unlockedSkills) {
            buffer.writeUtf(id);
        }
        buffer.writeVarInt(packet.skillPoints);
    }

    public static SyncSkillsS2CPacket decode(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_SKILLS) {
            throw new IllegalArgumentException("Invalid skill count: " + size);
        }
        Set<String> unlocked = new HashSet<>();
        for (int i = 0; i < size; i++) {
            unlocked.add(buffer.readUtf(128));
        }
        int points = buffer.readVarInt();
        return new SyncSkillsS2CPacket(unlocked, points);
    }

    /** Called on the client main thread; the client class is loaded only on Dist.CLIENT. */
    public static void handle(SyncSkillsS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSkillNetwork.handleSync(packet.unlockedSkills, packet.skillPoints));
    }
}
