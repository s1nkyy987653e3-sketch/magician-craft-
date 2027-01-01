package magiciancraft.network;

import magiciancraft.MagicianCraft;
import magiciancraft.combo.ComboData;
import magiciancraft.skills.SkillData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** Registers the mod channel during common setup. */
public final class SkillNetwork {
    // Bump whenever packet ids or payloads change; old clients must not be
    // allowed to interpret the new keybind/Megalith messages with this schema.
    private static final String PROTOCOL_VERSION = "23";
    private static final long MANA_SYNC_INTERVAL_TICKS = 5L;
    private static SimpleChannel channel;
    private static Consumer<SyncSkillsS2CPacket> clientSyncHandler = packet -> { };
    private static Consumer<SyncManaS2CPacket> clientManaSyncHandler = packet -> { };
    private static Consumer<CombatVisualS2CPacket> clientCombatVisualHandler = packet -> { };
    private static Consumer<MiningVisualS2CPacket> clientMiningVisualHandler = packet -> { };
    private static Consumer<MegalithTargetS2CPacket> clientMegalithTargetHandler = packet -> { };
    private static Consumer<ArsenalStateS2CPacket> clientArsenalStateHandler = packet -> { };
    private static Consumer<SyncManaShieldS2CPacket> clientManaShieldHandler = packet -> { };
    private static Consumer<SyncAbilityCooldownsS2CPacket> clientAbilityCooldownHandler = packet -> { };
    private static Consumer<S2CSyncComboPacket> clientComboSyncHandler = packet -> { };
    private static Consumer<S2CStartApexCinematicPacket> clientApexStartHandler = packet -> { };
    private static Consumer<S2CCompleteApexCinematicPacket> clientApexCompleteHandler = packet -> { };
    private static final Map<UUID, Long> LAST_MANA_SYNC = new HashMap<>();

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
        newChannel.messageBuilder(ToggleManaModeC2SPacket.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ToggleManaModeC2SPacket::encode)
                .decoder(ToggleManaModeC2SPacket::decode)
                .consumerMainThread(ToggleManaModeC2SPacket::handle)
                .add();
        newChannel.messageBuilder(SyncManaS2CPacket.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncManaS2CPacket::encode)
                .decoder(SyncManaS2CPacket::decode)
                .consumerMainThread(SyncManaS2CPacket::handle)
                .add();
        newChannel.messageBuilder(MiningAbilityC2SPacket.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MiningAbilityC2SPacket::encode)
                .decoder(MiningAbilityC2SPacket::decode)
                .consumerMainThread(MiningAbilityC2SPacket::handle)
                .add();
        newChannel.messageBuilder(CombatVisualS2CPacket.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatVisualS2CPacket::encode)
                .decoder(CombatVisualS2CPacket::decode)
                .consumerMainThread(CombatVisualS2CPacket::handle)
                .add();
        newChannel.messageBuilder(MiningVisualS2CPacket.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MiningVisualS2CPacket::encode)
                .decoder(MiningVisualS2CPacket::decode)
                .consumerMainThread(MiningVisualS2CPacket::handle)
                .add();
        newChannel.messageBuilder(ToggleMagicStanceC2SPacket.class, 7, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ToggleMagicStanceC2SPacket::encode)
                .decoder(ToggleMagicStanceC2SPacket::decode)
                .consumerMainThread(ToggleMagicStanceC2SPacket::handle)
                .add();
        newChannel.messageBuilder(FireArsenalC2SPacket.class, 8, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FireArsenalC2SPacket::encode)
                .decoder(FireArsenalC2SPacket::decode)
                .consumerMainThread(FireArsenalC2SPacket::handle)
                .add();
        newChannel.messageBuilder(UpdateRadialWheelC2SPacket.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UpdateRadialWheelC2SPacket::encode)
                .decoder(UpdateRadialWheelC2SPacket::decode)
                .consumerMainThread(UpdateRadialWheelC2SPacket::handle)
                .add();
        newChannel.messageBuilder(CastRadialAbilityC2SPacket.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CastRadialAbilityC2SPacket::encode)
                .decoder(CastRadialAbilityC2SPacket::decode)
                .consumerMainThread(CastRadialAbilityC2SPacket::handle)
                .add();
        newChannel.messageBuilder(UpdateAbilityKeybindC2SPacket.class, 11, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UpdateAbilityKeybindC2SPacket::encode)
                .decoder(UpdateAbilityKeybindC2SPacket::decode)
                .consumerMainThread(UpdateAbilityKeybindC2SPacket::handle)
                .add();
        newChannel.messageBuilder(DoubleJumpC2SPacket.class, 12, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DoubleJumpC2SPacket::encode)
                .decoder(DoubleJumpC2SPacket::decode)
                .consumerMainThread(DoubleJumpC2SPacket::handle)
                .add();
        newChannel.messageBuilder(CastAbilityKeyC2SPacket.class, 13, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CastAbilityKeyC2SPacket::encode)
                .decoder(CastAbilityKeyC2SPacket::decode)
                .consumerMainThread(CastAbilityKeyC2SPacket::handle)
                .add();
        newChannel.messageBuilder(MegalithTargetS2CPacket.class, 14, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MegalithTargetS2CPacket::encode)
                .decoder(MegalithTargetS2CPacket::decode)
                .consumerMainThread(MegalithTargetS2CPacket::handle)
                .add();
        newChannel.messageBuilder(ArsenalStateS2CPacket.class, 15, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArsenalStateS2CPacket::encode)
                .decoder(ArsenalStateS2CPacket::decode)
                .consumerMainThread(ArsenalStateS2CPacket::handle)
                .add();
        newChannel.messageBuilder(CastManaShieldC2SPacket.class, 16, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CastManaShieldC2SPacket::encode)
                .decoder(CastManaShieldC2SPacket::decode)
                .consumerMainThread(CastManaShieldC2SPacket::handle)
                .add();
        newChannel.messageBuilder(SyncManaShieldS2CPacket.class, 17, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncManaShieldS2CPacket::encode)
                .decoder(SyncManaShieldS2CPacket::decode)
                .consumerMainThread(SyncManaShieldS2CPacket::handle)
                .add();
        newChannel.messageBuilder(MeditationC2SPacket.class, 18, NetworkDirection.PLAY_TO_SERVER)
                .encoder(MeditationC2SPacket::encode)
                .decoder(MeditationC2SPacket::decode)
                .consumerMainThread(MeditationC2SPacket::handle)
                .add();
        newChannel.messageBuilder(WispGestureC2SPacket.class, 19, NetworkDirection.PLAY_TO_SERVER)
                .encoder(WispGestureC2SPacket::encode)
                .decoder(WispGestureC2SPacket::decode)
                .consumerMainThread(WispGestureC2SPacket::handle)
                .add();
        newChannel.messageBuilder(SyncAbilityCooldownsS2CPacket.class, 20, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncAbilityCooldownsS2CPacket::encode)
                .decoder(SyncAbilityCooldownsS2CPacket::decode)
                .consumerMainThread(SyncAbilityCooldownsS2CPacket::handle)
                .add();
        newChannel.messageBuilder(S2CSyncComboPacket.class, 21, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncComboPacket::encode)
                .decoder(S2CSyncComboPacket::decode)
                .consumerMainThread(S2CSyncComboPacket::handle)
                .add();
        newChannel.messageBuilder(C2SActivateApexComboPacket.class, 22, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SActivateApexComboPacket::encode)
                .decoder(C2SActivateApexComboPacket::decode)
                .consumerMainThread(C2SActivateApexComboPacket::handle)
                .add();
        newChannel.messageBuilder(S2CStartApexCinematicPacket.class, 23, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CStartApexCinematicPacket::encode)
                .decoder(S2CStartApexCinematicPacket::decode)
                .consumerMainThread(S2CStartApexCinematicPacket::handle)
                .add();
        newChannel.messageBuilder(S2CCompleteApexCinematicPacket.class, 24, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CCompleteApexCinematicPacket::encode)
                .decoder(S2CCompleteApexCinematicPacket::decode)
                .consumerMainThread(S2CCompleteApexCinematicPacket::handle)
                .add();
        channel = newChannel;
    }

    public static SimpleChannel channel() {
        if (channel == null) {
            throw new IllegalStateException("Skill network has not been registered");
        }
        return channel;
    }

    /** Installed by client-only setup; dedicated servers keep no-op defaults. */
    public static void setClientSyncHandler(Consumer<SyncSkillsS2CPacket> handler) {
        clientSyncHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void setClientManaSyncHandler(Consumer<SyncManaS2CPacket> handler) {
        clientManaSyncHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientSync(SyncSkillsS2CPacket packet) {
        clientSyncHandler.accept(packet);
    }

    public static void handleClientManaSync(SyncManaS2CPacket packet) {
        clientManaSyncHandler.accept(packet);
    }

    public static void setClientCombatVisualHandler(Consumer<CombatVisualS2CPacket> handler) {
        clientCombatVisualHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientCombatVisual(CombatVisualS2CPacket packet) {
        clientCombatVisualHandler.accept(packet);
    }

    public static void setClientMiningVisualHandler(Consumer<MiningVisualS2CPacket> handler) {
        clientMiningVisualHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientMiningVisual(MiningVisualS2CPacket packet) {
        clientMiningVisualHandler.accept(packet);
    }

    public static void setClientMegalithTargetHandler(Consumer<MegalithTargetS2CPacket> handler) {
        clientMegalithTargetHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientMegalithTarget(MegalithTargetS2CPacket packet) {
        clientMegalithTargetHandler.accept(packet);
    }

    public static void setClientArsenalStateHandler(Consumer<ArsenalStateS2CPacket> handler) {
        clientArsenalStateHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientArsenalState(ArsenalStateS2CPacket packet) {
        clientArsenalStateHandler.accept(packet);
    }

    public static void setClientManaShieldHandler(Consumer<SyncManaShieldS2CPacket> handler) {
        clientManaShieldHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientManaShield(SyncManaShieldS2CPacket packet) {
        clientManaShieldHandler.accept(packet);
    }

    public static void setClientAbilityCooldownHandler(Consumer<SyncAbilityCooldownsS2CPacket> handler) {
        clientAbilityCooldownHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientAbilityCooldowns(SyncAbilityCooldownsS2CPacket packet) {
        clientAbilityCooldownHandler.accept(packet);
    }

    public static void sync(Player player, SkillData data) {
        if (channel != null && player instanceof ServerPlayer serverPlayer) {
            channel.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new SyncSkillsS2CPacket(data.getUnlockedSkills(), data.getSkillPoints(),
                            data.getAllProgress(), data.getMiningAbilitySelection(), data.getMagicStance(),
                            data.getTelekinesisTier(), data.getRadialWheel(magiciancraft.skills.MagicStance.MINING),
                            data.getRadialWheel(magiciancraft.skills.MagicStance.COMBAT),
                            data.getAbilityKeybinds(), data.getSkillLevels()));
        }
    }

    /** Sends a routine mana update, throttled to one packet per five game ticks. */
    public static void syncMana(Player player, SkillData data) {
        syncMana(player, data, false);
    }

    /** Sends mana state immediately when {@code force} is true. */
    public static void syncMana(Player player, SkillData data, boolean force) {
        if (channel == null || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        long now = serverPlayer.level().getGameTime();
        Long last = LAST_MANA_SYNC.get(serverPlayer.getUUID());
        if (!force && last != null && now - last < MANA_SYNC_INTERVAL_TICKS) {
            return;
        }
        LAST_MANA_SYNC.put(serverPlayer.getUUID(), now);
        channel.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                new SyncManaS2CPacket(data.getCurrentMana(), data.getMaxMana(),
                        data.getManaRegen(), data.isManaActive()));
    }

    /** Sends a visual cue only to the supplied client; no server state is changed. */
    public static void sendCombatVisual(ServerPlayer player, CombatVisualS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends a mining camera cue only; no block or entity state is changed here. */
    public static void sendMiningVisual(ServerPlayer player, MiningVisualS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends the authoritative Megalith marker/phase to its owner only. */
    public static void sendMegalithTarget(ServerPlayer player, MegalithTargetS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends the authoritative Arsenal HUD count to its owner only. */
    public static void sendArsenalState(ServerPlayer player, ArsenalStateS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends the authoritative Mana Shield counter to its owner only. */
    public static void sendManaShield(ServerPlayer player, SyncManaShieldS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends authoritative ability cooldowns to the owning client only. */
    public static void sendAbilityCooldowns(ServerPlayer player,
                                            SyncAbilityCooldownsS2CPacket packet) {
        if (channel != null && player != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void setClientComboSyncHandler(Consumer<S2CSyncComboPacket> handler) {
        clientComboSyncHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientComboSync(S2CSyncComboPacket packet) {
        clientComboSyncHandler.accept(packet);
    }

    public static void setClientApexStartHandler(Consumer<S2CStartApexCinematicPacket> handler) {
        clientApexStartHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientApexCinematicStart(S2CStartApexCinematicPacket packet) {
        clientApexStartHandler.accept(packet);
    }

    public static void setClientApexCompleteHandler(Consumer<S2CCompleteApexCinematicPacket> handler) {
        clientApexCompleteHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void handleClientApexCinematicComplete(S2CCompleteApexCinematicPacket packet) {
        clientApexCompleteHandler.accept(packet);
    }

    /** Sends only a snapshot; clients cannot write this state back to the server. */
    public static void syncCombo(Player player, ComboData data) {
        if (channel != null && player instanceof ServerPlayer serverPlayer && data != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                    new S2CSyncComboPacket(data.getCharge(), data.getTicksSinceSpellDamage(),
                            data.getUnlockedApexElement()));
        }
    }

    /** Sends the local cinematic state only to its owning client. */
    public static void broadcastApexStart(ServerPlayer player,
                                          S2CStartApexCinematicPacket packet) {
        if (channel != null && player != null && packet != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void broadcastApexComplete(ServerPlayer player,
                                             S2CCompleteApexCinematicPacket packet) {
        if (channel != null && player != null && packet != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void clearManaSync(UUID playerId) {
        LAST_MANA_SYNC.remove(playerId);
    }
}
