package magiciancraft.entity;

import magiciancraft.MagicianCraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registry for the Night Invasion escalation entities. */
public final class MagicianMobs {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MagicianCraft.MODID);

    public static final RegistryObject<EntityType<SeismicJuggernaut>> SEISMIC_JUGGERNAUT =
            ENTITY_TYPES.register("seismic_juggernaut", () -> EntityType.Builder
                    .<SeismicJuggernaut>of(SeismicJuggernaut::new, MobCategory.MONSTER)
                    .sized(1.1F, 2.5F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":seismic_juggernaut"));

    public static final RegistryObject<EntityType<VoidFlyer>> VOID_FLYER =
            ENTITY_TYPES.register("void_flyer", () -> EntityType.Builder
                    .<VoidFlyer>of(VoidFlyer::new, MobCategory.MONSTER)
                    .sized(0.9F, 0.5F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":void_flyer"));

    private MagicianMobs() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
