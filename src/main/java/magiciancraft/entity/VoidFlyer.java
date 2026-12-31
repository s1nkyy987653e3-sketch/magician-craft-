package magiciancraft.entity;

import magiciancraft.invasion.VoidFlyerDiveGoal;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Night 4+ Phantom-based corrupted aerial hunter. */
public final class VoidFlyer extends Phantom {
    public VoidFlyer(EntityType<? extends VoidFlyer> type, Level level) {
        super(type, level);
        setPhantomSize(1);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 24.0D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.35D)
                .add(Attributes.FLYING_SPEED, 0.42D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new VoidFlyerDiveGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel serverLevel && tickCount % 2 == 0) {
            serverLevel.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 0.2D, getZ(),
                    2, 0.16D, 0.08D, 0.16D, 0.01D);
        }
    }
}
