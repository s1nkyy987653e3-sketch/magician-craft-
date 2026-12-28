package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Authoritative server-to-client snapshot of skills, points, XP and radial layouts. */
public final class SyncSkillsS2CPacket {
    private static final int MAX_SKILLS = 512;
    private static final int MAX_ABILITY_ID_LENGTH = 64;

    private final Set<String> unlockedSkills;
    private final int skillPoints;
    private final Map<ExperienceCategory, CategoryExperience> experience;
    private final int miningAbilitySelection;
    private final MagicStance magicStance;
    private final int telekinesisTier;
    private final List<String> miningWheel;
    private final List<String> combatWheel;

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
        this(unlockedSkills, skillPoints, experience, miningAbilitySelection, magicStance,
                inferTelekinesisTier(unlockedSkills), RadialAbility.defaultWheel(MagicStance.MINING),
                RadialAbility.defaultWheel(MagicStance.COMBAT));
    }

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection, MagicStance magicStance,
                               int telekinesisTier, List<String> miningWheel, List<String> combatWheel) {
        this.unlockedSkills = Set.copyOf(unlockedSkills);
        this.skillPoints = Math.max(0, skillPoints);
        this.miningAbilitySelection = Math.max(0, Math.min(3, miningAbilitySelection));
        this.magicStance = magicStance == null ? MagicStance.MINING : magicStance;
        this.telekinesisTier = Math.max(0, Math.min(2, telekinesisTier));
        this.miningWheel = normalizeWheel(miningWheel, MagicStance.MINING);
        this.combatWheel = normalizeWheel(combatWheel, MagicStance.COMBAT);
        EnumMap<ExperienceCategory, CategoryExperience> copy = new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            copy.put(category, experience.getOrDefault(category, CategoryExperience.EMPTY));
        }
        this.experience = Collections.unmodifiableMap(copy);
    }

    private static int inferTelekinesisTier(Collection<String> ids) {
        if (ids.contains("mining_abilities_4")) {
            return 2;
        }
        return ids.contains("mining_abilities_2") ? 1 : 0;
    }

    private static List<String> normalizeWheel(List<String> wheel, MagicStance stance) {
        if (wheel == null || wheel.size() != RadialAbility.WHEEL_SLOTS) {
            if (wheel != null) {
                throw new IllegalArgumentException("A radial wheel must contain exactly eight slots");
            }
            return List.copyOf(RadialAbility.defaultWheel(stance));
        }
        List<String> copy = new ArrayList<>(RadialAbility.WHEEL_SLOTS);
        for (String id : wheel) {
            String safe = id == null ? "" : id;
            if (safe.length() > MAX_ABILITY_ID_LENGTH) {
                throw new IllegalArgumentException("Radial ability id is too long");
            }
            copy.add(safe);
        }
        return List.copyOf(copy);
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

    public int getTelekinesisTier() {
        return telekinesisTier;
    }

    public List<String> getRadialWheel(MagicStance stance) {
        return stance == MagicStance.COMBAT ? combatWheel : miningWheel;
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
        buffer.writeVarInt(packet.telekinesisTier);
        writeWheel(buffer, packet.miningWheel);
        writeWheel(buffer, packet.combatWheel);
    }

    private static void writeWheel(FriendlyByteBuf buffer, List<String> wheel) {
        buffer.writeVarInt(wheel.size());
        for (String id : wheel) {
            buffer.writeUtf(id, MAX_ABILITY_ID_LENGTH);
        }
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
        int telekinesisTier = buffer.readVarInt();
        List<String> miningWheel = readWheel(buffer);
        List<String> combatWheel = readWheel(buffer);
        return new SyncSkillsS2CPacket(unlocked, points, experience, miningAbilitySelection,
                magicStance, telekinesisTier, miningWheel, combatWheel);
    }

    private static List<String> readWheel(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size != RadialAbility.WHEEL_SLOTS) {
            throw new IllegalArgumentException("Invalid radial wheel size: " + size);
        }
        List<String> wheel = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            wheel.add(buffer.readUtf(MAX_ABILITY_ID_LENGTH));
        }
        return wheel;
    }

    /** Called on the client main thread; the registered handler is client-only. */
    public static void handle(SyncSkillsS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientSync(packet);
    }
}
