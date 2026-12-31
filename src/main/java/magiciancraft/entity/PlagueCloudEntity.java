package magiciancraft.entity;

import magiciancraft.rune.RuneRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Persistent caustic cloud left by a Plague Bomber; no block-breaking explosion. */
public final class PlagueCloudEntity extends AreaEffectCloud {
    public PlagueCloudEntity(EntityType<? extends PlagueCloudEntity> type, Level level) {
        super(type, level);
        configurePlagueCloud();
    }

    public PlagueCloudEntity(Level level, Entity source) {
        this(MagicianEffectEntities.PLAGUE_CLOUD.get(), level);
        setPos(source.getX(), source.getY(), source.getZ());
    }

    private void configurePlagueCloud() {
        setRadius(RuneRules.PLAGUE_CLOUD_RADIUS);
        setDuration(RuneRules.PLAGUE_CLOUD_DURATION_TICKS);
        setWaitTime(0);
        setParticle(net.minecraft.core.particles.ParticleTypes.WITCH);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || isRemoved()
                || tickCount % RuneRules.PLAGUE_CLOUD_DAMAGE_INTERVAL != 0) {
            return;
        }
        double radius = getRadius();
        AABB area = getBoundingBox().inflate(radius);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                candidate -> candidate.isAlive() && !candidate.isSpectator())) {
            if (player.distanceToSqr(position()) <= radius * radius) {
                // The cloud is both direct and indirect source, making a
                // Perfect Parry able to identify and erase this exact cloud.
                player.hurt(level.damageSources().indirectMagic(this, this),
                        RuneRules.PLAGUE_CLOUD_DAMAGE);
            }
        }
    }
}
