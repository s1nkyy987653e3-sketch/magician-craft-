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

    private MagicianEffectEntities() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
