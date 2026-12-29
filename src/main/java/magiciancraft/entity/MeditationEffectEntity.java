package magiciancraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** World-space anchor for the spinning Meditation mesh rings. */
public final class MeditationEffectEntity extends MagicianEffectEntity {
    public MeditationEffectEntity(EntityType<MeditationEffectEntity> type, Level level) {
        super(type, level);
    }
}
