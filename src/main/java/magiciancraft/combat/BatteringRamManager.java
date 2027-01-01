package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.VoidHeraldEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative shield-encased dash and its hostile-mob collisions. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class BatteringRamManager {
    public static final float IMPACT_DAMAGE = 10.0F;
    public static final double KNOCKBACK_BLOCKS = 4.0D;
    private static final int DURATION_TICKS = 12;

    private static final Map<UUID, RamState> ACTIVE = new ConcurrentHashMap<>();

    private BatteringRamManager() {
    }

    /** Called only after the ordinary dash has been paid for and activated. */
    public static boolean begin(ServerPlayer player, Vec3 forward) {
        if (player == null || !ManaShieldManager.isActive(player)
                || ManaShieldManager.getCharges(player) <= 0
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        Vec3 direction = forward.multiply(1.0D, 0.0D, 1.0D);
        if (direction.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(player.getYRot());
            direction = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        direction = direction.normalize();
        ACTIVE.put(player.getUUID(), new RamState(player.getUUID(), level,
                player.position(), direction));
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.battering_ram"), true);
        return true;
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        RamState state = ACTIVE.get(player.getUUID());
        if (state == null) {
            return;
        }
        if (!ManaShieldManager.isActive(player) || state.level != player.level()
                || !player.isAlive() || player.isRemoved() || player.isSpectator()) {
            ACTIVE.remove(player.getUUID(), state);
            return;
        }
        state.remainingTicks--;
        if (state.remainingTicks <= 0) {
            ACTIVE.remove(player.getUUID(), state);
            return;
        }

        Vec3 previous = state.previousPosition;
        Vec3 current = player.position();
        AABB path = new AABB(
                Math.min(previous.x, current.x), Math.min(previous.y, current.y),
                Math.min(previous.z, current.z), Math.max(previous.x, current.x),
                Math.max(previous.y, current.y), Math.max(previous.z, current.z))
                .inflate(1.0D);
        for (Mob mob : state.level.getEntitiesOfClass(Mob.class, path,
                entity -> entity.isAlive() && !entity.isRemoved()
                        && entity.getType().getCategory() == MobCategory.MONSTER
                        && !state.hitIds.contains(entity.getUUID()))) {
            boolean shieldContact = ManaShieldManager.isActive(player);
            if (!ManaShieldManager.consumeShieldCharge(player)) {
                break;
            }
            state.hitIds.add(mob.getUUID());
            impact(state, player, mob);
            if (shieldContact && mob instanceof VoidHeraldEntity herald) {
                herald.shatterBarrierFromRam();
            }
            if (!ManaShieldManager.isActive(player)) {
                ACTIVE.remove(player.getUUID(), state);
                return;
            }
        }
        state.previousPosition = current;
    }

    private static void impact(RamState state, ServerPlayer player, Mob mob) {
        Vec3 outward = mob.position().subtract(player.position()).multiply(1.0D, 0.0D, 1.0D);
        if (outward.lengthSqr() < 1.0E-6D) {
            outward = state.forward;
        } else {
            outward = outward.normalize();
        }
        DamageSource source = new DamageSource(
                state.level.damageSources().magic().typeHolder(), player);
        mob.hurt(source, IMPACT_DAMAGE);
        if (mob.isAlive() && !mob.isRemoved()) {
            // Move through the normal entity collision path rather than
            // teleporting through walls; the requested knockback is four blocks.
            mob.move(MoverType.SELF, outward.scale(KNOCKBACK_BLOCKS));
            mob.setDeltaMovement(outward.x * 0.65D, 0.25D, outward.z * 0.65D);
            mob.hurtMarked = true;
        }
        state.level.playSound(null, mob.blockPosition(), SoundEvents.ANVIL_LAND,
                SoundSource.HOSTILE, 1.35F, 0.55F);
        state.level.playSound(null, mob.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 1.1F, 0.65F);
        ManaShieldManager.emitShieldShockwave(player);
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

    private static void cancelOwned(ServerPlayer player) {
        if (player != null) {
            ACTIVE.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
    }

    private static final class RamState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final Vec3 forward;
        private final Set<UUID> hitIds = new HashSet<>();
        private Vec3 previousPosition;
        private int remainingTicks = DURATION_TICKS;

        private RamState(UUID ownerId, ServerLevel level, Vec3 previousPosition, Vec3 forward) {
            this.ownerId = ownerId;
            this.level = level;
            this.previousPosition = previousPosition;
            this.forward = forward;
        }
    }
}
