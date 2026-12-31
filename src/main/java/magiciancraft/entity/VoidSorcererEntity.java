package magiciancraft.entity;

import magiciancraft.invasion.NightInvasionManager;
import magiciancraft.invasion.VoidSorcererBacklineGoal;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Night 9+ levitating backline caster with Aegis and Mending support abilities. */
public final class VoidSorcererEntity extends Witch {
    public static final int AEGIS_INTERVAL_TICKS = 120;
    public static final int MENDING_INTERVAL_TICKS = 90;
    public static final float AEGIS_ABSORPTION = 20.0F;
    public static final float MENDING_HEAL = 15.0F;
    public static final double AEGIS_RANGE = 16.0D;
    public static final double MENDING_RADIUS = 8.0D;
    public static final double MIN_STANDOFF_DISTANCE = 12.0D;
    public static final double MAX_STANDOFF_DISTANCE = 16.0D;
    public static final float MAGIC_XP_BONUS = 50.0F;

    private int aegisTimer = AEGIS_INTERVAL_TICKS;
    private int mendingTimer = MENDING_INTERVAL_TICKS;

    public VoidSorcererEntity(EntityType<? extends VoidSorcererEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Witch.createAttributes()
                .add(Attributes.MAX_HEALTH, 36.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.23D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        // Witch's drinking/healing goals are intentionally not inherited: the
        // Sorcerer has its own backline movement and support ability timers.
        goalSelector.addGoal(0, new VoidSorcererBacklineGoal(this));
        goalSelector.addGoal(1, new RangedAttackGoal(this, 1.0D, 40, 18.0F));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            emitClientAura();
            return;
        }
        if (!(level() instanceof ServerLevel level) || !isAlive() || isRemoved()) {
            return;
        }
        if (tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 0.25D, getZ(),
                    4, 0.35D, 0.25D, 0.35D, 0.01D);
        }
        if (--aegisTimer <= 0) {
            castAegis();
            aegisTimer = AEGIS_INTERVAL_TICKS;
        }
        if (--mendingTimer <= 0) {
            castMendingSurge();
            mendingTimer = MENDING_INTERVAL_TICKS;
        }
    }

    /** Shield the nearest damaged, grounded corrupted frontline ally. */
    public void castAegis() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Mob target = null;
        double bestDistance = AEGIS_RANGE * AEGIS_RANGE;
        for (Mob candidate : level.getEntitiesOfClass(Mob.class,
                getBoundingBox().inflate(AEGIS_RANGE), this::isAegisCandidate)) {
            double distance = distanceToSqr(candidate);
            if (distance <= bestDistance) {
                target = candidate;
                bestDistance = distance;
            }
        }
        if (target == null) {
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,
                AEGIS_INTERVAL_TICKS, 4, false, true, true));
        target.setAbsorptionAmount(Math.max(target.getAbsorptionAmount(), AEGIS_ABSORPTION));
        // 1.20.1 has no vanilla BARRIER particle; totem/end-rod rings
        // provide the same visible shield-burst language.
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + 1.0D,
                target.getZ(), 12, 0.35D, 0.55D, 0.35D, 0.01D);
        level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 0.8D,
                target.getZ(), 8, 0.25D, 0.35D, 0.25D, 0.01D);
        level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.HOSTILE, 0.65F, 1.25F);
    }

    private boolean isAegisCandidate(Mob candidate) {
        return candidate != this && candidate.isAlive() && !candidate.isRemoved()
                && candidate.onGround() && candidate.getHealth() < candidate.getMaxHealth()
                && NightInvasionManager.isCorrupted(candidate);
    }

    /** Restore 15 HP to every corrupted ally in the eight-block radius. */
    public void castMendingSurge() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        for (Mob ally : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(MENDING_RADIUS),
                candidate -> candidate.isAlive() && !candidate.isRemoved()
                        && NightInvasionManager.isCorrupted(candidate)
                        && candidate.distanceToSqr(this) <= MENDING_RADIUS * MENDING_RADIUS)) {
            ally.heal(MENDING_HEAL);
            level.sendParticles(ParticleTypes.ENTITY_EFFECT, ally.getX(), ally.getY() + 0.8D,
                    ally.getZ(), 6, 0.20D, 0.30D, 0.20D, 0.01D);
        }
        level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.HOSTILE, 0.55F, 1.35F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MagicianCraftAegisTimer", aegisTimer);
        tag.putInt("MagicianCraftMendingTimer", mendingTimer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        aegisTimer = tag.contains("MagicianCraftAegisTimer")
                ? Math.max(1, tag.getInt("MagicianCraftAegisTimer")) : AEGIS_INTERVAL_TICKS;
        mendingTimer = tag.contains("MagicianCraftMendingTimer")
                ? Math.max(1, tag.getInt("MagicianCraftMendingTimer")) : MENDING_INTERVAL_TICKS;
    }

    private void emitClientAura() {
        if (tickCount % 2 != 0) {
            return;
        }
        double angle = tickCount * 0.12D;
        double orbX = getX() + Math.cos(angle) * 0.65D;
        double orbY = getY() + 1.45D + Math.sin(angle * 1.7D) * 0.12D;
        double orbZ = getZ() + Math.sin(angle) * 0.65D;
        level().addParticle(ParticleTypes.END_ROD, orbX, orbY, orbZ, 0.0D, 0.02D, 0.0D);
        level().addParticle(ParticleTypes.PORTAL, getX(), getY() + 0.15D, getZ(),
                0.10D, 0.03D, 0.10D);
    }
}
