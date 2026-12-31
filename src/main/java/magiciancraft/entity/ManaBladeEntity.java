package magiciancraft.entity;

import magiciancraft.combat.CombatAbilityEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/** A short-lived, piercing magic blade owned by a server player. */
public final class ManaBladeEntity extends MagicianEffectEntity {
    public static final double MAX_RANGE = 16.0D;
    public static final float DAMAGE = 8.0F;
    private static final double STEP_LENGTH = 0.85D;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(
            new Vector3f(0.08F, 0.88F, 1.0F), 1.0F);

    private UUID ownerId;
    private Vec3 direction = Vec3.ZERO;
    private double travelled;
    private final java.util.Set<java.util.UUID> hitIds = new java.util.HashSet<>();

    public ManaBladeEntity(EntityType<? extends ManaBladeEntity> type, Level level) {
        super(type, level);
    }

    /** Launches from the caster's eyes along the exact server look vector. */
    public void launch(ServerPlayer owner, Vec3 look) {
        ownerId = owner.getUUID();
        direction = look.lengthSqr() < 1.0E-6D ? new Vec3(0.0D, 0.0D, 1.0D) : look.normalize();
        travelled = 0.0D;
        hitIds.clear();
        Vec3 start = owner.getEyePosition().add(direction.scale(0.65D));
        setPos(start.x, start.y, start.z);
        float yaw = (float) (Math.atan2(-direction.x, direction.z) * 180.0D / Math.PI);
        setYRot(yaw);
        yRotO = yaw;
        hurtMarked = true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || isRemoved()) {
            return;
        }
        ServerPlayer owner = null;
        if (ownerId != null && level.getPlayerByUUID(ownerId) instanceof ServerPlayer player) {
            owner = player;
        }
        if (owner == null || !owner.isAlive() || owner.isRemoved()) {
            discard();
            return;
        }
        final ServerPlayer caster = owner;
        if (direction.lengthSqr() < 1.0E-6D || travelled >= MAX_RANGE) {
            discard();
            return;
        }

        double step = Math.min(STEP_LENGTH, MAX_RANGE - travelled);
        Vec3 start = position();
        Vec3 end = start.add(direction.scale(step));
        BlockHitResult blockHit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            setPos(blockHit.getLocation().x, blockHit.getLocation().y, blockHit.getLocation().z);
            discard();
            return;
        }

        AABB sweep = sweepBox(start, end);
        destroyProjectiles(level, caster, sweep);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, sweep,
                entity -> entity.isAlive() && !entity.isRemoved()
                        && entity.getType().getCategory() == MobCategory.MONSTER
                        && !hitIds.contains(entity.getUUID()))) {
            hitIds.add(mob.getUUID());
            CombatAbilityEvents.runWithoutProcs(caster, () -> mob.hurt(
                    level.damageSources().indirectMagic(this, caster), DAMAGE));
        }

        setPos(end.x, end.y, end.z);
        travelled += step;
        hurtMarked = true;
        level.sendParticles(TRAIL, getX(), getY() + 0.15D, getZ(),
                2, 0.10D, 0.10D, 0.10D, 0.0D);
        if (travelled >= MAX_RANGE) {
            discard();
        }
    }

    private void destroyProjectiles(ServerLevel level, ServerPlayer owner, AABB sweep) {
        for (Entity projectile : level.getEntitiesOfClass(Entity.class, sweep,
                entity -> entity instanceof AbstractArrow || entity instanceof Fireball)) {
            if (projectile instanceof Projectile tracked
                    && tracked.getOwner() == owner) {
                continue;
            }
            level.sendParticles(TRAIL, projectile.getX(), projectile.getY(), projectile.getZ(),
                    8, 0.18D, 0.18D, 0.18D, 0.01D);
            projectile.discard();
        }
    }

    private static AABB sweepBox(Vec3 start, Vec3 end) {
        return new AABB(
                Math.min(start.x, end.x), Math.min(start.y, end.y), Math.min(start.z, end.z),
                Math.max(start.x, end.x), Math.max(start.y, end.y), Math.max(start.z, end.z))
                .inflate(0.65D);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
        }
        tag.putDouble("DirectionX", direction.x);
        tag.putDouble("DirectionY", direction.y);
        tag.putDouble("DirectionZ", direction.z);
        tag.putDouble("Travelled", travelled);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        direction = new Vec3(tag.getDouble("DirectionX"), tag.getDouble("DirectionY"),
                tag.getDouble("DirectionZ"));
        travelled = tag.getDouble("Travelled");
    }
}
