package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Authoritative server-to-client snapshot of skills, points and category XP. */
public final class SyncSkillsS2CPacket {
    private static final int MAX_SKILLS = 512;

    private final Set<String> unlockedSkills;
    private final int skillPoints;
    private final Map<ExperienceCategory, CategoryExperience> experience;
    private final int miningAbilitySelection;
    private final MagicStance magicStance;

    /** Kept for callers that only need the original skill snapshot. */
    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints) {
        this(unlockedSkills, skillPoints, Collections.emptyMap(), 0, MagicStance.MINING);
    }

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience) {
        this(unlockedSkills, skillPoints, experience, 0, MagicStance.MINING);
    }

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection) {
        this(unlockedSkills, skillPoints, experience, miningAbilitySelection, MagicStance.MINING);
    }

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection, MagicStance magicStance) {
        this.unlockedSkills = Set.copyOf(unlockedSkills);
        this.skillPoints = Math.max(0, skillPoints);
        this.miningAbilitySelection = Math.max(0, Math.min(3, miningAbilitySelection));
        this.magicStance = magicStance == null ? MagicStance.MINING : magicStance;
        EnumMap<ExperienceCategory, CategoryExperience> copy = new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            copy.put(category, experience.getOrDefault(category, CategoryExperience.EMPTY));
        }
        this.experience = Collections.unmodifiableMap(copy);
    }

    public Set<String> getUnlockedSkills() {
        return unlockedSkills;
    }

    public int getSkillPoints() {
        return skillPoints;
    }

    public Map<ExperienceCategory, CategoryExperience> getExperience() {
        return experience;
    }

    public int getMiningAbilitySelection() {
        return miningAbilitySelection;
    }

    public MagicStance getMagicStance() {
        return magicStance;
    }

    public CategoryExperience getProgress(ExperienceCategory category) {
        return experience.getOrDefault(category, CategoryExperience.EMPTY);
    }

    public static void encode(SyncSkillsS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.unlockedSkills.size());
        for (String id : packet.unlockedSkills) {
            buffer.writeUtf(id);
        }
        buffer.writeVarInt(packet.skillPoints);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            CategoryExperience value = packet.getProgress(category);
            buffer.writeFloat(value.xp());
            buffer.writeVarInt(value.level());
        }
        buffer.writeVarInt(packet.miningAbilitySelection);
        buffer.writeVarInt(packet.magicStance.ordinal());
    }

    public static SyncSkillsS2CPacket decode(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_SKILLS) {
            throw new IllegalArgumentException("Invalid skill count: " + size);
        }
        Set<String> unlocked = new HashSet<>();
        for (int i = 0; i < size; i++) {
            unlocked.add(buffer.readUtf(128));
        }
        int points = buffer.readVarInt();
        EnumMap<ExperienceCategory, CategoryExperience> experience =
                new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            float xp = buffer.readFloat();
            int level = buffer.readVarInt();
            experience.put(category, new CategoryExperience(xp, level));
        }
        int miningAbilitySelection = buffer.readVarInt();
        MagicStance magicStance = MagicStance.fromOrdinal(buffer.readVarInt());
        return new SyncSkillsS2CPacket(unlocked, points, experience, miningAbilitySelection, magicStance);
    }

    /** Called on the client main thread; the registered handler is client-only. */
    public static void handle(SyncSkillsS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientSync(packet);
    }
}
