package magiciancraft.entity;

import magiciancraft.MagicianCraft;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Items introduced by Magician Craft gameplay systems. */
public final class MagicianItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MagicianCraft.MODID);

    public static final RegistryObject<Item> CORRUPTION_SHARD = ITEMS.register(
            "corruption_shard", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> VOID_HEART = ITEMS.register(
            "void_heart", () -> new Item(new Item.Properties().stacksTo(1)));

    private MagicianItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
