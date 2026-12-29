package magiciancraft.network;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.SkillNode;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Authoritative server-to-client snapshot of skills, XP, wheels and keybinds. */
public final class SyncSkillsS2CPacket {
    private static final int MAX_SKILLS = 512;
    private static final int MAX_ABILITY_ID_LENGTH = 64;
    private static final int MAX_KEYBINDS = RadialAbility.values().length;
    private static final int MAX_MINING_SELECTION = 4;

    private final Set<String> unlockedSkills;
    private final int skillPoints;
    private final Map<ExperienceCategory, CategoryExperience> experience;
    private final int miningAbilitySelection;
    private final MagicStance magicStance;
    private final int telekinesisTier;
    private final List<String> miningWheel;
    private final List<String> combatWheel;
    private final Map<String, Integer> abilityKeybinds;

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
                RadialAbility.defaultWheel(MagicStance.COMBAT), Map.of());
    }

    /** Compatibility constructor for snapshots made before keybind synchronization. */
    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection, MagicStance magicStance,
                               int telekinesisTier, List<String> miningWheel, List<String> combatWheel) {
        this(unlockedSkills, skillPoints, experience, miningAbilitySelection, magicStance,
                telekinesisTier, miningWheel, combatWheel, Map.of());
    }

    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection, MagicStance magicStance,
                               int telekinesisTier, List<String> miningWheel, List<String> combatWheel,
                               Map<String, Integer> abilityKeybinds) {
        this.unlockedSkills = Set.copyOf(unlockedSkills);
        this.skillPoints = Math.max(0, skillPoints);
        this.miningAbilitySelection = Math.max(0, Math.min(MAX_MINING_SELECTION, miningAbilitySelection));
        this.magicStance = magicStance == null ? MagicStance.MINING : magicStance;
        this.telekinesisTier = Math.max(0, Math.min(3, telekinesisTier));
        this.miningWheel = normalizeWheel(miningWheel, MagicStance.MINING);
        this.combatWheel = normalizeWheel(combatWheel, MagicStance.COMBAT);
        this.abilityKeybinds = normalizeKeybinds(abilityKeybinds);
        EnumMap<ExperienceCategory, CategoryExperience> copy = new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            copy.put(category, experience.getOrDefault(category, CategoryExperience.EMPTY));
        }
        this.experience = Collections.unmodifiableMap(copy);
    }

    private static int inferTelekinesisTier(Collection<String> ids) {
        if (hasCanonical(ids, "mining_megalith")) {
            return 3;
        }
        if (hasCanonical(ids, "mining_arsenal") || hasCanonical(ids, "mining_abilities_4")) {
            return 2;
        }
        return hasCanonical(ids, "mining_quarry") || hasCanonical(ids, "mining_abilities_2") ? 1 : 0;
    }

    private static boolean hasCanonical(Collection<String> ids, String id) {
        String canonical = SkillNode.canonicalId(id);
        for (String candidate : ids) {
            if (id.equals(candidate) || (canonical != null && canonical.equals(SkillNode.canonicalId(candidate)))) {
                return true;
            }
        }
        return false;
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

    private static Map<String, Integer> normalizeKeybinds(Map<String, Integer> keybinds) {
        if (keybinds == null || keybinds.isEmpty()) {
            return Map.of();
        }
        if (keybinds.size() > MAX_KEYBINDS) {
            throw new IllegalArgumentException("Too many ability keybinds");
        }
        Map<String, Integer> copy = new HashMap<>();
        for (Map.Entry<String, Integer> entry : keybinds.entrySet()) {
            String id = entry.getKey();
            Integer keyCode = entry.getValue();
            if (RadialAbility.byId(id) == null || keyCode == null || keyCode <= 0 || keyCode > 65535) {
                throw new IllegalArgumentException("Invalid ability keybind");
            }
            if (copy.containsValue(keyCode)) {
                throw new IllegalArgumentException("Duplicate physical keybind");
            }
            copy.put(id, keyCode);
        }
        return Collections.unmodifiableMap(copy);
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

    public Map<String, Integer> getAbilityKeybinds() {
        return abilityKeybinds;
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
        buffer.writeVarInt(packet.abilityKeybinds.size());
        for (Map.Entry<String, Integer> entry : packet.abilityKeybinds.entrySet()) {
            buffer.writeUtf(entry.getKey(), MAX_ABILITY_ID_LENGTH);
            buffer.writeVarInt(entry.getValue());
        }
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
        int keybindCount = buffer.readVarInt();
        if (keybindCount < 0 || keybindCount > MAX_KEYBINDS) {
            throw new IllegalArgumentException("Invalid keybind count: " + keybindCount);
        }
        Map<String, Integer> keybinds = new HashMap<>();
        for (int i = 0; i < keybindCount; i++) {
            String id = buffer.readUtf(MAX_ABILITY_ID_LENGTH);
            int keyCode = buffer.readVarInt();
            if (keybinds.put(id, keyCode) != null) {
                throw new IllegalArgumentException("Duplicate ability keybind id");
            }
        }
        return new SyncSkillsS2CPacket(unlocked, points, experience, miningAbilitySelection,
                magicStance, telekinesisTier, miningWheel, combatWheel, keybinds);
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
