package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.ExperienceOrb;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Mana Mode-gated collection of recently broken-block loot and XP. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ItemMagnetManager {
    public static final double RANGE = 16.0D;
    private static final long BREAK_MEMORY_TICKS = 20L;
    private static final double SAFE_DROP_DISTANCE_SQR = 36.0D;

    private static final Map<UUID, BreakRecord> RECENT_BREAKS = new ConcurrentHashMap<>();

    private ItemMagnetManager() {
    }

    public static boolean isEnabled(SkillData data) {
        return data != null && data.isManaActive()
                && data.getSkillLevel("mining_item_magnet") > 0;
    }

    /** Records the final, uncancelled break before vanilla creates its drops. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void blockBroken(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        RECENT_BREAKS.put(player.getUUID(), new BreakRecord(player.getUUID(), level,
                event.getPos().immutable(), level.getGameTime()));
    }

    @SubscribeEvent
    public static void entityJoined(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof ItemEntity) && !(entity instanceof ExperienceOrb)
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ServerPlayer player = findMagnetPlayer(level, entity);
        if (player == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (!isEnabled(data)) {
            return;
        }
        boolean withinRange = entity.position().distanceToSqr(player.position()) <= RANGE * RANGE;
        boolean unsafe = isUnsafeDrop(level, entity, player);
        if (!withinRange && !unsafe) {
            return;
        }
        if (unsafe) {
            relocateToSafety(level, entity, player);
        }
        if (withinRange || unsafe) {
            pullIntoPlayer(entity, player);
        }
    }

    private static ServerPlayer findMagnetPlayer(ServerLevel level, Entity entity) {
        long now = level.getGameTime();
        for (BreakRecord record : RECENT_BREAKS.values()) {
            if (record.level != level || now - record.tick > BREAK_MEMORY_TICKS
                    || now < record.tick || record.pos.distSqr(entity.blockPosition())
                    > SAFE_DROP_DISTANCE_SQR) {
                continue;
            }
            if (level.getPlayerByUUID(record.ownerId) instanceof ServerPlayer player
                    && player.isAlive() && !player.isRemoved()
                    && isEnabled(SkillCapabilities.get(player).orElse(null))) {
                return player;
            }
        }
        return null;
    }

    /** Lava, deep chasms, and drops with no nearby safe supporting surface. */
    private static boolean isUnsafeDrop(ServerLevel level, Entity entity, ServerPlayer player) {
        BlockPos pos = BlockPos.containing(entity.position());
        if (level.getFluidState(pos).is(FluidTags.LAVA)
                || entity.getY() < player.getY() - 6.0D) {
            return true;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -4; dy <= 1; dy++) {
                    BlockPos candidate = pos.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(candidate);
                    if (state.isFaceSturdy(level, candidate, Direction.UP)
                            && level.getFluidState(candidate).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static void relocateToSafety(ServerLevel level, Entity entity, ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        for (int radius = 0; radius <= 2; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    BlockPos candidate = feet.offset(dx, 0, dz);
                    BlockState below = level.getBlockState(candidate.below());
                    if (level.getBlockState(candidate).isAir()
                            && level.getFluidState(candidate).isEmpty()
                            && below.isFaceSturdy(level, candidate.below(), Direction.UP)) {
                        entity.setPos(candidate.getX() + 0.5D, candidate.getY() + 0.2D,
                                candidate.getZ() + 0.5D);
                        entity.setDeltaMovement(Vec3.ZERO);
                        entity.hurtMarked = true;
                        return;
                    }
                }
            }
        }
        // The subsequent direct pull is safer than leaving loot in the chasm.
        entity.setPos(player.getX(), player.getY() + 0.5D, player.getZ());
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    private static void pullIntoPlayer(Entity entity, ServerPlayer player) {
        entity.setPos(player.getX(), player.getY() + 0.5D, player.getZ());
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        if (entity instanceof ItemEntity item) {
            item.setPickUpDelay(0);
            item.playerTouch(player);
        } else if (entity instanceof ExperienceOrb orb) {
            orb.playerTouch(player);
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        RECENT_BREAKS.entrySet().removeIf(entry -> {
            BreakRecord record = entry.getValue();
            return record.level.getGameTime() - record.tick > BREAK_MEMORY_TICKS * 2L;
        });
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RECENT_BREAKS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        RECENT_BREAKS.clear();
    }

    private static final class BreakRecord {
        private final ServerLevel level;
        private final BlockPos pos;
        private final long tick;
        private final UUID ownerId;

        private BreakRecord(UUID ownerId, ServerLevel level, BlockPos pos, long tick) {
            this.level = level;
            this.pos = pos;
            this.tick = tick;
            this.ownerId = ownerId;
        }
    }
}
