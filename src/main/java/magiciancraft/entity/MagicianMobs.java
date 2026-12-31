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

    public static final RegistryObject<EntityType<VoidSnatcherEntity>> VOID_SNATCHER =
            ENTITY_TYPES.register("void_snatcher", () -> EntityType.Builder
                    .<VoidSnatcherEntity>of(VoidSnatcherEntity::new, MobCategory.MONSTER)
                    .sized(0.8F, 2.1F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":void_snatcher"));

    public static final RegistryObject<EntityType<VoidHeraldEntity>> VOID_HERALD =
            ENTITY_TYPES.register("boss_void_herald", () -> EntityType.Builder
                    .<VoidHeraldEntity>of(VoidHeraldEntity::new, MobCategory.MONSTER)
                    .sized(1.35F, 3.0F).clientTrackingRange(12).updateInterval(1)
                    .build(MagicianCraft.MODID + ":boss_void_herald"));

    public static final RegistryObject<EntityType<PlagueBomberEntity>> CORRUPTED_BOMBER =
            ENTITY_TYPES.register("corrupted_bomber", () -> EntityType.Builder
                    .<PlagueBomberEntity>of(PlagueBomberEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.7F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":corrupted_bomber"));

    public static final RegistryObject<EntityType<VoidSorcererEntity>> CORRUPTED_SORCERER =
            ENTITY_TYPES.register("corrupted_sorcerer", () -> EntityType.Builder
                    .<VoidSorcererEntity>of(VoidSorcererEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":corrupted_sorcerer"));

    private MagicianMobs() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
