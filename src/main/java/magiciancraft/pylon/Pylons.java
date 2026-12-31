package magiciancraft.pylon;

import magiciancraft.MagicianCraft;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Blocks, block items, and the shared server-ticked pylon block entity. */
public final class Pylons {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MagicianCraft.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MagicianCraft.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MagicianCraft.MODID);

    public static final RegistryObject<Block> LAPIS = BLOCKS.register("pylon_lapis",
            () -> new PylonBlock(PylonType.LAPIS));
    public static final RegistryObject<Block> REDSTONE = BLOCKS.register("pylon_redstone",
            () -> new PylonBlock(PylonType.REDSTONE));
    public static final RegistryObject<Block> IRON = BLOCKS.register("pylon_iron",
            () -> new PylonBlock(PylonType.IRON));

    public static final RegistryObject<Item> LAPIS_ITEM = ITEMS.register("pylon_lapis",
            () -> new PylonBlockItem(LAPIS.get()));
    public static final RegistryObject<Item> REDSTONE_ITEM = ITEMS.register("pylon_redstone",
            () -> new PylonBlockItem(REDSTONE.get()));
    public static final RegistryObject<Item> IRON_ITEM = ITEMS.register("pylon_iron",
            () -> new PylonBlockItem(IRON.get()));

    public static final RegistryObject<BlockEntityType<PylonBlockEntity>> PYLON_ENTITY =
            BLOCK_ENTITIES.register("pylon", () -> BlockEntityType.Builder
                    .of(PylonBlockEntity::new, LAPIS.get(), REDSTONE.get(), IRON.get())
                    .build(null));

    private Pylons() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
    }

    public static PylonType typeForBlock(Block block) {
        if (block instanceof PylonBlock pylonBlock) {
            return pylonBlock.getType();
        }
        return null;
    }

    public static PylonType typeForItem(Item item) {
        if (item instanceof PylonBlockItem pylonItem) {
            return pylonItem.getType();
        }
        return null;
    }
}
