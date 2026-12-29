package magiciancraft.mana;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.MeditationEffectEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.AbilityMath;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative three-second Meditation channel. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class MeditationManager {
    public static final int DURATION_TICKS = 60;
    public static final int COOLDOWN_TICKS = 100;
    public static final double LEVITATION_BLOCKS = 0.5D;
    private static final double LIFT_PER_TICK = LEVITATION_BLOCKS / 20.0D;
    private static final double MAX_HORIZONTAL_VELOCITY_SQR = 0.005D;

    private static final Map<UUID, MeditationState> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CAST = new ConcurrentHashMap<>();

    private MeditationManager() {
    }

    public static int getTier(SkillData data) {
        return data == null ? 0 : AbilityMath.clampTier(data.getSkillLevel("mana_meditation"), 3);
    }

    public static float getAmount(int tier) {
        return AbilityMath.meditationAmount(tier);
    }

    public static boolean isActive(ServerPlayer player) {
        return player != null && ACTIVE.containsKey(player.getUUID());
    }

    /** Wheel/keybind activation toggles an existing channel. */
    public static boolean activate(ServerPlayer player, SkillData data) {
        if (player == null) {
            return false;
        }
        if (ACTIVE.containsKey(player.getUUID())) {
            return cancel(player, false);
        }
        if (!validPlayer(player) || data == null || getTier(data) <= 0
                || isOnCooldown(player)) {
            return false;
        }
        Vec3 movement = player.getDeltaMovement();
        if (!player.onGround() || movement.horizontalDistanceSqr() > MAX_HORIZONTAL_VELOCITY_SQR
                || !(player.level() instanceof ServerLevel level)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.meditation_stationary"), true);
            return false;
        }

        MeditationState state = new MeditationState(player, level, getTier(data));
        ACTIVE.put(player.getUUID(), state);
        if (!spawnEffect(state)) {
            ACTIVE.remove(player.getUUID(), state);
            return false;
        }
        LAST_CAST.put(player.getUUID(), level.getGameTime());
        state.previousPose = player.getForcedPose();
        state.previousEntityPose = player.getPose();
        state.previousNoGravity = player.isNoGravity();
        player.setForcedPose(Pose.CROUCHING);
        player.setPose(Pose.CROUCHING);
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        updateEffect(state);
        player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6F, 1.25F);
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.meditation_started"), true);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    /** Explicit cancellation intent used by the client movement guard. */
    public static boolean cancel(ServerPlayer player, boolean naturalCompletion) {
        if (player == null) {
            return false;
        }
        MeditationState state = ACTIVE.remove(player.getUUID());
        if (state == null) {
            return false;
        }
        restorePlayer(player, state);
        if (state.effect != null) {
            state.effect.discard();
            state.effect = null;
        }
        flush(player, state);
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data != null) {
            SkillNetwork.syncMana(player, data, true);
        }
        if (!naturalCompletion) {
            player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.45F, 1.1F);
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.meditation_cancelled"), true);
        }
        return true;
    }

    private static boolean spawnEffect(MeditationState state) {
        MeditationEffectEntity effect = new MeditationEffectEntity(
                MagicianEffectEntities.MEDITATION.get(), state.level);
        state.effect = effect;
        updateEffect(state);
        return state.level.addFreshEntity(effect);
    }

    private static void updateEffect(MeditationState state) {
        if (state.effect == null) {
            return;
        }
        ServerPlayer player = currentPlayer(state);
        if (player == null) {
            return;
        }
        state.effect.setPos(player.getX(), player.getY() + 0.55D, player.getZ());
        state.effect.setDeltaMovement(Vec3.ZERO);
        state.effect.hurtMarked = true;
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        MeditationState state = ACTIVE.get(player.getUUID());
        if (state == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (!validPlayer(player) || data == null || getTier(data) <= 0
                || state.level != player.level()) {
            cancel(player, false);
            return;
        }
        // Mouse look and tiny physics/breathing corrections are not movement
        // intent. Only meaningful horizontal velocity cancels the channel.
        if (player.getDeltaMovement().horizontalDistanceSqr() > MAX_HORIZONTAL_VELOCITY_SQR) {
            cancel(player, false);
            return;
        }
        player.setForcedPose(Pose.CROUCHING);
        player.setPose(Pose.CROUCHING);
        state.age++;

        float restored = ManaManager.restoreDuringMeditation(player, data,
                getAmount(state.tier) / DURATION_TICKS);
        state.pendingXp += restored;
        if (state.age <= 20) {
            player.setNoGravity(true);
            player.setDeltaMovement(0.0D, LIFT_PER_TICK, 0.0D);
            player.hurtMarked = true;
        } else {
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
        }
        updateEffect(state);
        if (state.age % 5 == 0) {
            flush(player, state);
        }
        if (state.age >= DURATION_TICKS) {
            cancel(player, true);
        }
    }

    private static void flush(ServerPlayer player, MeditationState state) {
        if (state.pendingXp > 0.0001F) {
            ExperienceManager.addXp(player, ExperienceCategory.MANA, state.pendingXp);
            state.pendingXp = 0.0F;
        }
    }

    private static void restorePlayer(ServerPlayer player, MeditationState state) {
        player.setForcedPose(state.previousPose);
        player.setPose(state.previousEntityPose);
        player.setNoGravity(state.previousNoGravity);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void damaged(LivingHurtEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return getCooldownRemainingTicks(player) > 0;
    }

    public static int getCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long activated = LAST_CAST.get(player.getUUID());
        return activated == null ? 0 : AbilityMath.remainingCooldown(
                activated, player.level().getGameTime(), COOLDOWN_TICKS);
    }

    public static int getCooldownRemainingSeconds(ServerPlayer player) {
        return (getCooldownRemainingTicks(player) + 19) / 20;
    }

    private static ServerPlayer currentPlayer(MeditationState state) {
        return state.level.getPlayerByUUID(state.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static boolean validPlayer(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel
                && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (MeditationState state : ACTIVE.values()) {
            ServerPlayer player = currentPlayer(state);
            if (player != null) {
                restorePlayer(player, state);
            }
            if (state.effect != null) {
                state.effect.discard();
            }
        }
        ACTIVE.clear();
        LAST_CAST.clear();
    }

    private static final class MeditationState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final int tier;
        private MeditationEffectEntity effect;
        private Pose previousPose;
        private Pose previousEntityPose;
        private boolean previousNoGravity;
        private int age;
        private float pendingXp;

        private MeditationState(ServerPlayer player, ServerLevel level, int tier) {
            this.ownerId = player.getUUID();
            this.level = level;
            this.tier = tier;
        }
    }
}
