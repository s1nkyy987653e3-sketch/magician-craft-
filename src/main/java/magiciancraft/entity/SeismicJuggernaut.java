package magiciancraft.entity;

import magiciancraft.invasion.PillarPoundGoal;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Heavy Night 3+ corrupted brute with a pillar-breaking attack. */
public final class SeismicJuggernaut extends Zombie {
    public SeismicJuggernaut(EntityType<? extends SeismicJuggernaut> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new PillarPoundGoal(this));
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel serverLevel && tickCount % 4 == 0) {
            serverLevel.sendParticles(ParticleTypes.PORTAL, getX(), getY() + getEyeHeight(), getZ(),
                    2, 0.18D, 0.12D, 0.18D, 0.01D);
        }
    }
}
