package magiciancraft.characters;

import magiciancraft.MagicianCraft;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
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
import net.minecraft.world.entity.MoverType;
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
    public static final double DASH_DISTANCE = 3.0D;
    public static final float SOFT_LANDING_MANA_COST = 5.0F;
    public static final float DOUBLE_JUMP_MANA_COST = 12.0F;
    public static final float FLIGHT_DRAIN_PER_SECOND = 12.0F;
    public static final int SLOW_FALLING_DURATION_TICKS = 40;

    private static final int DASH_TICKS = 10;
    private static final double DASH_STEP = DASH_DISTANCE / DASH_TICKS;
    private static final double DOUBLE_JUMP_VELOCITY = 0.42D;
    private static final float TICKS_PER_SECOND = 20.0F;
    private static final long DOUBLE_JUMP_CREDIT_TICKS = 2L;

    private static final Map<UUID, DashState> DASHES = new ConcurrentHashMap<>();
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

    /** Propels at most three horizontal blocks, using collision-aware movement each tick. */
    public static boolean startDash(ServerPlayer player, SkillData data) {
        if (!canUse(player, data, RadialAbility.DASH)
                || data.getCurrentMana() <= DASH_MANA_COST
                || DASHES.containsKey(player.getUUID())
                || getDashCooldownRemainingTicks(player) > 0) {
            return false;
        }
        Vec3 direction = horizontalLook(player);
        if (!ManaManager.tryConsume(player, data, DASH_MANA_COST, false)) {
            return false;
        }
        DashState state = new DashState(direction);
        DASHES.put(player.getUUID(), state);
        LAST_DASH.put(player.getUUID(), player.level().getGameTime());
        // The manager, rather than vanilla movement, owns horizontal dash motion.
        player.setDeltaMovement(new Vec3(0.0D, player.getDeltaMovement().y, 0.0D));
        player.hurtMarked = true;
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

    private static Vec3 horizontalLook(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(player.getYRot());
            horizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return horizontal.normalize();
    }

    private static void tickDash(ServerPlayer player, DashState state) {
        if (DASHES.get(player.getUUID()) != state || !validPlayer(player)) {
            DASHES.remove(player.getUUID(), state);
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (!canUse(player, data, RadialAbility.DASH)) {
            DASHES.remove(player.getUUID(), state);
            player.setDeltaMovement(new Vec3(0.0D, player.getDeltaMovement().y, 0.0D));
            player.hurtMarked = true;
            return;
        }
        Vec3 before = player.position();
        player.move(MoverType.SELF, state.direction.scale(DASH_STEP));
        double travelled = before.distanceTo(player.position());
        state.remainingTicks--;
        player.setDeltaMovement(new Vec3(0.0D, player.getDeltaMovement().y, 0.0D));
        player.hurtMarked = true;
        if (state.remainingTicks % 2 == 0) {
            spawnSteam(player, false, 2);
        }
        if (state.remainingTicks <= 0 || travelled < DASH_STEP * 0.35D) {
            DASHES.remove(player.getUUID(), state);
            player.setDeltaMovement(new Vec3(0.0D, player.getDeltaMovement().y, 0.0D));
            player.hurtMarked = true;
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
        if (!canUse(player, data, RadialAbility.DOUBLE_JUMP)
                || data.getCurrentMana() < DOUBLE_JUMP_MANA_COST || player.onGround()) {
            return false;
        }
        DoubleJumpState state = DOUBLE_JUMPS.computeIfAbsent(player.getUUID(),
                ignored -> new DoubleJumpState(player.onGround()));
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
        player.setDeltaMovement(new Vec3(movement.x, DOUBLE_JUMP_VELOCITY, movement.z));
        player.hurtMarked = true;
        spawnSteam(player, true, 8);
        ExperienceManager.addXp(player, ExperienceCategory.MANA, DOUBLE_JUMP_MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        return true;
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
        float consumed = ManaManager.consume(player, data, FLIGHT_DRAIN_PER_SECOND / TICKS_PER_SECOND, false);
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
        DoubleJumpState jump = DOUBLE_JUMPS.computeIfAbsent(player.getUUID(),
                ignored -> new DoubleJumpState(player.onGround()));
        if (player.onGround()) {
            jump.extraJumpUsed = false;
            jump.wasOnGround = true;
        } else {
            // Do not reset the extra jump merely because the player left the
            // ground; the ground tick above is the only reset point.
            jump.wasOnGround = false;
        }
        FlightState flight = FLIGHTS.get(player.getUUID());
        if (flight != null) {
            tickFlight(player, flight);
        }
        DashState dash = DASHES.get(player.getUUID());
        if (dash != null) {
            tickDash(player, dash);
        }
    }

    @SubscribeEvent
    public static void playerDied(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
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
        DASHES.remove(player.getUUID());
        DOUBLE_JUMPS.remove(player.getUUID());
        DOUBLE_JUMP_CREDITS.remove(player.getUUID());
        LAST_DASH.remove(player.getUUID());
        deactivateFlight(player, false);
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        FLIGHTS.clear();
        DASHES.clear();
        DOUBLE_JUMPS.clear();
        DOUBLE_JUMP_CREDITS.clear();
        LAST_DASH.clear();
    }

    private static final class DashState {
        private final Vec3 direction;
        private int remainingTicks = DASH_TICKS;

        private DashState(Vec3 direction) {
            this.direction = direction;
        }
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
