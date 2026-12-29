package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.UUID;

/**
 * A falling-block renderer without vanilla falling-block ticking.
 *
 * <p>Quarry and the arsenal own movement and impact resolution. In particular,
 * the native FallingBlockEntity.tick method must not run: it can land on the
 * spawn position, create an item, or remove the visual before the server
 * decides that a launch collision happened.</p>
 */
public final class TelekineticBlockEntity extends FallingBlockEntity {
    public static final float ARSENAL_SCALE = 0.45F;
    public static final float MEGALITH_SCALE = 3.0F;
    private static final EntityDataAccessor<Float> ANIMATION_SCALE = SynchedEntityData.defineId(
            TelekineticBlockEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> MEGALITH_TIER = SynchedEntityData.defineId(
            TelekineticBlockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> MEGALITH_GROWTH = SynchedEntityData.defineId(
            TelekineticBlockEntity.class, EntityDataSerializers.FLOAT);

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

    /** Separate type lets the client renderer apply miniature scale without extra entity data. */
    public static final RegistryObject<EntityType<TelekineticBlockEntity>> ARSENAL_TYPE =
            ENTITY_TYPES.register("telekinetic_arsenal_block", () -> EntityType.Builder
                    .<TelekineticBlockEntity>of(TelekineticBlockEntity::new, MobCategory.MISC)
                    .sized(ARSENAL_SCALE, ARSENAL_SCALE)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .noSave()
                    .build(MagicianCraft.MODID + ":telekinetic_arsenal_block"));

    /** Megalith uses synced tier/growth data for its non-cubic Tier-2 shape. */
    public static final RegistryObject<EntityType<TelekineticBlockEntity>> MEGALITH_TYPE =
            ENTITY_TYPES.register("telekinetic_megalith_block", () -> EntityType.Builder
                    .<TelekineticBlockEntity>of(TelekineticBlockEntity::new, MobCategory.MISC)
                    .sized(0.98F * MEGALITH_SCALE, 0.98F * MEGALITH_SCALE)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .noSave()
                    .build(MagicianCraft.MODID + ":telekinetic_megalith_block"));

    public TelekineticBlockEntity(EntityType<TelekineticBlockEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(ANIMATION_SCALE, 1.0F);
        this.entityData.define(MEGALITH_TIER, 1);
        this.entityData.define(MEGALITH_GROWTH, 0.0F);
    }

    public boolean isMegalith() {
        return this.getType() == MEGALITH_TYPE.get();
    }

    public int getMegalithTier() {
        return Math.max(1, Math.min(2, this.entityData.get(MEGALITH_TIER)));
    }

    public void setMegalithTier(int tier) {
        this.entityData.set(MEGALITH_TIER, Math.max(1, Math.min(2, tier)));
    }

    /** Zero is normal size; one is the selected colossal form. */
    public float getMegalithGrowth() {
        return Math.max(0.0F, Math.min(1.0F, this.entityData.get(MEGALITH_GROWTH)));
    }

    public void setMegalithGrowth(float growth) {
        float safe = Float.isFinite(growth) ? growth : 0.0F;
        this.entityData.set(MEGALITH_GROWTH, Math.max(0.0F, Math.min(1.0F, safe)));
    }

    public float getAnimationScale() {
        return this.entityData.get(ANIMATION_SCALE);
    }

    public void setAnimationScale(float scale) {
        float safe = Float.isFinite(scale) ? scale : 1.0F;
        this.entityData.set(ANIMATION_SCALE, Math.max(0.05F, Math.min(MEGALITH_SCALE, safe)));
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }

    /** Creates an arsenal visual with its block state stored before the spawn packet is sent. */
    public static TelekineticBlockEntity createArsenal(Level level, BlockState state) {
        TelekineticBlockEntity entity = new TelekineticBlockEntity(ARSENAL_TYPE.get(), level);
        entity.setAnimationScale(1.0F);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", ARSENAL_TYPE.getId().toString());
        tag.putUUID("UUID", UUID.randomUUID());
        tag.put("Pos", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Motion", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Rotation", floatList(0.0F, 0.0F));
        tag.put("BlockState", NbtUtils.writeBlockState(state));
        tag.putBoolean("CancelDrop", true);
        tag.putBoolean("DropItem", false);
        tag.putBoolean("HurtEntities", false);
        tag.putBoolean("NoGravity", true);
        entity.load(tag);
        return entity;
    }

    /** Creates a normal-size Tier-1 Megalith visual. */
    public static TelekineticBlockEntity createMegalith(Level level, BlockState state) {
        return createMegalith(level, state, 1);
    }

    /** Creates a normal-size visual; growth is a separate stationary phase. */
    public static TelekineticBlockEntity createMegalith(Level level, BlockState state, int tier) {
        TelekineticBlockEntity entity = new TelekineticBlockEntity(MEGALITH_TYPE.get(), level);
        entity.setMegalithTier(tier);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", MEGALITH_TYPE.getId().toString());
        tag.putUUID("UUID", UUID.randomUUID());
        tag.put("Pos", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Motion", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Rotation", floatList(0.0F, 0.0F));
        tag.put("BlockState", NbtUtils.writeBlockState(state));
        tag.putBoolean("CancelDrop", true);
        tag.putBoolean("DropItem", false);
        tag.putBoolean("HurtEntities", false);
        tag.putBoolean("NoGravity", true);
        entity.load(tag);
        if (entity.getBlockState().isAir()) {
            throw new IllegalStateException("Could not create the Megalith block visual");
        }
        return entity;
    }

    private static ListTag doubleList(double... values) {
        ListTag list = new ListTag();
        for (double value : values) {
            list.add(DoubleTag.valueOf(value));
        }
        return list;
    }

    private static ListTag floatList(float... values) {
        ListTag list = new ListTag();
        for (float value : values) {
            list.add(FloatTag.valueOf(value));
        }
        return list;
    }

    /**
     * Explicitly retain FallingBlockEntity's block-state spawn contract. The
     * matching superclass recreateFromPacket restores Block.stateById(data).
     */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this, Block.getId(this.getBlockState()));
    }

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            // Entity.baseTick supplies client position interpolation. Do not
            // call FallingBlockEntity.tick(): its landing and drop logic would
            // race the server-owned impact handling.
            this.baseTick();
        } else {
            // The manager owns all server movement and collision checks.
            this.tickCount++;
        }
    }
}
