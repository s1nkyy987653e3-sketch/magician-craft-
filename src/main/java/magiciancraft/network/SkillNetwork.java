package magiciancraft.network;

import magiciancraft.MagicianCraft;
import magiciancraft.skills.SkillData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Objects;
import java.util.function.Consumer;

/** Registers the mod channel during common setup. */
public final class SkillNetwork {
    private static final String PROTOCOL_VERSION = "2";
    private static SimpleChannel channel;
    private static Consumer<SyncSkillsS2CPacket> clientSyncHandler = packet -> { };

    private SkillNetwork() {
    }

    public static void register() {
        if (channel != null) {
            return;
        }
        SimpleChannel newChannel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(MagicianCraft.MODID, "skills"),
                () -> PROTOCOL_VERSION,
                version -> PROTOCOL_VERSION.equals(version),
                version -> PROTOCOL_VERSION.equals(version));

        newChannel.messageBuilder(UnlockSkillC2SPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UnlockSkillC2SPacket::encode)
                .decoder(UnlockSkillC2SPacket::decode)
                .consumerMainThread(UnlockSkillC2SPacket::handle)
                .add();
        newChannel.messageBuilder(SyncSkillsS2CPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncSkillsS2CPacket::encode)
                .decoder(SyncSkillsS2CPacket::decode)
                .consumerMainThread(SyncSkillsS2CPacket::handle)
                .add();
        channel = newChannel;
    }

    public static SimpleChannel channel() {
        if (channel == null) {
            throw new IllegalStateException("Skill network has not been registered");
        }
        return channel;
    }

    /** Installed by the client-only setup; dedicated servers keep the no-op default. */
    public static void setClientSyncHandler(Consumer<SyncSkillsS2CPacket> handler) {
        clientSyncHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientSync(SyncSkillsS2CPacket packet) {
        clientSyncHandler.accept(packet);
    }

    public static void sync(Player player, SkillData data) {
        if (channel != null && player instanceof ServerPlayer serverPlayer) {
            channel.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new SyncSkillsS2CPacket(data.getUnlockedSkills(), data.getSkillPoints(), data.getAllProgress()));
        }
    }
}
