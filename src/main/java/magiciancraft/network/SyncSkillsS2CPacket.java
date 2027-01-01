package magiciancraft.network;

import magiciancraft.combo.ApexComboKeybinds;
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

/** Authoritative server-to-client snapshot of skills, levels, XP, wheels and keybinds. */
public final class SyncSkillsS2CPacket {
    private static final int MAX_SKILLS = 512;
    private static final int MAX_ABILITY_ID_LENGTH = 64;
    private static final int MAX_KEYBINDS = RadialAbility.values().length + 1;
    private static final int MAX_MINING_SELECTION = 4;

    private final Set<String> unlockedSkills;
    private final Map<String, Integer> skillLevels;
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
        this(unlockedSkills, skillPoints, experience, miningAbilitySelection, magicStance,
                telekinesisTier, miningWheel, combatWheel, abilityKeybinds,
                inferSkillLevels(unlockedSkills));
    }

    /** Full snapshot constructor including consolidated-node levels. */
    public SyncSkillsS2CPacket(Collection<String> unlockedSkills, int skillPoints,
                               Map<ExperienceCategory, CategoryExperience> experience,
                               int miningAbilitySelection, MagicStance magicStance,
                               int telekinesisTier, List<String> miningWheel, List<String> combatWheel,
                               Map<String, Integer> abilityKeybinds, Map<String, Integer> skillLevels) {
        Map<String, Integer> mergedLevels = inferSkillLevels(unlockedSkills);
        this.unlockedSkills = canonicalSkillIds(unlockedSkills);
        normalizeSkillLevels(skillLevels).forEach((id, level) ->
                mergedLevels.merge(id, level, Math::max));
        this.skillLevels = Collections.unmodifiableMap(mergedLevels);
        this.skillPoints = Math.max(0, skillPoints);
        this.miningAbilitySelection = Math.max(0, Math.min(MAX_MINING_SELECTION, miningAbilitySelection));
        this.magicStance = magicStance == null ? MagicStance.MINING : magicStance;
        this.telekinesisTier = Math.max(0, Math.min(3, telekinesisTier));
        this.miningWheel = normalizeWheel(miningWheel, MagicStance.MINING);
        this.combatWheel = normalizeWheel(combatWheel, MagicStance.COMBAT);
        this.abilityKeybinds = normalizeKeybinds(abilityKeybinds);
        Map<ExperienceCategory, CategoryExperience> experienceSnapshot =
                experience == null ? Map.of() : experience;
        EnumMap<ExperienceCategory, CategoryExperience> copy = new EnumMap<>(ExperienceCategory.class);
        for (ExperienceCategory category : ExperienceCategory.values()) {
            copy.put(category, experienceSnapshot.getOrDefault(category, CategoryExperience.EMPTY));
        }
        this.experience = Collections.unmodifiableMap(copy);
    }

    private static Set<String> canonicalSkillIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (String id : ids) {
            String canonical = SkillNode.canonicalId(id);
            if (canonical != null) {
                result.add(canonical);
            }
        }
        int apexCount = 0;
        for (String id : result) {
            SkillNode node = SkillNode.byId(id);
            if (node != null && node.isApex()) {
                apexCount++;
            }
        }
        if (apexCount > 1) {
            // A malformed snapshot must not expose a preferred Apex element.
            result.removeIf(id -> {
                SkillNode node = SkillNode.byId(id);
                return node != null && node.isApex();
            });
        }
        return Set.copyOf(result);
    }

    private static Map<String, Integer> inferSkillLevels(Collection<String> ids) {
        Map<String, Integer> result = new HashMap<>();
        if (ids == null) {
            return result;
        }
        for (String id : ids) {
            SkillNode node = SkillNode.canonicalNode(id);
            if (node != null && node.isMultiLevel()) {
                int level = Math.max(result.getOrDefault(node.getId(), 0), SkillNode.requiredLevel(id));
                result.put(node.getId(), Math.min(node.getMaxLevel(), level));
            }
        }
        if (hasCanonical(ids, "mining_megalith")) {
            result.put(SkillNode.TELEKINESIS.getId(), 2);
        }
        return result;
    }

    private static int inferTelekinesisTier(Collection<String> ids) {
        // Megalith was the legacy tier-three marker; keep that compatibility
        // view while the consolidated node itself only has levels one and two.
        if (hasCanonical(ids, "mining_megalith")) {
            return 3;
        }
        return inferSkillLevels(ids).getOrDefault(SkillNode.TELEKINESIS.getId(), 0);
    }

    private static boolean hasCanonical(Collection<String> ids, String id) {
        if (ids == null) {
            return false;
        }
        String canonical = SkillNode.canonicalId(id);
        for (String candidate : ids) {
            if (id.equals(candidate) || (canonical != null && canonical.equals(SkillNode.canonicalId(candidate)))) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Integer> normalizeSkillLevels(Map<String, Integer> levels) {
        if (levels == null || levels.isEmpty()) {
            return Map.of();
        }
        if (levels.size() > MAX_SKILLS) {
            throw new IllegalArgumentException("Too many skill levels");
        }
        Map<String, Integer> copy = new HashMap<>();
        for (Map.Entry<String, Integer> entry : levels.entrySet()) {
            SkillNode node = SkillNode.canonicalNode(entry.getKey());
            if (node == null || !node.isMultiLevel() || entry.getValue() == null
                    || entry.getValue() <= 0 || entry.getValue() > node.getMaxLevel()) {
                throw new IllegalArgumentException("Invalid skill level");
            }
            String canonical = node.getId();
            Integer previous = copy.put(canonical, entry.getValue());
            if (previous != null && !previous.equals(entry.getValue())) {
                throw new IllegalArgumentException("Conflicting skill level");
            }
        }
        return Collections.unmodifiableMap(copy);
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
            if ((RadialAbility.byId(id) == null && !ApexComboKeybinds.isApexKeybind(id))
                    || keyCode == null || keyCode <= 0 || keyCode > 65535) {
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

    public Map<String, Integer> getSkillLevels() {
        return skillLevels;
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
        buffer.writeVarInt(packet.skillLevels.size());
        List<Map.Entry<String, Integer>> levels = new ArrayList<>(packet.skillLevels.entrySet());
        levels.sort(Map.Entry.comparingByKey());
        for (Map.Entry<String, Integer> entry : levels) {
            buffer.writeUtf(entry.getKey(), 128);
            buffer.writeVarInt(entry.getValue());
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
        int levelCount = buffer.readVarInt();
        if (levelCount < 0 || levelCount > MAX_SKILLS) {
            throw new IllegalArgumentException("Invalid skill level count: " + levelCount);
        }
        Map<String, Integer> levels = new HashMap<>();
        for (int i = 0; i < levelCount; i++) {
            String id = buffer.readUtf(128);
            int level = buffer.readVarInt();
            if (levels.put(id, level) != null) {
                throw new IllegalArgumentException("Duplicate skill level id");
            }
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
                magicStance, telekinesisTier, miningWheel, combatWheel, keybinds, levels);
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
