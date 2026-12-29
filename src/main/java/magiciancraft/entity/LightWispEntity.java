package magiciancraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A compact, non-physical warm-light wisp. */
public final class LightWispEntity extends MagicianEffectEntity {
    public LightWispEntity(EntityType<LightWispEntity> type, Level level) {
        super(type, level);
    }
}
