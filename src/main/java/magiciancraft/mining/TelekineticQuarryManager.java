package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.network.MiningVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Two-stage, server-authoritative Telekinetic Quarry hover/launch mechanics. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class TelekineticQuarryManager {
    private static final double TARGET_RANGE = 8.0D;
    private static final double HOVER_DISTANCE = 2.0D;
    private static final double HOVER_HEIGHT = 1.5D;
    private static final double LAUNCH_SPEED = 1.8D;
    private static final int HOVER_DURATION_TICKS = 100;
    private static final int LAUNCH_TIMEOUT_TICKS = 100;
    private static final float IMPACT_DAMAGE = 10.0F;

    /* Entity id -> tracked block, and owner id -> the currently hovered entity. */
    private static final Map<UUID, TelekineticBlock> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> HOVER_BY_OWNER = new ConcurrentHashMap<>();

    private TelekineticQuarryManager() {
    }

    /** Finds a block which both the ray trace and the hardness tier allow. */
    public static BlockPos findTarget(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        HitResult hit = player.pick(TARGET_RANGE, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        return MiningBreak.canAbilityBreak(player, pos, state) ? pos : null;
    }

    /** Extracts the aimed block and starts its five-second hover phase. */
    public static boolean extract(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        BlockPos sourcePos = findTarget(player);
        if (sourcePos == null) {
            return false;
        }
        BlockState state = level.getBlockState(sourcePos);
        if (!MiningBreak.breakBlock(player, sourcePos, false)) {
            return false;
        }

        FallingBlockEntity entity = null;
        TelekineticBlock tracked = null;
        try {
            entity = FallingBlockEntity.fall(level, sourcePos, state);
            if (entity == null || entity.isRemoved()) {
                restoreSource(level, sourcePos, state);
                return false;
            }
            configureEntity(entity);
            tracked = new TelekineticBlock(player, entity, level, state, sourcePos);
            Vec3 hover = hoverPosition(tracked);
            entity.setPos(hover.x, hover.y, hover.z);
            entity.setOnGround(false);
            entity.setNoGravity(true);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hurtMarked = true;
            ACTIVE.put(entity.getUUID(), tracked);
            HOVER_BY_OWNER.put(player.getUUID(), entity.getUUID());
            level.sendParticles(ParticleTypes.SOUL, hover.x, hover.y, hover.z,
                    16, 0.3D, 0.3D, 0.3D, 0.04D);
            level.playSound(null, sourcePos, SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 0.8F, 1.25F);
            return true;
        } catch (RuntimeException exception) {
            if (tracked != null) {
                ACTIVE.remove(tracked.entity.getUUID(), tracked);
                HOVER_BY_OWNER.remove(tracked.ownerId, tracked.entity.getUUID());
            }
            if (entity != null) {
                entity.discard();
            }
            restoreSource(level, sourcePos, state);
            throw exception;
        }
    }

    /** Launches the block held by this player, if a hover is active. */
    public static boolean launchHeld(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        UUID entityId = HOVER_BY_OWNER.get(player.getUUID());
        if (entityId == null) {
            return false;
        }
        TelekineticBlock tracked = ACTIVE.get(entityId);
        if (tracked == null || tracked.phase != Phase.HOVER || tracked.entity.isRemoved()
                || !tracked.ownerId.equals(player.getUUID()) || !ownerValid(tracked)) {
            HOVER_BY_OWNER.remove(player.getUUID(), entityId);
            if (tracked != null) {
                despawn(tracked);
            }
            return false;
        }

        HOVER_BY_OWNER.remove(player.getUUID(), entityId);
        tracked.phase = Phase.LAUNCH;
        tracked.age = 0;
        tracked.lastPosition = tracked.entity.position();
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        tracked.launchVelocity = look.scale(LAUNCH_SPEED).add(0.0D, 0.12D, 0.0D);
        // FallingBlockEntity's own gravity and landing code stays disabled.
        // The server tick below integrates this velocity and owns all impacts.
        tracked.entity.setOnGround(false);
        tracked.entity.setNoGravity(true);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.hurtMarked = true;
        tracked.level.playSound(null, tracked.entity.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.9F, 0.75F);
        return true;
    }

    private static void configureEntity(FallingBlockEntity entity) {
        // Vanilla landing logic must never create a second drop or damage pass.
        CompoundTag flags = new CompoundTag();
        entity.saveWithoutId(flags);
        flags.putBoolean("CancelDrop", true);
        flags.putBoolean("HurtEntities", false);
        flags.putBoolean("DropItem", false);
        flags.putBoolean("NoGravity", true);
        entity.load(flags);
        entity.dropItem = false;
        entity.setOnGround(false);
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            UUID id = tracked.entity.getUUID();
            if (ACTIVE.get(id) != tracked) {
                continue;
            }
            if (!ownerValid(tracked)) {
                cancelOwned(tracked);
                continue;
            }
            if (tracked.entity.isRemoved() || !tracked.entity.isAlive()) {
                if (tracked.phase == Phase.LAUNCH) {
                    impact(tracked, true);
                } else {
                    despawn(tracked);
                }
                continue;
            }
            if (tracked.phase == Phase.HOVER) {
                tickHover(tracked);
            } else {
                tickLaunched(tracked);
            }
        }
    }

    private static ServerPlayer owner(TelekineticBlock tracked) {
        return tracked.level.getPlayerByUUID(tracked.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static boolean ownerValid(TelekineticBlock tracked) {
        ServerPlayer owner = owner(tracked);
        return owner != null && owner.isAlive() && !owner.isRemoved()
                && owner.level() == tracked.level && tracked.entity.level() == tracked.level;
    }

    private static void tickHover(TelekineticBlock tracked) {
        tracked.age++;
        if (tracked.age >= HOVER_DURATION_TICKS) {
            // Expiration still resolves the single loot drop for the extracted block.
            impact(tracked, false);
            return;
        }
        Vec3 current = tracked.entity.position();
        Vec3 desired = hoverPosition(tracked);
        double blend = 0.18D;
        double x = current.x + (desired.x - current.x) * blend;
        double y = current.y + (desired.y - current.y) * blend;
        double z = current.z + (desired.z - current.z) * blend;
        tracked.entity.setPos(x, y, z);
        tracked.entity.setOnGround(false);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.hurtMarked = true;
        if (tracked.age % 5 == 0) {
            tracked.level.sendParticles(ParticleTypes.SOUL, x, y, z,
                    3, 0.18D, 0.18D, 0.18D, 0.025D);
        }
    }

    private static Vec3 hoverPosition(TelekineticBlock tracked) {
        Vec3 sourceHover = Vec3.atCenterOf(tracked.sourcePos).add(0.0D, HOVER_HEIGHT, 0.0D);
        ServerPlayer owner = owner(tracked);
        if (owner == null) {
            return sourceHover;
        }
        Vec3 look = owner.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        Vec3 inFront = owner.getEyePosition().add(look.scale(HOVER_DISTANCE));
        // Keep the hover at the elevated source height while it follows the
        // horizontal line of sight of the player.
        Vec3 desired = new Vec3(inFront.x, sourceHover.y, inFront.z);
        if (hoverSpaceFree(tracked.level, desired)) {
            return desired;
        }
        if (hoverSpaceFree(tracked.level, sourceHover)) {
            return sourceHover;
        }
        for (int height = 2; height <= 4; height++) {
            Vec3 candidate = Vec3.atCenterOf(tracked.sourcePos).add(0.0D, height, 0.0D);
            if (hoverSpaceFree(tracked.level, candidate)) {
                return candidate;
            }
        }
        return sourceHover;
    }

    private static boolean hoverSpaceFree(ServerLevel level, Vec3 position) {
        BlockPos pos = BlockPos.containing(position);
        return level.getBlockState(pos.below()).isAir()
                && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir();
    }

    private static void tickLaunched(TelekineticBlock tracked) {
        tracked.age++;
        Vec3 current = tracked.entity.position();
        Vec3 next = current.add(tracked.launchVelocity);
        LivingEntity collision = findCollision(tracked, current, next);
        if (collision != null) {
            tracked.collisionTargetId = collision.getUUID();
            impact(tracked, true);
            return;
        }

        // Ray trace the complete tick segment, including walls and ceilings
        // which a ground-only check would miss.
        double centerOffset = tracked.entity.getBbHeight() * 0.5D;
        BlockHitResult blockHit = tracked.level.clip(new ClipContext(
                current.add(0.0D, centerOffset, 0.0D),
                next.add(0.0D, centerOffset, 0.0D),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, tracked.entity));
        if (blockHit.getType() == HitResult.Type.BLOCK || tracked.age >= LAUNCH_TIMEOUT_TICKS) {
            impact(tracked, true);
            return;
        }

        tracked.lastPosition = current;
        tracked.entity.setPos(next.x, next.y, next.z);
        tracked.entity.setOnGround(false);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.hurtMarked = true;
        // A small server-side gravity/drag curve keeps the shot readable while
        // the initial velocity remains along the player's look direction.
        tracked.launchVelocity = tracked.launchVelocity.scale(0.98D).add(0.0D, -0.04D, 0.0D);
    }

    private static LivingEntity findCollision(TelekineticBlock tracked, Vec3 current, Vec3 next) {
        Vec3 previous = tracked.lastPosition == null ? current : tracked.lastPosition;
        AABB from = boxAt(tracked.entity, previous);
        AABB to = boxAt(tracked.entity, next);
        AABB swept = new AABB(
                Math.min(from.minX, to.minX), Math.min(from.minY, to.minY), Math.min(from.minZ, to.minZ),
                Math.max(from.maxX, to.maxX), Math.max(from.maxY, to.maxY), Math.max(from.maxZ, to.maxZ)
        ).inflate(0.12D);
        return tracked.level.getEntitiesOfClass(LivingEntity.class, swept,
                entity -> !entity.getUUID().equals(tracked.ownerId) && entity.isAlive())
                .stream().findFirst().orElse(null);
    }

    private static AABB boxAt(FallingBlockEntity entity, Vec3 position) {
        double halfWidth = entity.getBbWidth() * 0.5D;
        return new AABB(position.x - halfWidth, position.y, position.z - halfWidth,
                position.x + halfWidth, position.y + entity.getBbHeight(), position.z + halfWidth);
    }

    private static void impact(TelekineticBlock tracked, boolean kinetic) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        ServerPlayer owner = owner(tracked);
        HOVER_BY_OWNER.remove(tracked.ownerId, id);
        Vec3 impact = tracked.entity.position();
        BlockPos pos = BlockPos.containing(impact);
        dropLoot(tracked, pos, owner);

        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                impact.x, impact.y, impact.z, 36, 0.65D, 0.65D, 0.65D, 0.08D);
        tracked.level.sendParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z,
                24, 0.55D, 0.55D, 0.55D, 0.09D);
        tracked.level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, impact.y, impact.z,
                12, 0.45D, 0.45D, 0.45D, 0.035D);
        tracked.level.playSound(null, pos, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.2F, 1.8F);
        tracked.level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.0F, 1.8F);
        if (owner != null) {
            SkillNetwork.sendMiningVisual(owner,
                    new MiningVisualS2CPacket(MiningVisualS2CPacket.Kind.QUARRY_IMPACT, 0.55F));
        }

        if (kinetic && owner != null) {
            damageEntities(tracked, impact, owner);
        }
        tracked.entity.discard();
    }

    private static void dropLoot(TelekineticBlock tracked, BlockPos pos, ServerPlayer owner) {
        // The source was removed without drops. This is its only loot/XP pass.
        Block.dropResources(tracked.state, tracked.level, pos, null,
                owner, ItemStack.EMPTY);
    }

    private static void damageEntities(TelekineticBlock tracked, Vec3 impact, ServerPlayer owner) {
        LivingEntity collisionTarget = currentCollisionTarget(tracked);
        List<LivingEntity> targets = tracked.collisionTargetId != null
                ? (collisionTarget == null ? List.<LivingEntity>of() : List.of(collisionTarget))
                : List.copyOf(tracked.level.getEntitiesOfClass(LivingEntity.class,
                        tracked.entity.getBoundingBox().inflate(1.0D),
                        entity -> !entity.getUUID().equals(owner.getUUID()) && entity.isAlive()));
        for (LivingEntity target : targets) {
            if (!target.isAlive()) {
                continue;
            }
            CombatAbilityEvents.runWithoutProcs(owner,
                    () -> target.hurt(tracked.level.damageSources().playerAttack(owner),
                            IMPACT_DAMAGE));
            if (target.isAlive()) {
                Vec3 away = target.position().subtract(impact);
                if (away.lengthSqr() > 1.0E-6D) {
                    target.setDeltaMovement(target.getDeltaMovement().add(
                            away.normalize().scale(0.45D).add(0.0D, 0.2D, 0.0D)));
                    target.hurtMarked = true;
                }
            }
        }
    }

    private static LivingEntity currentCollisionTarget(TelekineticBlock tracked) {
        if (tracked.collisionTargetId == null) {
            return null;
        }
        Entity entity = tracked.level.getEntity(tracked.collisionTargetId);
        return entity instanceof LivingEntity living ? living : null;
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void leftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof FallingBlockEntity entity)) {
            return;
        }
        TelekineticBlock tracked = ACTIVE.get(entity.getUUID());
        if (tracked == null || tracked.entity != entity) {
            return;
        }
        if (tracked.phase == Phase.LAUNCH && entity.level() == tracked.level
                && entity.isRemoved() && entity.onGround()) {
            // Vanilla can still remove a falling block on a landing tick. Treat
            // only that removal as an impact; a zero custom velocity is normal.
            impact(tracked, true);
        } else {
            // Chunk unload, dimension change, and mod removal are not impacts.
            despawn(tracked);
        }
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // A new ServerPlayer with the same UUID must not inherit a hover.
            cancelOwned(player);
        }
    }

    /** Restores a hovered source or resolves a launched block on owner cleanup. */
    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            if (tracked.ownerId.equals(player.getUUID())) {
                cancelOwned(tracked);
            }
        }
    }

    private static void cancelOwned(TelekineticBlock tracked) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.ownerId, id);
        if (tracked.phase == Phase.HOVER) {
            restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        } else if (!tracked.entity.isRemoved() && tracked.entity.level() == tracked.level) {
            dropLoot(tracked, BlockPos.containing(tracked.entity.position()), owner(tracked));
        }
        tracked.entity.discard();
    }

    /** Server shutdown discards transient entities without creating new drops. */
    public static void cancelAll() {
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            ACTIVE.remove(tracked.entity.getUUID(), tracked);
            tracked.entity.discard();
        }
        ACTIVE.clear();
        HOVER_BY_OWNER.clear();
    }

    private static void despawn(TelekineticBlock tracked) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.ownerId, id);
        if (tracked.phase == Phase.HOVER) {
            restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        }
        // A launched non-impact despawn deliberately creates no loot. Always
        // remove the visual entity as well; otherwise it can land and duplicate
        // the block after its tracked state has disappeared.
        tracked.entity.discard();
    }

    private static void restoreSource(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, 3);
        }
    }

    private enum Phase {
        HOVER,
        LAUNCH
    }

    private static final class TelekineticBlock {
        private final UUID ownerId;
        private final FallingBlockEntity entity;
        private final ServerLevel level;
        private final BlockState state;
        private final BlockPos sourcePos;
        private Phase phase = Phase.HOVER;
        private int age;
        private Vec3 lastPosition;
        private Vec3 launchVelocity = Vec3.ZERO;
        private UUID collisionTargetId;

        private TelekineticBlock(ServerPlayer owner, FallingBlockEntity entity,
                                 ServerLevel level, BlockState state, BlockPos sourcePos) {
            this.ownerId = owner.getUUID();
            this.entity = entity;
            this.level = level;
            this.state = state;
            this.sourcePos = sourcePos;
            this.lastPosition = entity.position();
        }
    }
}
