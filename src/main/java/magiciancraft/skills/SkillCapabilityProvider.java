package magiciancraft.skills;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

/** Attaches and serializes the player skill capability. */
public final class SkillCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    private final SkillData data = new SkillDataImpl();
    private LazyOptional<SkillData> optional = LazyOptional.of(() -> data);

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == SkillCapabilities.SKILLS_CAPABILITY) {
            // CapabilityProvider.reviveCaps() revives the entity dispatcher, but
            // does not revive an already-invalidated LazyOptional. Recreate the
            // optional around the same data so PlayerEvent.Clone can copy it on
            // both death and non-death respawn paths.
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
