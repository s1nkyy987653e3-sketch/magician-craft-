package magiciancraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/** Shared non-physical anchor for client-rendered magician effects. */
public abstract class MagicianEffectEntity extends Entity {
    protected MagicianEffectEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        // Effect kind is determined by the concrete entity type.
    }

    @Override
    public void tick() {
        // Managers own server movement and lifetime. baseTick supplies normal
        // client interpolation without applying gravity or block collision.
        this.baseTick();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // Effects are transient and are never loaded from disk.
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // Effects are transient and are never saved.
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }
}
