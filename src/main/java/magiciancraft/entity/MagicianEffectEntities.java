package magiciancraft.entity;

import magiciancraft.MagicianCraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registry for transient visual effect anchors. */
public final class MagicianEffectEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MagicianCraft.MODID);

    public static final RegistryObject<EntityType<ManaShieldAuraEntity>> SHIELD =
            ENTITY_TYPES.register("mana_shield_aura", () -> EntityType.Builder
                    .<ManaShieldAuraEntity>of(ManaShieldAuraEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build(MagicianCraft.MODID + ":mana_shield_aura"));

    public static final RegistryObject<EntityType<MeditationEffectEntity>> MEDITATION =
            ENTITY_TYPES.register("meditation_rings", () -> EntityType.Builder
                    .<MeditationEffectEntity>of(MeditationEffectEntity::new, MobCategory.MISC)
                    .sized(3.0F, 3.0F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build(MagicianCraft.MODID + ":meditation_rings"));

    public static final RegistryObject<EntityType<LightWispEntity>> LIGHT_WISP =
            ENTITY_TYPES.register("light_wisp", () -> EntityType.Builder
                    .<LightWispEntity>of(LightWispEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build(MagicianCraft.MODID + ":light_wisp"));

    public static final RegistryObject<EntityType<ManaBladeEntity>> MANA_BLADE =
            ENTITY_TYPES.register("mana_blade", () -> EntityType.Builder
                    .<ManaBladeEntity>of(ManaBladeEntity::new, MobCategory.MISC)
                    .sized(0.65F, 0.65F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build(MagicianCraft.MODID + ":mana_blade"));

    public static final RegistryObject<EntityType<VoidSkullProjectile>> VOID_SKULL =
            ENTITY_TYPES.register("void_skull", () -> EntityType.Builder
                    .<VoidSkullProjectile>of(VoidSkullProjectile::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build(MagicianCraft.MODID + ":void_skull"));

    public static final RegistryObject<EntityType<PlagueCloudEntity>> PLAGUE_CLOUD =
            ENTITY_TYPES.register("plague_cloud", () -> EntityType.Builder
                    .<PlagueCloudEntity>of(PlagueCloudEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1)
                    .build(MagicianCraft.MODID + ":plague_cloud"));

    private MagicianEffectEntities() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
