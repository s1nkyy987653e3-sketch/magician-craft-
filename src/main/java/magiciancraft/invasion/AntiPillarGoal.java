package magiciancraft.invasion;

import magiciancraft.MagicianCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-pillaring tether used by corrupted ground mobs.
 *
 * <p>Forge placement/break events identify player-built blocks during the
 * current session. The narrow-column geometry and natural-material fallback
 * also cover older worlds, where vanilla stores no placement metadata. The
 * target must be more than three blocks above the mob.</p>
 */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class AntiPillarGoal extends Goal {
    public static final int WINDUP_TICKS = 20;
    public static final double ELEVATION_REQUIRED = 3.0D;
    public static final double TARGET_RANGE = 24.0D;
    private static final int MAX_COLUMN_FOOTPRINT = 4;
    private static final int MIN_COLUMN_HEIGHT = 3;
    private static final long RETARGET_DELAY_TICKS = 100L;
    private static final long CANCEL_DELAY_TICKS = 40L;
    private static final int MAX_TRACKED_PLACEMENTS = 4096;

    private static final Map<UUID, AntiPillarGoal> WINDUPS = new ConcurrentHashMap<>();
    /** Player-placed blocks are the only placement metadata available to Forge. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> NON_TERRAIN_BLOCKS =
            new ConcurrentHashMap<>();

    private final Mob mob;
    private ServerPlayer target;
    private int windupTicks;
    private long nextAllowedTick;
    private boolean cancelled;

    public AntiPillarGoal(Mob mob) {
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        return validMob() && !cancelled && mob.level().getGameTime() >= nextAllowedTick
                && findTarget() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return validMob() && !cancelled && target != null && windupTicks > 0
                && isPillaring(target, mob);
    }

    @Override
    public void start() {
        target = findTarget();
        if (target == null) {
            cancelled = true;
            return;
        }
        cancelled = false;
        windupTicks = WINDUP_TICKS;
        AntiPillarGoal previous = WINDUPS.put(target.getUUID(), this);
        if (previous != null && previous != this) {
            previous.cancel();
        }
    }

    @Override
    public void tick() {
        if (cancelled || target == null) {
            return;
        }
        if (!isPillaring(target, mob)) {
            cancel();
            return;
        }
        spawnWarning(target);
        windupTicks--;
        if (windupTicks <= 0) {
            launch(target);
        }
    }

    @Override
    public void stop() {
        if (target != null) {
            WINDUPS.remove(target.getUUID(), this);
        }
        target = null;
        windupTicks = 0;
        cancelled = false;
    }

    /** Severs a windup without waiting for the next goal tick. */
    public static boolean cancelForPlayer(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        AntiPillarGoal goal = WINDUPS.remove(player.getUUID());
        if (goal == null) {
            return false;
        }
        goal.cancelled = true;
        goal.target = null;
        goal.windupTicks = 0;
        goal.nextAllowedTick = player.level().getGameTime() + CANCEL_DELAY_TICKS;
        return true;
    }

    public static boolean hasWindup(ServerPlayer player) {
        return player != null && WINDUPS.containsKey(player.getUUID());
    }

    private void cancel() {
        if (target != null) {
            WINDUPS.remove(target.getUUID(), this);
        }
        cancelled = true;
        target = null;
        windupTicks = 0;
        nextAllowedTick = mob.level().getGameTime() + CANCEL_DELAY_TICKS;
    }

    private boolean validMob() {
        return mob != null && mob.isAlive() && !mob.isRemoved()
                && mob.level() instanceof ServerLevel;
    }

    private ServerPlayer findTarget() {
        if (!validMob()) {
            return null;
        }
        ServerLevel level = (ServerLevel) mob.level();
        ServerPlayer nearest = null;
        double nearestDistance = TARGET_RANGE * TARGET_RANGE;
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class,
                mob.getBoundingBox().inflate(TARGET_RANGE),
                player -> isPillaring(player, mob))) {
            double distance = mob.distanceToSqr(player);
            if (distance <= nearestDistance) {
                nearest = player;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    /** Tests elevation, grounding, range, and the narrow support-column shape. */
    public static boolean isPillaring(ServerPlayer player, Mob mob) {
        if (player == null || mob == null || player.level() != mob.level()
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || !player.onGround() || !(mob.level() instanceof ServerLevel)) {
            return false;
        }
        if (player.getY() <= mob.getY() + ELEVATION_REQUIRED
                || player.distanceToSqr(mob) > TARGET_RANGE * TARGET_RANGE) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        BlockPos support = findSupport(level, player);
        return support != null && isNarrowElevatedColumn(level, support, mob);
    }

    private static BlockPos findSupport(ServerLevel level, ServerPlayer player) {
        BlockPos below = player.blockPosition().below();
        if (isSolid(level, below)) {
            return below;
        }
        // During the final landing tick the feet can be fractionally inside
        // the support block; accept that support as well as the usual below-pos.
        BlockPos atFeet = BlockPos.containing(
                player.getX(), player.getY() - 0.05D, player.getZ());
        return isSolid(level, atFeet) ? atFeet : null;
    }

    private static boolean isNarrowElevatedColumn(ServerLevel level, BlockPos support, Mob mob) {
        if (support.getY() <= mob.getY()) {
            return false;
        }
        int footprint = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (isSolid(level, support.offset(dx, 0, dz))) {
                    footprint++;
                }
            }
        }
        if (!isNarrowFootprint(footprint)) {
            return false;
        }

        boolean trackedPlacement = isTrackedPlacement(level, support);
        boolean nonNaturalMaterial = !isNaturalTerrain(level.getBlockState(support));
        int height = 0;
        for (int i = 0; i < 12; i++) {
            BlockPos columnBlock = support.below(i);
            if (!isSolid(level, columnBlock)) {
                break;
            }
            height++;
            trackedPlacement |= isTrackedPlacement(level, columnBlock);
            nonNaturalMaterial |= !isNaturalTerrain(level.getBlockState(columnBlock));
        }
        if (!hasMinimumColumnHeight(height)) {
            return false;
        }
        // New placements have explicit Forge metadata. For older worlds, use
        // the narrow isolated shape plus non-natural material as a fallback;
        // common natural terrain spires are not anti-pillaring targets.
        return trackedPlacement || nonNaturalMaterial;
    }

    private static boolean isTrackedPlacement(ServerLevel level, BlockPos pos) {
        Set<BlockPos> placements = NON_TERRAIN_BLOCKS.get(level.dimension());
        return placements != null && placements.contains(pos);
    }

    private static boolean isNaturalTerrain(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE) || state.is(Blocks.END_STONE);
    }

    @SubscribeEvent
    public static void blockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer)
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Set<BlockPos> placements = NON_TERRAIN_BLOCKS.computeIfAbsent(level.dimension(),
                ignored -> ConcurrentHashMap.newKeySet());
        if (placements.size() >= MAX_TRACKED_PLACEMENTS) {
            // The geometric fallback remains available if an old, large build
            // exceeds the bounded placement cache.
            placements.clear();
        }
        placements.add(event.getPos().immutable());
    }

    @SubscribeEvent
    public static void blockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Set<BlockPos> placements = NON_TERRAIN_BLOCKS.get(level.dimension());
        if (placements != null) {
            placements.remove(event.getPos());
        }
    }

    public static boolean isNarrowFootprint(int solidBlocks) {
        return solidBlocks >= 1 && solidBlocks <= MAX_COLUMN_FOOTPRINT;
    }

    public static boolean hasMinimumColumnHeight(int height) {
        return height >= MIN_COLUMN_HEIGHT;
    }

    private static boolean isSolid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isSolidRender(level, pos);
    }

    private void spawnWarning(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        double phase = (WINDUP_TICKS - windupTicks) * 0.35D;
        for (int i = 0; i < 3; i++) {
            double angle = phase + i * Math.PI * 2.0D / 3.0D;
            double radius = 0.75D + 0.15D * Math.sin(phase + i);
            double x = player.getX() + Math.cos(angle) * radius;
            double y = player.getY() + 0.2D + i * 0.35D;
            double z = player.getZ() + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.PORTAL, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private void launch(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || !validMob()) {
            cancel();
            return;
        }
        Vec3 start = mob.getEyePosition();
        Vec3 playerEyes = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(start, playerEyes,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        Vec3 end = hit.getType() == BlockHitResult.Type.MISS ? playerEyes : hit.getLocation();
        drawChain(level, start, end);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_FALL,
                SoundSource.HOSTILE, 1.0F, 0.72F);

        Vec3 anchor = findGroundPackCenter();
        Vec3 inward = anchor.subtract(player.position()).multiply(1.0D, 0.0D, 1.0D);
        if (inward.lengthSqr() < 1.0E-6D) {
            inward = mob.position().subtract(player.position()).multiply(1.0D, 0.0D, 1.0D);
        }
        if (inward.lengthSqr() < 1.0E-6D) {
            inward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            inward = inward.normalize();
        }
        Vec3 dragVec = inward.scale(0.42D).add(0.0D, -0.65D, 0.0D);
        player.setDeltaMovement(dragVec);
        player.hurtMarked = true;

        nextAllowedTick = level.getGameTime() + RETARGET_DELAY_TICKS;
        WINDUPS.remove(player.getUUID(), this);
        target = null;
        windupTicks = 0;
        cancelled = true;
    }

    private Vec3 findGroundPackCenter() {
        Vec3 center = mob.position().add(0.0D, 0.5D, 0.0D);
        if (!(mob.level() instanceof ServerLevel level)) {
            return center;
        }
        int count = 0;
        Vec3 sum = Vec3.ZERO;
        for (Mob other : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12.0D),
                entity -> entity != mob && entity.isAlive() && !entity.isRemoved() && entity.onGround())) {
            sum = sum.add(other.position());
            count++;
        }
        return count == 0 ? center : sum.scale(1.0D / count).add(0.0D, 0.5D, 0.0D);
    }

    private static void drawChain(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        for (int i = 0; i <= 18; i++) {
            Vec3 point = start.add(delta.scale(i / 18.0D));
            level.sendParticles(ParticleTypes.PORTAL, point.x, point.y, point.z,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        WINDUPS.clear();
        NON_TERRAIN_BLOCKS.clear();
    }
}
