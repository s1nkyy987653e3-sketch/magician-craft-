package magiciancraft.characters;

import magiciancraft.MagicianCraft;
import magiciancraft.combat.BatteringRamManager;
import magiciancraft.combat.ManaShieldManager;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.invasion.AntiPillarGoal;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-owned character abilities. Clients only send intent packets. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class CharacterAbilityManager {
    public static final float DASH_MANA_COST = 10.0F;
    public static final int DASH_COOLDOWN_TICKS = 20;
    /** Legacy balance metadata; movement now uses the synchronized impulse below. */
    @Deprecated
    public static final double DASH_DISTANCE = 3.0D;
    public static final double DASH_IMPULSE = 1.4D;
    public static final double AIR_DASH_VERTICAL_IMPULSE = 0.15D;
    public static final float SOFT_LANDING_MANA_COST = 5.0F;
    public static final float DOUBLE_JUMP_MANA_COST = 12.0F;
    public static final float FLIGHT_DRAIN_PER_SECOND = 18.0F;
    public static final float FLIGHT_SPRINT_DRAIN_PER_SECOND = 32.0F;
    public static final int SLOW_FALLING_DURATION_TICKS = 40;

    public static final double DOUBLE_JUMP_VELOCITY = 0.42D;
    /** Tier 2 is 1.65x Tier 1, inside the requested 1.5–1.8x range. */
    public static final double DOUBLE_JUMP_TIER_2_VELOCITY = DOUBLE_JUMP_VELOCITY * 1.65D;
    private static final float TICKS_PER_SECOND = 20.0F;
    private static final long DOUBLE_JUMP_CREDIT_TICKS = 2L;

    private static final Map<UUID, FlightState> FLIGHTS = new ConcurrentHashMap<>();
    private static final Map<UUID, DoubleJumpState> DOUBLE_JUMPS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_DASH = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> DOUBLE_JUMP_CREDITS = new ConcurrentHashMap<>();

    private CharacterAbilityManager() {
    }

    /** Dispatches a radial/keybind ability after the common stance checks. */
    public static boolean activate(ServerPlayer player, SkillData data, RadialAbility ability) {
        if (ability == null) {
            return false;
        }
        return switch (ability) {
            case DASH -> startDash(player, data);
            case DOUBLE_JUMP -> tryDoubleJump(player, data);
            case FLIGHT -> toggleFlight(player, data);
            case EARTH_RUPTURE -> EarthRuptureManager.activate(player, data);
            default -> false;
        };
    }

    private static boolean validPlayer(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel
                && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    private static boolean canUse(ServerPlayer player, SkillData data, RadialAbility ability) {
        return validPlayer(player) && data != null && data.isManaActive()
                && data.getMagicStance() == MagicStance.COMBAT && ability.isUnlocked(data);
    }

    /** Applies a server-authoritative impulse and lets vanilla movement/collision handle it. */
    public static boolean startDash(ServerPlayer player, SkillData data) {
        boolean airborne = player != null && !player.onGround();
        // Landing closes the packet/tick race immediately, even if the next
        // Dash request arrives before the regular player tick.
        updateAirDashGroundState(data, !airborne);
        if (!canUse(player, data, RadialAbility.DASH)
                || data.getCurrentMana() <= DASH_MANA_COST
                || getDashCooldownRemainingTicks(player) > 0
                || (airborne && data.hasAirDashed())) {
            return false;
        }
        Vec3 look = player.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0D, look.z);
        if (forward.lengthSqr() < 1.0E-6D) {
            // Looking straight up/down has no horizontal look component; use yaw.
            double yaw = Math.toRadians(player.getYRot());
            forward = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        boolean batteringRam = ManaShieldManager.isActive(player)
                && ManaShieldManager.getCharges(player) > 0;
        forward = forward.normalize().scale(DASH_IMPULSE * (batteringRam ? 1.65D : 1.0D));
        if (!ManaManager.tryConsume(player, data, DASH_MANA_COST, false)) {
            return false;
        }
        LAST_DASH.put(player.getUUID(), player.level().getGameTime());
        if (airborne) {
            data.setHasAirDashed(true);
            // A real Air Dash is also a tether-severing escape during windup.
            AntiPillarGoal.cancelForPlayer(player);
        }
        double verticalImpulse = airborne ? AIR_DASH_VERTICAL_IMPULSE
                : (batteringRam ? 0.28D : 0.2D);
        player.setDeltaMovement(forward.x, verticalImpulse, forward.z);
        // ServerEntity observes hurtMarked and synchronizes the authoritative motion.
        player.hurtMarked = true;
        if (batteringRam) {
            BatteringRamManager.begin(player, forward);
            ManaShieldManager.emitShieldShockwave(player);
        }
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.75F, 1.45F);
            spawnSteam(player, false, 10);
        }
        ExperienceManager.addXp(player, ExperienceCategory.MANA, DASH_MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    public static int getDashCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long activated = LAST_DASH.get(player.getUUID());
        if (activated == null) {
            return 0;
        }
        long elapsed = player.level().getGameTime() - activated;
        if (elapsed < 0L) {
            return DASH_COOLDOWN_TICKS;
        }
        return (int) Math.max(0L, Math.min((long) DASH_COOLDOWN_TICKS,
                DASH_COOLDOWN_TICKS - elapsed));
    }

    public static int getDashCooldownRemainingSeconds(ServerPlayer player) {
        return (getDashCooldownRemainingTicks(player) + 19) / 20;
    }

    /** Ground contact starts a new airborne period and restores its one Air Dash. */
    public static void updateAirDashGroundState(SkillData data, boolean onGround) {
        if (data != null && onGround) {
            data.setHasAirDashed(false);
        }
    }

    public static void resetAirDashIfGrounded(ServerPlayer player) {
        if (player != null && player.onGround()) {
            updateAirDashGroundState(SkillCapabilities.get(player).orElse(null), true);
        }
    }

    /**
     * Cancels a damaging fall only after paying for Soft Landing. If the mode
     * is off, the skill is locked, or mana is insufficient, normal damage remains.
     */
    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void livingFall(LivingFallEvent event) {
        if (event.isCanceled() || event.getDistance() <= 3.0F
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isUnlocked(SkillNode.CHAR_SOFT_LANDING.getId())
                || data.getMagicStance() != MagicStance.COMBAT
                || !data.isManaActive() || data.getCurrentMana() < SOFT_LANDING_MANA_COST) {
            return;
        }
        if (!ManaManager.tryConsume(player, data, SOFT_LANDING_MANA_COST, false)) {
            return;
        }
        event.setCanceled(true);
        spawnSteam(player, false, 18);
        player.playNotifySound(SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.55F, 1.35F);
        ExperienceManager.addXp(player, ExperienceCategory.MANA, SOFT_LANDING_MANA_COST);
        SkillNetwork.syncMana(player, data, true);
    }

    /** Performs the single extra jump available during one airborne period. */
    public static boolean tryDoubleJump(ServerPlayer player, SkillData data) {
        // A ground press is always left to vanilla. Resetting here as well as
        // in playerTick closes the packet/tick race at the moment of landing.
        if (player != null && player.onGround()) {
            resetDoubleJump(player);
            return false;
        }
        if (!canUse(player, data, RadialAbility.DOUBLE_JUMP)
                || data.getCurrentMana() < DOUBLE_JUMP_MANA_COST
                || !isAirborneForDoubleJump(player)) {
            return false;
        }
        DoubleJumpState state = DOUBLE_JUMPS.computeIfAbsent(player.getUUID(),
                ignored -> new DoubleJumpState(false));
        if (state.extraJumpUsed) {
            return false;
        }
        if (!ManaManager.tryConsume(player, data, DOUBLE_JUMP_MANA_COST, false)) {
            return false;
        }
        state.extraJumpUsed = true;
        state.wasOnGround = false;
        DOUBLE_JUMP_CREDITS.put(player.getUUID(), player.level().getGameTime());
        Vec3 movement = player.getDeltaMovement();
        double verticalImpulse = getDoubleJumpVelocity(data);
        player.setDeltaMovement(new Vec3(movement.x, verticalImpulse, movement.z));
        player.hurtMarked = true;
        spawnSteam(player, true, 8);
        ExperienceManager.addXp(player, ExperienceCategory.MANA, DOUBLE_JUMP_MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    /** Selects the upgraded impulse only when the Tier-2 node is actually owned. */
    public static double getDoubleJumpVelocity(SkillData data) {
        return data != null && data.isUnlocked(SkillNode.CHAR_DOUBLE_JUMP_2.getId())
                ? DOUBLE_JUMP_TIER_2_VELOCITY : DOUBLE_JUMP_VELOCITY;
    }

    private static boolean isAirborneForDoubleJump(ServerPlayer player) {
        return !player.onGround() && !player.isInWater() && !player.onClimbable();
    }

    private static void resetDoubleJump(ServerPlayer player) {
        DoubleJumpState state = DOUBLE_JUMPS.get(player.getUUID());
        if (state != null) {
            state.extraJumpUsed = false;
            state.wasOnGround = true;
        }
        DOUBLE_JUMP_CREDITS.remove(player.getUUID());
    }

    /** Prevents the ordinary two-mana jump charge from duplicating Double Jump's cost. */
    public static boolean consumeDoubleJumpCredit(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Long tick = DOUBLE_JUMP_CREDITS.get(player.getUUID());
        if (tick == null) {
            return false;
        }
        long elapsed = player.level().getGameTime() - tick;
        if (elapsed < 0L || elapsed > DOUBLE_JUMP_CREDIT_TICKS) {
            DOUBLE_JUMP_CREDITS.remove(player.getUUID(), tick);
            return false;
        }
        DOUBLE_JUMP_CREDITS.remove(player.getUUID(), tick);
        return true;
    }

    /** Toggles controlled flight and restores the player's previous abilities. */
    public static boolean toggleFlight(ServerPlayer player, SkillData data) {
        if (!canUse(player, data, RadialAbility.FLIGHT)) {
            return false;
        }
        FlightState active = FLIGHTS.get(player.getUUID());
        if (active != null) {
            deactivateFlight(player, false);
            return true;
        }
        if (data.getCurrentMana() <= 0.0F) {
            return false;
        }
        FlightState state = new FlightState(player.getAbilities().mayfly, player.getAbilities().flying);
        FLIGHTS.put(player.getUUID(), state);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        return true;
    }

    public static boolean isFlightActive(ServerPlayer player) {
        return player != null && FLIGHTS.containsKey(player.getUUID());
    }

    private static void tickFlight(ServerPlayer player, FlightState state) {
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (FLIGHTS.get(player.getUUID()) != state || !validPlayer(player) || data == null
                || !data.isUnlocked(SkillNode.CHAR_FLIGHT.getId())
                || data.getMagicStance() != MagicStance.COMBAT) {
            deactivateFlight(player, false);
            return;
        }
        if (!data.isManaActive() || data.getCurrentMana() <= 0.0F) {
            deactivateFlight(player, data.getCurrentMana() <= 0.0F);
            return;
        }
        float drainPerSecond = getFlightDrainPerSecond(player.isSprinting());
        float consumed = ManaManager.consume(player, data, drainPerSecond / TICKS_PER_SECOND, false);
        state.pendingXp += consumed;
        state.ticksSinceSync++;
        if (data.getCurrentMana() <= 0.0F) {
            deactivateFlight(player, true);
            return;
        }
        if (state.ticksSinceSync >= 5) {
            flushFlightXp(player, state);
            SkillNetwork.syncMana(player, data, true);
        }
    }

    /** Flight burns 18 mana/sec, or 32 mana/sec while sprinting. */
    public static float getFlightDrainPerSecond(boolean sprinting) {
        return sprinting ? FLIGHT_SPRINT_DRAIN_PER_SECOND : FLIGHT_DRAIN_PER_SECOND;
    }

    private static void flushFlightXp(ServerPlayer player, FlightState state) {
        if (state.pendingXp > 0.0001F) {
            ExperienceManager.addXp(player, ExperienceCategory.MANA, state.pendingXp);
            state.pendingXp = 0.0F;
        }
        state.ticksSinceSync = 0;
    }

    private static void deactivateFlight(ServerPlayer player, boolean exhausted) {
        if (player == null) {
            return;
        }
        FlightState state = FLIGHTS.remove(player.getUUID());
        if (state != null) {
            flushFlightXp(player, state);
            player.getAbilities().mayfly = state.wasMayFly;
            player.getAbilities().flying = state.wasFlying;
            player.onUpdateAbilities();
        }
        if (exhausted && player.isAlive()) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,
                    SLOW_FALLING_DURATION_TICKS, 0));
        }
    }

    private static void spawnSteam(ServerPlayer player, boolean below, int count) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 point = player.position().add(0.0D, below ? 0.05D : 0.15D, 0.0D);
        level.sendParticles(ParticleTypes.CLOUD, point.x, point.y, point.z,
                count, 0.22D, below ? 0.08D : 0.12D, 0.22D, 0.025D);
        level.sendParticles(ParticleTypes.POOF, point.x, point.y, point.z,
                Math.max(1, count / 3), 0.18D, 0.10D, 0.18D, 0.02D);
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.onGround()) {
            resetDoubleJump(player);
            resetAirDashIfGrounded(player);
        } else {
            // Do not reset the extra jump merely because the player left the
            // ground; the ground tick above is the only reset point.
            DoubleJumpState jump = DOUBLE_JUMPS.get(player.getUUID());
            if (jump != null) {
                jump.wasOnGround = false;
            }
        }
        FlightState flight = FLIGHTS.get(player.getUUID());
        if (flight != null) {
            tickFlight(player, flight);
        }
    }

    @SubscribeEvent
    public static void playerDied(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // A reconnect is a new airborne period, not a persisted Dash charge.
            updateAirDashGroundState(SkillCapabilities.get(player).orElse(null), true);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
        }
    }

    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        DOUBLE_JUMPS.remove(player.getUUID());
        DOUBLE_JUMP_CREDITS.remove(player.getUUID());
        LAST_DASH.remove(player.getUUID());
        updateAirDashGroundState(SkillCapabilities.get(player).orElse(null), true);
        deactivateFlight(player, false);
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        FLIGHTS.clear();
        DOUBLE_JUMPS.clear();
        DOUBLE_JUMP_CREDITS.clear();
        LAST_DASH.clear();
    }

    private static final class FlightState {
        private final boolean wasMayFly;
        private final boolean wasFlying;
        private float pendingXp;
        private int ticksSinceSync;

        private FlightState(boolean wasMayFly, boolean wasFlying) {
            this.wasMayFly = wasMayFly;
            this.wasFlying = wasFlying;
        }
    }

    private static final class DoubleJumpState {
        private boolean extraJumpUsed;
        private boolean wasOnGround;

        private DoubleJumpState(boolean onGround) {
            this.wasOnGround = onGround;
        }
    }
}
