package magiciancraft.skills;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Default capability implementation with defensive NBT loading. */
public final class SkillDataImpl implements SkillData {
    private static final String UNLOCKED_KEY = "UnlockedSkills";
    private static final String POINTS_KEY = "SkillPoints";

    private final Set<String> unlockedSkills = new HashSet<>();
    private int skillPoints;

    public SkillDataImpl() {
        unlockedSkills.add(SkillTree.ROOT_ID);
    }

    @Override
    public Set<String> getUnlockedSkills() {
        return Collections.unmodifiableSet(new HashSet<>(unlockedSkills));
    }

    @Override
    public int getSkillPoints() {
        return skillPoints;
    }

    @Override
    public boolean isUnlocked(String id) {
        return SkillTree.ROOT_ID.equals(id) || unlockedSkills.contains(id);
    }

    @Override
    public void unlock(String id) {
        if (SkillNode.byId(id) != null) {
            unlockedSkills.add(id);
            unlockedSkills.add(SkillTree.ROOT_ID);
        }
    }

    @Override
    public void spendPoints(int amount) {
        if (amount < 0 || amount > skillPoints) {
            throw new IllegalArgumentException("Not enough skill points");
        }
        skillPoints -= amount;
    }

    @Override
    public void addPoints(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Points amount cannot be negative");
        }
        skillPoints = (int) Math.min(Integer.MAX_VALUE, (long) skillPoints + amount);
    }

    @Override
    public void copyFrom(SkillData other) {
        unlockedSkills.clear();
        unlockedSkills.addAll(other.getUnlockedSkills());
        unlockedSkills.add(SkillTree.ROOT_ID);
        skillPoints = Math.max(0, other.getSkillPoints());
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        ListTag unlocked = new ListTag();
        unlockedSkills.stream().sorted().forEach(id -> unlocked.add(StringTag.valueOf(id)));
        tag.put(UNLOCKED_KEY, unlocked);
        tag.putInt(POINTS_KEY, skillPoints);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        unlockedSkills.clear();
        unlockedSkills.add(SkillTree.ROOT_ID);
        ListTag unlocked = tag.getList(UNLOCKED_KEY, Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            String id = unlocked.getString(i);
            if (SkillNode.byId(id) != null) {
                unlockedSkills.add(id);
            }
        }
        skillPoints = Math.max(0, tag.getInt(POINTS_KEY));
    }
}
