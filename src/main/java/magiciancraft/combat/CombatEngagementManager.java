package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Thread-safe, weakly held combat engagement state for living entities. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class CombatEngagementManager {
    public enum State {
        NEUTRAL,
        MELEE_LOCKED,
        IN_ABILITY
    }

    private static final Map<UUID, TrackedEntity> TRACKED = new ConcurrentHashMap<>();

    private CombatEngagementManager() {
    }

    public static State getState(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return State.NEUTRAL;
        }
        UUID id = entity.getUUID();
        TrackedEntity tracked = TRACKED.get(id);
        if (tracked == null) {
            return State.NEUTRAL;
        }
        if (tracked.entity.get() != entity || !entity.isAlive() || entity.isRemoved()
                || !entity.level().dimension().equals(tracked.level)) {
            TRACKED.remove(id, tracked);
            return State.NEUTRAL;
        }
        return tracked.state;
    }

    public static boolean isInAbility(LivingEntity entity) {
        return getState(entity) == State.IN_ABILITY;
    }

    public static boolean isMeleeLocked(LivingEntity entity) {
        return getState(entity) == State.MELEE_LOCKED;
    }

    /** Locks a neutral entity after a normal hit, without overriding an active ability. */
    public static boolean lockMelee(LivingEntity entity) {
        if (!canTrack(entity)) {
            return false;
        }
        UUID id = entity.getUUID();
        AtomicBoolean locked = new AtomicBoolean();
        TRACKED.compute(id, (key, current) -> {
            if (isStale(current, entity)) {
                current = null;
            }
            if (current != null && current.state == State.IN_ABILITY) {
                return current;
            }
            TrackedEntity result = current == null
                    ? new TrackedEntity(id, entity, State.NEUTRAL) : current;
            result.state = State.MELEE_LOCKED;
            result.ownerId = null;
            result.abilityEndTick = 0L;
            locked.set(true);
            return result;
        });
        return locked.get();
    }

    /** Claims a neutral entity for an ability and starts its invulnerability window. */
    public static boolean beginAbility(LivingEntity entity, UUID ownerId, int durationTicks) {
        if (!canTrack(entity) || ownerId == null) {
            return false;
        }
        UUID id = entity.getUUID();
        long endTick = entity.level().getGameTime() + Math.max(1, durationTicks);
        AtomicBoolean begun = new AtomicBoolean();
        TRACKED.compute(id, (key, current) -> {
            if (isStale(current, entity)) {
                current = null;
            }
            if (current != null && current.state != State.NEUTRAL) {
                return current;
            }
            TrackedEntity result = current == null
                    ? new TrackedEntity(id, entity, State.NEUTRAL) : current;
            result.state = State.IN_ABILITY;
            result.ownerId = ownerId;
            result.abilityEndTick = endTick;
            begun.set(true);
            return result;
        });
        return begun.get();
    }

    /** Converts a failed claimed ability into the permanent melee lock. */
    public static void failAbility(LivingEntity entity, UUID ownerId) {
        if (entity == null || ownerId == null || entity.level().isClientSide) {
            return;
        }
        TRACKED.computeIfPresent(entity.getUUID(), (key, current) -> {
            if (current.entity.get() == entity && current.state == State.IN_ABILITY
                    && ownerId.equals(current.ownerId)) {
                current.state = State.MELEE_LOCKED;
                current.ownerId = null;
                current.abilityEndTick = 0L;
            }
            return current;
        });
    }

    /** Ends an ability owned by the supplied player, if it is still active. */
    public static void endAbility(LivingEntity entity, UUID ownerId) {
        endAbility(entity, ownerId, true);
    }

    /** Ends any active ability on the entity. */
    public static void endAbility(LivingEntity entity) {
        endAbility(entity, null, true);
    }

    private static void endAbility(LivingEntity entity, UUID ownerId, boolean checkOwner) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        TRACKED.computeIfPresent(entity.getUUID(), (key, current) -> {
            boolean ownerMatches = !checkOwner || ownerId == null || ownerId.equals(current.ownerId);
            if (current.entity.get() == entity && current.state == State.IN_ABILITY && ownerMatches) {
                return null;
            }
            return current;
        });
    }

    /** Clears state for a dead, removed, or replaced entity. */
    public static void clear(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        TRACKED.computeIfPresent(entity.getUUID(), (key, current) -> {
            LivingEntity trackedEntity = current.entity.get();
            return trackedEntity == entity || trackedEntity == null ? null : current;
        });
    }

    public static void clearAll() {
        TRACKED.clear();
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (TrackedEntity tracked : TRACKED.values()) {
            LivingEntity entity = tracked.entity.get();
            boolean expired = tracked.state == State.IN_ABILITY && entity != null
                    && entity.level().getGameTime() >= tracked.abilityEndTick;
            if (entity == null || !entity.isAlive() || entity.isRemoved() || expired
                    || !entity.level().dimension().equals(tracked.level)) {
                TRACKED.remove(tracked.id, tracked);
            }
        }
    }

    @SubscribeEvent
    public static void entityDied(LivingDeathEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity entity) {
            clear(entity);
        }
    }

    @SubscribeEvent
    public static void entityJoinedLevel(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide) {
            return;
        }
        TrackedEntity tracked = TRACKED.get(entity.getUUID());
        if (tracked != null && (tracked.entity.get() != entity
                || !entity.level().dimension().equals(tracked.level))) {
            TRACKED.remove(entity.getUUID(), tracked);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        clearAll();
    }

    private static boolean canTrack(LivingEntity entity) {
        return entity != null && entity.isAlive() && !entity.isRemoved()
                && !entity.level().isClientSide;
    }

    private static boolean isStale(TrackedEntity tracked, LivingEntity entity) {
        return tracked != null && (tracked.entity.get() != entity
                || !entity.level().dimension().equals(tracked.level));
    }

    private static final class TrackedEntity {
        private final UUID id;
        private final WeakReference<LivingEntity> entity;
        private final ResourceKey<Level> level;
        private volatile State state;
        private volatile UUID ownerId;
        private volatile long abilityEndTick;

        private TrackedEntity(UUID id, LivingEntity entity, State state) {
            this.id = id;
            this.entity = new WeakReference<>(entity);
            this.level = entity.level().dimension();
            this.state = state;
        }
    }
}
