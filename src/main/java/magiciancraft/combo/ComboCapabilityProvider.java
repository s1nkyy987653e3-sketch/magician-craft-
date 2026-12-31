package magiciancraft.combo;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

/** Player capability provider with clone-safe optional revival. */
public final class ComboCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    private final ComboData data = new ComboDataImpl();
    private LazyOptional<ComboData> optional = LazyOptional.of(() -> data);

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == ComboCapabilities.COMBO_CAPABILITY) {
            if (!optional.isPresent()) {
                optional = LazyOptional.of(() -> data);
            }
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        return data.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        data.deserializeNBT(tag);
    }

    public void invalidate() {
        optional.invalidate();
    }
}
