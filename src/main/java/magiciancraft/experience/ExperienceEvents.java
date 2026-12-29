package magiciancraft.experience;

import magiciancraft.MagicianCraft;
import magiciancraft.combat.CombatXpPolicy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side sources of category experience. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ExperienceEvents {
    private static final Map<UUID, MovementTracker> MOVEMENT = new HashMap<>();

    private ExperienceEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void livingHurt(LivingHurtEvent event) {
        if (event.isCanceled()) {
            return;
        }
        float amount = Math.max(0.0F, event.getAmount());
        if (amount <= 0.0F || CombatXpPolicy.isExploitDamage(event.getSource(), amount)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        float xpAmount = CombatXpPolicy.capXp(amount, victim.getMaxHealth());
        if (xpAmount <= 0.0F) {
            return;
        }
        Entity source = event.getSource().getEntity();
        Player attacker = source instanceof Player player ? player : null;
        Player target = victim instanceof Player player ? player : null;
        if (attacker != null) {
            ExperienceManager.addXp(attacker, ExperienceCategory.COMBAT, xpAmount);
        }
        if (target != null && target != attacker) {
            ExperienceManager.addXp(target, ExperienceCategory.COMBAT, xpAmount);
        }
    }

    @SubscribeEvent
    public static void blockBroken(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (player.getAbilities().instabuild) {
            return;
        }
        float hardness = event.getState().getDestroySpeed(event.getLevel(), event.getPos());
        if (hardness > 0.0F) {
            ExperienceManager.addXp(player, ExperienceCategory.MINING, hardness * 2.0F);
        }
    }

    @SubscribeEvent
    public static void blockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        // Placement grants a small fixed amount; only breaking uses block hardness.
        ExperienceManager.addXp(player, ExperienceCategory.MINING, 0.25F);
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        MovementTracker tracker = MOVEMENT.computeIfAbsent(player.getUUID(),
                ignored -> new MovementTracker());
        Vec3 current = player.position();
        if (tracker.lastPosition == null) {
            tracker.lastPosition = current;
            tracker.wasOnGround = player.onGround();
            return;
        }

        double dx = current.x - tracker.lastPosition.x;
        double dz = current.z - tracker.lastPosition.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        if (horizontalDistance > 16.0D) {
            resetTracker(player);
            return;
        }

        boolean onGround = player.onGround();
        if (onGround && horizontalDistance > 0.0001D) {
            double sprintMultiplier = player.isSprinting() ? 1.5D : 1.0D;
            tracker.distance += horizontalDistance * sprintMultiplier;
            if (tracker.distance >= 1.0D) {
                int wholeBlocks = (int) tracker.distance;
                tracker.distance -= wholeBlocks;
                ExperienceManager.addXp(player, ExperienceCategory.CHARACTER,
                        (float) (wholeBlocks * 0.25D));
            }
        }

        if (tracker.wasOnGround && !onGround && player.getDeltaMovement().y > 0.0D) {
            ExperienceManager.addXp(player, ExperienceCategory.CHARACTER, 0.5F);
        }
        tracker.wasOnGround = onGround;
        tracker.lastPosition = current;
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        resetTracker(event.getEntity());
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        resetTracker(event.getEntity());
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        resetTracker(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        MOVEMENT.remove(event.getEntity().getUUID());
    }

    private static void resetTracker(Player player) {
        MovementTracker tracker = new MovementTracker();
        tracker.lastPosition = player.position();
        tracker.wasOnGround = player.onGround();
        MOVEMENT.put(player.getUUID(), tracker);
    }

    private static final class MovementTracker {
        private Vec3 lastPosition;
        private double distance;
        private boolean wasOnGround;
    }
}
