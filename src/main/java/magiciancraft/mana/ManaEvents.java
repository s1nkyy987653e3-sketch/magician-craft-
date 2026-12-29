package magiciancraft.mana;

import magiciancraft.MagicianCraft;
import magiciancraft.characters.CharacterAbilityManager;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mining.MiningBreak;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side mana drain, regeneration, and movement-driven costs. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ManaEvents {
    private static final float TICKS_PER_SECOND = 20.0F;
    private static final float BASE_DRAIN_PER_SECOND = 0.5F;
    private static final float WALK_DRAIN_PER_SECOND = 1.0F;
    private static final float SPRINT_DRAIN_PER_SECOND = 2.5F;
    private static final float FLY_DRAIN_PER_SECOND = 3.5F;
    private static final float JUMP_COST = 2.0F;
    private static final float BLOCK_BREAK_COST = 2.0F;

    private static final Map<UUID, ManaTickState> STATES = new HashMap<>();

    private ManaEvents() {
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            return;
        }
        boolean manaActiveBeforeRecalculate = data.isManaActive();
        ManaManager.recalculateStats(data);
        if (manaActiveBeforeRecalculate != data.isManaActive()) {
            ManaManager.refreshModifiers(player, data);
        }
        ManaTickState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new ManaTickState());
        Vec3 current = player.position();
        boolean onGround = player.onGround();
        if (!state.initialized || state.lastPosition == null) {
            initialize(state, current, onGround);
            return;
        }

        double dx = current.x - state.lastPosition.x;
        double dz = current.z - state.lastPosition.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        if (horizontalDistance > 16.0D) {
            initialize(state, current, onGround);
            return;
        }

        boolean moving = horizontalDistance > 0.0001D;
        boolean jumped = state.wasOnGround && !onGround && player.getDeltaMovement().y > 0.0D;
        boolean flying = (player.getAbilities().flying && !player.isSpectator())
                || player.isFallFlying();
        boolean wasActive = data.isManaActive();
        boolean characterFlight = CharacterAbilityManager.isFlightActive(player);
        if (wasActive) {
            boolean doubleJump = jumped && CharacterAbilityManager.consumeDoubleJumpCredit(player);
            if (jumped && !characterFlight && !doubleJump) {
                ManaManager.consume(player, data, JUMP_COST, true);
            }

            // Character flight owns its exact 12 mana/second drain. Do not
            // charge the ordinary movement/flying drain a second time.
            if (!characterFlight) {
                float drainPerSecond = BASE_DRAIN_PER_SECOND;
                if (flying) {
                    drainPerSecond += FLY_DRAIN_PER_SECOND;
                } else if (moving && player.isSprinting()) {
                    drainPerSecond += SPRINT_DRAIN_PER_SECOND;
                } else if (moving && onGround) {
                    drainPerSecond += WALK_DRAIN_PER_SECOND;
                }
                float consumed = ManaManager.consume(player, data, drainPerSecond / TICKS_PER_SECOND, false);
                state.pendingXp += consumed;
                if (wasActive && !data.isManaActive()) {
                    flush(player, data, state, true);
                }
            }
        } else {
            float restored = ManaManager.restore(player, data, data.getManaRegen() / TICKS_PER_SECOND, false);
            state.pendingXp += restored;
        }

        state.ticksSinceSync++;
        if (state.ticksSinceSync >= 5) {
            flush(player, data, state, false);
        }
        state.lastPosition = current;
        state.wasOnGround = onGround;
        state.initialized = true;
    }

    @SubscribeEvent
    public static void blockBroken(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)
                || MiningBreak.isAbilityBreak(player)) {
            // Ability activation already spends its full mana cost. Do not also
            // charge the ordinary per-block mana-break cost for each area block.
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data != null && data.isManaActive()) {
            ManaManager.consume(player, data, BLOCK_BREAK_COST, true);
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        reset(event.getEntity());
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        reset(event.getEntity());
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        reset(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
            SkillNetwork.clearManaSync(player.getUUID());
        }
    }

    private static void reset(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            STATES.remove(serverPlayer.getUUID());
        }
    }

    private static void initialize(ManaTickState state, Vec3 position, boolean onGround) {
        state.lastPosition = position;
        state.wasOnGround = onGround;
        state.initialized = true;
        state.pendingXp = 0.0F;
        state.ticksSinceSync = 0;
    }

    private static void flush(ServerPlayer player, SkillData data, ManaTickState state, boolean force) {
        if (state.pendingXp > 0.0001F) {
            ExperienceManager.addXp(player, ExperienceCategory.MANA, state.pendingXp);
            state.pendingXp = 0.0F;
        }
        SkillNetwork.syncMana(player, data, force);
        state.ticksSinceSync = 0;
    }

    private static final class ManaTickState {
        private Vec3 lastPosition;
        private boolean wasOnGround;
        private boolean initialized;
        private float pendingXp;
        private int ticksSinceSync;
    }
}
