package magiciancraft.entity;

import magiciancraft.combat.VoidHeraldShield;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Night-milestone boss with skull, barrier, and overdrive phases. */
public final class VoidHeraldEntity extends Zombie {
    public static final int BASE_HEALTH = 250;
    public static final int HEALTH_PER_TIER = 75;
    public static final int MAX_MILESTONE_TIER = 6;
    private static final UUID OVERDRIVE_SPEED_ID = UUID.fromString(
            "4e7b3e1f-7b3f-4b2f-9f4f-000000000071");

    public enum Phase {
        PHASE_1,
        PHASE_2_BARRIER,
        PHASE_2_STUN,
        PHASE_3
    }

    private final ServerBossEvent bossEvent;
    private final VoidHeraldShield shield = new VoidHeraldShield();
    private Phase phase = Phase.PHASE_1;
    private int milestoneTier;
    private int abilityClock = 30;
    private boolean overdriveSpeedApplied;

    public VoidHeraldEntity(EntityType<? extends VoidHeraldEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.magiciancraft.boss_void_herald"));
        bossEvent = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.PROGRESS);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, BASE_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    public void setMilestoneTier(int tier) {
        milestoneTier = Math.max(0, Math.min(MAX_MILESTONE_TIER, tier));
        AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(BASE_HEALTH + HEALTH_PER_TIER * (long) milestoneTier);
            setHealth((float) health.getBaseValue());
        }
        getPersistentData().putInt("MilestoneTier", milestoneTier);
        bossEvent.setName(getDisplayName());
    }

    public int getMilestoneTier() {
        return milestoneTier;
    }

    public Phase getPhase() {
        return phase;
    }

    public boolean isBarrierActive() {
        return shield.isBarrierActive();
    }

    public int getStunRemainingTicks() {
        return shield.getStunTicks();
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || isRemoved()) {
            return;
        }
        bossEvent.setProgress(getMaxHealth() <= 0.0F ? 0.0F : getHealth() / getMaxHealth());
        if (!isAlive()) {
            return;
        }
        if (phase == Phase.PHASE_1 && getHealth() <= getMaxHealth() * 0.5F) {
            enterBarrier();
        }
        acquireTarget(level);
        switch (phase) {
            case PHASE_1 -> tickPhaseOne(level);
            case PHASE_2_BARRIER -> {
                setNoAi(true);
                emitBarrierParticles(level);
            }
            case PHASE_2_STUN -> tickStun(level);
            case PHASE_3 -> tickPhaseThree(level);
        }
    }

    private void acquireTarget(ServerLevel level) {
        LivingEntity current = getTarget();
        if (current != null && current.isAlive() && !current.isRemoved()) {
            return;
        }
        Player nearest = level.getNearestPlayer(this, 32.0D);
        if (nearest != null && nearest.isAlive()) {
            setTarget(nearest);
        }
    }

    private void tickPhaseOne(ServerLevel level) {
        abilityClock++;
        if (abilityClock < 60 || getTarget() == null) {
            return;
        }
        abilityClock = 0;
        VoidSkullProjectile skull = new VoidSkullProjectile(
                MagicianEffectEntities.VOID_SKULL.get(), level);
        skull.configure(this, getTarget());
        if (level.addFreshEntity(skull)) {
            level.playSound(null, blockPosition(), SoundEvents.WITHER_SHOOT,
                    SoundSource.HOSTILE, 0.8F, 0.65F);
        }
    }

    private void enterBarrier() {
        if (phase != Phase.PHASE_1 || !isAlive()) {
            return;
        }
        phase = Phase.PHASE_2_BARRIER;
        shield.setBarrierActive(true);
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        hurtMarked = true;
        if (level() instanceof ServerLevel level) {
            emitBarrierParticles(level);
            level.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK,
                    SoundSource.HOSTILE, 1.0F, 0.55F);
            for (Player player : level.players()) {
                player.displayClientMessage(Component.translatable(
                        "message.magiciancraft.boss_barrier"), true);
            }
        }
    }

    /** Ram contact is authorized by BatteringRamManager before this call. */
    public boolean shatterBarrierFromRam() {
        return shatterBarrier(true, false);
    }

    /** A direct Colossal Megalith impact is the other authorized shatter source. */
    public boolean shatterBarrierFromMegalith() {
        return shatterBarrier(false, true);
    }

    private boolean shatterBarrier(boolean ramContact, boolean megalithImpact) {
        if (!shield.shatter(ramContact, megalithImpact)) {
            return false;
        }
        phase = Phase.PHASE_2_STUN;
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        hurtMarked = true;
        if (level() instanceof ServerLevel level) {
            level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.HOSTILE, 1.2F, 0.65F);
            level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0D, getZ(),
                    48, 0.8D, 1.0D, 0.8D, 0.04D);
            for (Player player : level.players()) {
                player.displayClientMessage(Component.translatable(
                        "message.magiciancraft.boss_shattered"), true);
            }
        }
        return true;
    }

    private void tickStun(ServerLevel level) {
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        shield.tickStun();
        if (tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.8D, getZ(),
                    3, 0.35D, 0.45D, 0.35D, 0.01D);
        }
        if (!shield.isStunned()) {
            phase = Phase.PHASE_3;
            setNoAi(false);
            applyOverdriveSpeed();
            abilityClock = 0;
            hurtMarked = true;
        }
    }

    private void tickPhaseThree(ServerLevel level) {
        setNoAi(false);
        applyOverdriveSpeed();
        abilityClock++;
        if (abilityClock % 80 == 0) {
            radialShockwave(level);
        }
        if (abilityClock % 200 == 0) {
            summonElites(level);
        }
        if (tickCount % 3 == 0) {
            level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.2D, getZ(),
                    3, 0.45D, 0.65D, 0.45D, 0.015D);
        }
    }

    private void applyOverdriveSpeed() {
        if (overdriveSpeedApplied) {
            return;
        }
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            AttributeModifier previous = speed.getModifier(OVERDRIVE_SPEED_ID);
            if (previous != null) {
                speed.removeModifier(previous);
            }
            speed.addPermanentModifier(new AttributeModifier(OVERDRIVE_SPEED_ID,
                    "Void Herald Overdrive", 0.30D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        overdriveSpeedApplied = true;
    }

    private void radialShockwave(ServerLevel level) {
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI * 2.0D / 48.0D;
            level.sendParticles(ParticleTypes.PORTAL,
                    getX() + Math.cos(angle) * 3.0D, getY() + 0.25D,
                    getZ() + Math.sin(angle) * 3.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.9F, 0.55F);
        for (Player candidate : level.players()) {
            if (!(candidate instanceof ServerPlayer player) || player.distanceToSqr(this) > 36.0D) {
                continue;
            }
            player.hurt(level.damageSources().indirectMagic(this, this), 6.0F);
            Vec3 away = player.position().subtract(position()).multiply(1.0D, 0.0D, 1.0D);
            if (away.lengthSqr() < 1.0E-6D) {
                away = new Vec3(1.0D, 0.0D, 0.0D);
            }
            away = away.normalize();
            player.setDeltaMovement(away.x * 0.65D, 0.25D, away.z * 0.65D);
            player.hurtMarked = true;
        }
    }

    private void summonElites(ServerLevel level) {
        for (int i = 0; i < 2; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            Vec3 spawn = position().add(Math.cos(angle) * 3.0D, 0.0D, Math.sin(angle) * 3.0D);
            VoidSnatcherEntity minion = new VoidSnatcherEntity(
                    MagicianMobs.VOID_SNATCHER.get(), level);
            minion.moveTo(spawn.x, spawn.y, spawn.z, level.getRandom().nextFloat() * 360.0F, 0.0F);
            NightInvasionManager.markEliteMinion(minion,
                    getPersistentData().getLong("MagicianCraftBossNight"));
            minion.setTarget(getTarget());
            minion.setGlowingTag(true);
            level.addFreshEntity(minion);
        }
        level.playSound(null, blockPosition(), SoundEvents.RAID_HORN.value(),
                SoundSource.HOSTILE, 0.8F, 0.7F);
    }

    private void emitBarrierParticles(ServerLevel level) {
        if (tickCount % 3 != 0) {
            return;
        }
        level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0D, getZ(),
                8, 0.65D, 0.9D, 0.65D, 0.02D);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (shield.shouldBlockDamage()) {
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && phase == Phase.PHASE_1
                && getHealth() <= getMaxHealth() * 0.5F) {
            enterBarrier();
        }
        return hurt;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        bossEvent.removeAllPlayers();
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MilestoneTier", milestoneTier);
        tag.putInt("HeraldPhase", phase.ordinal());
        tag.putBoolean("HeraldBarrier", shield.isBarrierActive());
        tag.putInt("HeraldStun", shield.getStunTicks());
        tag.putBoolean("HeraldOverdrive", overdriveSpeedApplied);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        milestoneTier = Math.max(0, Math.min(MAX_MILESTONE_TIER, tag.getInt("MilestoneTier")));
        int savedPhase = tag.getInt("HeraldPhase");
        Phase[] phases = Phase.values();
        phase = savedPhase >= 0 && savedPhase < phases.length ? phases[savedPhase] : Phase.PHASE_1;
        shield.setBarrierActive(tag.getBoolean("HeraldBarrier"));
        shield.setStunTicks(tag.getInt("HeraldStun"));
        overdriveSpeedApplied = false;
        if (phase == Phase.PHASE_3) {
            applyOverdriveSpeed();
        }
    }
}
