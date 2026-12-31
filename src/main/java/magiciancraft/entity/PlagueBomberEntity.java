package magiciancraft.entity;

import magiciancraft.invasion.PlagueBomberPylonGoal;
import magiciancraft.pylon.PylonNetwork;
import magiciancraft.rune.RuneRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/** Night 8+ corrupted Creeper with a short fuse and a caustic magic cloud. */
public final class PlagueBomberEntity extends Creeper {
    public static final double STANDARD_CREEPER_SPEED = 0.25D;
    public static final double SPEED_MULTIPLIER = 1.35D;
    public static final double PYLON_TARGET_RANGE = 14.0D;
    private static final double FUSE_TRIGGER_RANGE = 3.5D;
    private static final EntityDataAccessor<Integer> FUSE_TICKS =
            SynchedEntityData.defineId(PlagueBomberEntity.class, EntityDataSerializers.INT);
    private static final DustParticleOptions GREEN_EMBER = new DustParticleOptions(
            new Vector3f(0.08F, 0.35F, 0.12F), 1.0F);
    private static final DustParticleOptions PURPLE_EMBER = new DustParticleOptions(
            new Vector3f(0.48F, 0.04F, 0.72F), 1.0F);

    private boolean detonated;

    public PlagueBomberEntity(EntityType<? extends PlagueBomberEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Creeper.createAttributes()
                .add(Attributes.MAX_HEALTH, 24.0D)
                .add(Attributes.MOVEMENT_SPEED, STANDARD_CREEPER_SPEED * SPEED_MULTIPLIER)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        // Do not inherit CreeperSwellGoal: its vanilla fuse must never own
        // this entity's movement or detonation. Player pursuit is explicit.
        goalSelector.addGoal(0, new PlagueBomberPylonGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FUSE_TICKS, -1);
    }

    /** Keep vanilla's 30-tick explosive fuse disabled; our fuse owns detonation. */
    @Override
    public void setSwellDir(int direction) {
        super.setSwellDir(0);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(target);
        super.setSwellDir(0);
    }

    @Override
    public void ignite() {
        startFuse();
    }

    @Override
    public float getSwelling(float partialTick) {
        return getFuseProgress(partialTick);
    }

    public boolean isFuseActive() {
        return entityData.get(FUSE_TICKS) >= 0;
    }

    public int getFuseRemainingTicks() {
        return entityData.get(FUSE_TICKS);
    }

    public float getFuseProgress(float partialTick) {
        int remaining = getFuseRemainingTicks();
        return remaining < 0 ? 0.0F : RuneRules.fuseProgress(remaining, partialTick);
    }

    public void startFuse() {
        if (detonated || isRemoved() || isFuseActive()) {
            return;
        }
        entityData.set(FUSE_TICKS, RuneRules.PLAGUE_FUSE_TICKS);
        playHiss();
    }

    /** Blast Runes can force the caustic detonation instead of a normal explosion. */
    public void onBlastRune() {
        if (level() instanceof ServerLevel) {
            detonate();
        }
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            super.setSwellDir(0);
        }
        super.tick();
        if (level().isClientSide) {
            emitClientEmbers();
            return;
        }
        if (isRemoved() || !isAlive()) {
            return;
        }
        super.setSwellDir(0);
        tickPlagueFuse();
        if (tickCount % 4 == 0) {
            emitServerEmbers();
        }
    }

    private void tickPlagueFuse() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (!isFuseActive()) {
            if (hasCloseTarget(level)) {
                startFuse();
            }
            return;
        }
        int remaining = getFuseRemainingTicks() - 1;
        entityData.set(FUSE_TICKS, remaining);
        if (remaining > 0 && remaining % 4 == 0) {
            playHiss();
        }
        if (remaining <= 0) {
            detonate();
        }
    }

    private boolean hasCloseTarget(ServerLevel level) {
        double rangeSqr = FUSE_TRIGGER_RANGE * FUSE_TRIGGER_RANGE;
        for (Player player : level.getEntitiesOfClass(Player.class,
                getBoundingBox().inflate(FUSE_TRIGGER_RANGE),
                candidate -> candidate.isAlive() && !candidate.isSpectator())) {
            if (distanceToSqr(player) <= rangeSqr) {
                return true;
            }
        }
        BlockPos pylon = PylonNetwork.findNearestActive(level, blockPosition(), FUSE_TRIGGER_RANGE);
        return pylon != null && distanceToSqr(pylon.getX() + 0.5D,
                pylon.getY() + 0.5D, pylon.getZ() + 0.5D) <= rangeSqr;
    }

    private void playHiss() {
        if (level() instanceof ServerLevel level) {
            level.playSound(null, blockPosition(), SoundEvents.CREEPER_PRIMED,
                    SoundSource.HOSTILE, 1.0F, 1.85F);
        }
    }

    /** Create only the caustic cloud, then consume the Bomber. */
    public void detonate() {
        if (!(level() instanceof ServerLevel level) || detonated || isRemoved()) {
            return;
        }
        detonated = true;
        entityData.set(FUSE_TICKS, -1);
        PlagueCloudEntity cloud = new PlagueCloudEntity(level, this);
        level.addFreshEntity(cloud);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.75F, 1.25F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.4D, getZ(),
                16, 0.5D, 0.35D, 0.5D, 0.01D);
        discard();
        hurtMarked = true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MagicianCraftFuseTicks", getFuseRemainingTicks());
        tag.putBoolean("MagicianCraftDetonated", detonated);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        detonated = tag.getBoolean("MagicianCraftDetonated");
        int remaining = tag.contains("MagicianCraftFuseTicks") ? tag.getInt("MagicianCraftFuseTicks") : -1;
        entityData.set(FUSE_TICKS, detonated ? -1 : Math.max(-1, remaining));
        super.setSwellDir(0);
    }

    private void emitServerEmbers() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        level.sendParticles(GREEN_EMBER, getX() - 0.25D, getY() + 0.35D, getZ(),
                2, 0.12D, 0.18D, 0.12D, 0.01D);
        level.sendParticles(PURPLE_EMBER, getX() + 0.25D, getY() + 0.55D, getZ(),
                2, 0.12D, 0.18D, 0.12D, 0.01D);
    }

    private void emitClientEmbers() {
        if (tickCount % 3 != 0) {
            return;
        }
        double angle = tickCount * 0.17D;
        level().addParticle(GREEN_EMBER, getX() + Math.cos(angle) * 0.35D,
                getY() + 0.35D, getZ() + Math.sin(angle) * 0.35D, 0.0D, 0.03D, 0.0D);
        level().addParticle(PURPLE_EMBER, getX() - Math.cos(angle) * 0.35D,
                getY() + 0.65D, getZ() - Math.sin(angle) * 0.35D, 0.0D, 0.03D, 0.0D);
    }
}
