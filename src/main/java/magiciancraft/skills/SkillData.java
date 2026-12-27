package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;

import java.util.Set;

/** Persistent player skill state. The server capability is the source of truth. */
public interface SkillData {
    Set<String> getUnlockedSkills();

    int getSkillPoints();

    boolean isUnlocked(String id);

    void unlock(String id);

    void spendPoints(int amount);

    void addPoints(int amount);

    void copyFrom(SkillData other);

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag tag);
}
