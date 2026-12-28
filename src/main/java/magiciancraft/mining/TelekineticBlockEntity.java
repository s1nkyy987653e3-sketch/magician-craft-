package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * A falling-block renderer without vanilla falling-block ticking.
 *
 * <p>Quarry owns movement and impact resolution. In particular, the native
 * FallingBlockEntity.tick method must not run: it can land on the spawn
 * position, create an item, or remove the visual before the server decides
 * that a launch collision happened.</p>
 */
public final class TelekineticBlockEntity extends FallingBlockEntity {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MagicianCraft.MODID);

    public static final RegistryObject<EntityType<TelekineticBlockEntity>> TYPE =
            ENTITY_TYPES.register("telekinetic_block", () -> EntityType.Builder
                    .<TelekineticBlockEntity>of(TelekineticBlockEntity::new, MobCategory.MISC)
                    .sized(0.98F, 0.98F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .noSave()
                    .build(MagicianCraft.MODID + ":telekinetic_block"));

    public TelekineticBlockEntity(EntityType<TelekineticBlockEntity> type, Level level) {
        super(type, level);
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }

    @Override
    public void tick() {
        // Intentionally no super.tick(). The manager updates this entity on
        // the server and the renderer only needs its synchronized position and
        // BlockState on the client.
    }
}
