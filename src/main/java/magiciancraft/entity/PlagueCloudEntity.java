package magiciancraft.entity;

import magiciancraft.rune.RuneRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.area_effect.AreaEffectCloud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Caustic cloud left by a Plague Bomber; no block-breaking vanilla explosion. */
public final class PlagueCloudEntity extends AreaEffectCloud {
    private final Entity plagueSource;

    public PlagueCloudEntity(Level level, Entity source) {
        super(EntityType.AREA_EFFECT_CLOUD, level);
        this.plagueSource = source;
        setPos(source.getX(), source.getY(), source.getZ());
        setRadius(RuneRules.PLAGUE_CLOUD_RADIUS);
        setDuration(RuneRules.PLAGUE_CLOUD_DURATION_TICKS);
        setWaitTime(0);
        setParticle(net.minecraft.core.particles.ParticleTypes.WITCH);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || isRemoved() || tickCount % RuneRules.PLAGUE_CLOUD_DAMAGE_INTERVAL != 0) {
            return;
        }
        double radius = getRadius();
        AABB area = getBoundingBox().inflate(radius);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                candidate -> candidate.isAlive() && !candidate.isSpectator())) {
            if (player.distanceToSqr(position()) <= radius * radius) {
                player.hurt(level.damageSources().indirectMagic(this, plagueSource),
                        RuneRules.PLAGUE_CLOUD_DAMAGE);
            }
        }
    }
}
