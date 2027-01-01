package magiciancraft.combo;

import magiciancraft.MagicianCraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Registers and recognizes the custom, caster-attributed Apex damage type. */
public final class ApexDamageTypes {
    public static final TagKey<DamageType> MAGIC = TagKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(MagicianCraft.MODID, "magic"));
    public static final ResourceKey<DamageType> APEX_MAGIC_KEY = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation(MagicianCraft.MODID, "apex_magic"));

    private static final DeferredRegister<DamageType> DAMAGE_TYPES =
            DeferredRegister.create(Registries.DAMAGE_TYPE, MagicianCraft.MODID);
    public static final RegistryObject<DamageType> APEX_MAGIC = DAMAGE_TYPES.register(
            "apex_magic", () -> new DamageType("apex_magic", 0.0F));

    private ApexDamageTypes() {
    }

    public static void register(IEventBus bus) {
        DAMAGE_TYPES.register(bus);
    }

    public static ApexDamageSource create(ServerLevel level, ServerPlayer caster) {
        if (level == null || caster == null) {
            throw new IllegalArgumentException("Apex damage requires a level and caster");
        }
        // DamageSources.source is private in Forge 1.20.1. Resolve the
        // registered holder directly so its data-pack tags remain attached.
        Holder<DamageType> type = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(APEX_MAGIC_KEY);
        return new ApexDamageSource(type, caster);
    }

    public static boolean isComboDamage(DamageSource source) {
        return source instanceof ApexDamageSource || (source != null && source.is(APEX_MAGIC_KEY));
    }

    public static boolean isMagic(DamageSource source) {
        return source != null && (source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(MAGIC));
    }
}
