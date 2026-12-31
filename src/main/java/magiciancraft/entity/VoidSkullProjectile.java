package magiciancraft.entity;

import magiciancraft.combat.CombatAbilityEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

/** Homing Herald skull; a perfect parry turns it back on its owner. */
public final class VoidSkullProjectile extends Projectile {
    public static final float REFLECTED_DAMAGE = 20.0F;
    private static final float IMPACT_DAMAGE = 6.0F;
    private static final int MAX_AGE_TICKS = 200;

    private UUID heraldId;
    private UUID targetId;
    private UUID reflectorId;
    private LivingEntity target;
    private boolean reflected;
    private int age;

    public VoidSkullProjectile(EntityType<? extends VoidSkullProjectile> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public void configure(VoidHeraldEntity herald, LivingEntity target) {
        this.heraldId = herald.getUUID();
        this.target = target;
        this.targetId = target == null ? null : target.getUUID();
        this.reflected = false;
        this.reflectorId = null;
        setOwner(herald);
        Vec3 start = herald.getEyePosition();
        setPos(start.x, start.y, start.z);
        hurtMarked = true;
    }

    public boolean isReflected() {
        return reflected;
    }

    /** Called only after Mana Shield has verified its perfect-parry window. */
    public boolean reflect(ServerPlayer player) {
        if (reflected || player == null || !(level() instanceof ServerLevel level)) {
            return false;
        }
        VoidHeraldEntity herald = null;
        if (getOwner() instanceof VoidHeraldEntity owner) {
            herald = owner;
        } else if (heraldId != null && level.getEntity(heraldId) instanceof VoidHeraldEntity boss) {
            herald = boss;
        }
        if (herald == null || !herald.isAlive() || herald.isRemoved()) {
            return false;
        }
        reflected = true;
        reflectorId = player.getUUID();
        heraldId = herald.getUUID();
        target = herald;
        targetId = herald.getUUID();
        setOwner(player);
        hurtMarked = true;
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || isRemoved()) {
            return;
        }
        if (++age > MAX_AGE_TICKS) {
            discard();
            return;
        }
        LivingEntity currentTarget = resolveTarget(level);
        if (currentTarget == null || !currentTarget.isAlive() || currentTarget.isRemoved()) {
            discard();
            return;
        }
        Vec3 offset = currentTarget.getEyePosition().subtract(position());
        if (offset.lengthSqr() < 1.0E-6D) {
            hitTarget(level, currentTarget);
            return;
        }
        Vec3 direction = offset.normalize();
        double speed = reflected ? 0.95D : 0.65D;
        Vec3 end = position().add(direction.scale(speed));
        BlockHitResult blockHit = level.clip(new ClipContext(position(), end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            discard();
            return;
        }

        AABB sweep = new AABB(
                Math.min(position().x, end.x), Math.min(position().y, end.y), Math.min(position().z, end.z),
                Math.max(position().x, end.x), Math.max(position().y, end.y), Math.max(position().z, end.z))
                .inflate(0.45D);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, sweep,
                candidate -> candidate != this && candidate.isAlive() && !candidate.isRemoved())) {
            if (!(entity instanceof LivingEntity living)
                    || !living.getUUID().equals(targetId) || entity == getOwner()) {
                continue;
            }
            hitTarget(level, living);
            return;
        }
        setPos(end.x, end.y, end.z);
        setDeltaMovement(direction.scale(speed));
        hurtMarked = true;
        level.sendParticles(ParticleTypes.PORTAL, getX(), getY(), getZ(),
                2, 0.10D, 0.10D, 0.10D, 0.01D);
    }

    private LivingEntity resolveTarget(ServerLevel level) {
        if (target != null && target.level() == level && target.isAlive()) {
            return target;
        }
        if (targetId != null && level.getEntity(targetId) instanceof LivingEntity living) {
            target = living;
            return living;
        }
        return null;
    }

    private void hitTarget(ServerLevel level, LivingEntity living) {
        if (reflected) {
            if (living instanceof VoidHeraldEntity herald && herald.getUUID().equals(heraldId)) {
                ServerPlayer reflector = null;
                if (reflectorId != null
                        && level.getPlayerByUUID(reflectorId) instanceof ServerPlayer player) {
                    reflector = player;
                }
                DamageSource source = level.damageSources().indirectMagic(this,
                        reflector == null ? herald : reflector);
                if (reflector != null) {
                    CombatAbilityEvents.runWithoutProcs(reflector,
                            () -> herald.hurt(source, REFLECTED_DAMAGE));
                } else {
                    herald.hurt(source, REFLECTED_DAMAGE);
                }
            }
            discard();
            return;
        }
        if (living instanceof ServerPlayer player) {
            player.hurt(level.damageSources().indirectMagic(this, getOwner()), IMPACT_DAMAGE);
            // A perfect parry cancels this hit and retargets the skull. Keep it
            // alive so its next tick travels toward the Herald instead.
            if (!reflected) {
                discard();
            }
        }
    }

    @Override
    protected void defineSynchedData() {
        // Projectile motion and ownership are server-owned; no client input is trusted.
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (heraldId != null) {
            tag.putUUID("Herald", heraldId);
        }
        if (targetId != null) {
            tag.putUUID("Target", targetId);
        }
        if (reflectorId != null) {
            tag.putUUID("Reflector", reflectorId);
        }
        tag.putBoolean("Reflected", reflected);
        tag.putInt("Age", age);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        heraldId = tag.hasUUID("Herald") ? tag.getUUID("Herald") : null;
        targetId = tag.hasUUID("Target") ? tag.getUUID("Target") : null;
        reflectorId = tag.hasUUID("Reflector") ? tag.getUUID("Reflector") : null;
        reflected = tag.getBoolean("Reflected");
        age = tag.getInt("Age");
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
