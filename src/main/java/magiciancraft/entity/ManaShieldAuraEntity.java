package magiciancraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** World-space shield mesh, visible from both first- and third-person views. */
public final class ManaShieldAuraEntity extends MagicianEffectEntity {
    public ManaShieldAuraEntity(EntityType<ManaShieldAuraEntity> type, Level level) {
        super(type, level);
    }
}
