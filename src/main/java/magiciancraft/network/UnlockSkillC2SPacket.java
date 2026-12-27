package magiciancraft.network;

import magiciancraft.skills.SkillManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/** Client request containing only a skill id; all validation happens on the server. */
public final class UnlockSkillC2SPacket {
    private static final int MAX_ID_LENGTH = 128;

    private final String skillId;

    public UnlockSkillC2SPacket(String skillId) {
        this.skillId = Objects.requireNonNull(skillId, "skillId");
        if (skillId.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Skill id is too long");
        }
    }

    public String getSkillId() {
        return skillId;
    }

    public static void encode(UnlockSkillC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.skillId, MAX_ID_LENGTH);
    }

    public static UnlockSkillC2SPacket decode(FriendlyByteBuf buffer) {
        return new UnlockSkillC2SPacket(buffer.readUtf(MAX_ID_LENGTH));
    }

    /** Called on the server main thread by SimpleChannel.consumerMainThread. */
    public static void handle(UnlockSkillC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            SkillManager.unlock(sender, packet.skillId);
        }
    }
}
