package magiciancraft.pylon;

import magiciancraft.MagicianCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent pylon ownership and activation records. Records survive chunk
 * unloads, so an unloaded pylon still participates in its owner's territory.
 */
public final class PylonNetwork extends SavedData {
    private static final String DATA_KEY = MagicianCraft.MODID + "_pylon_network";
    private static final String RECORDS_KEY = "PylonRecords";
    private final Map<String, Record> records = new HashMap<>();

    public enum Activation {
        ACTIVATED,
        ALREADY_ACTIVE,
        OVERLOADED
    }

    public static final class Record {
        private String dimension;
        private BlockPos pos;
        private UUID owner;
        private PylonType type;
        private boolean active;

        private Record(String dimension, BlockPos pos, UUID owner, PylonType type, boolean active) {
            this.dimension = dimension;
            this.pos = pos;
            this.owner = owner;
            this.type = type;
            this.active = active;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dimension", dimension);
            tag.putLong("pos", pos.asLong());
            tag.putUUID("owner", owner);
            tag.putString("type", type.id());
            tag.putBoolean("active", active);
            return tag;
        }

        private static Record load(CompoundTag tag) {
            return new Record(tag.getString("dimension"), BlockPos.of(tag.getLong("pos")),
                    tag.getUUID("owner"), PylonType.byBlockId(tag.getString("type")),
                    tag.getBoolean("active"));
        }

        private String key() {
            return dimension + "@" + pos.asLong();
        }
    }

    private PylonNetwork() {
    }

    private PylonNetwork(CompoundTag tag) {
        ListTag list = tag.getList(RECORDS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Record record = Record.load(list.getCompound(i));
            if (record.owner != null && record.type != null) {
                records.put(record.key(), record);
            }
        }
    }

    public static PylonNetwork get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                PylonNetwork::new, PylonNetwork::new, DATA_KEY);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        records.values().stream().sorted(Comparator.comparing(Record::key))
                .forEach(record -> list.add(record.save()));
        tag.put(RECORDS_KEY, list);
        return tag;
    }

    /** Registers a newly placed pylon and reports whether it must be dormant. */
    public static boolean register(ServerLevel level, BlockPos pos, UUID owner, PylonType type) {
        PylonNetwork network = get(level);
        String key = key(level, pos);
        Record existing = network.records.get(key);
        if (existing != null) {
            existing.owner = owner;
            existing.type = type;
            int nearby = network.countActiveNearby(level, owner, pos, key);
            if (existing.active && nearby >= PylonRules.MAX_ACTIVE_PER_TERRITORY) {
                existing.active = false;
            }
            network.setDirty();
            return nearby >= PylonRules.MAX_ACTIVE_PER_TERRITORY;
        }
        Record record = new Record(level.dimension().location().toString(), pos.immutable(),
                owner, type, false);
        network.records.put(key, record);
        network.setDirty();
        return network.countActiveNearby(level, owner, pos, key)
                >= PylonRules.MAX_ACTIVE_PER_TERRITORY;
    }

    public static Activation activate(ServerLevel level, BlockPos pos, ServerPlayer player,
                                      PylonType type) {
        PylonNetwork network = get(level);
        UUID owner = player.getUUID();
        String key = key(level, pos);
        Record record = network.records.get(key);
        if (record == null) {
            network.register(level, pos, owner, type);
            record = network.records.get(key);
        }
        record.owner = owner;
        record.type = type;
        int nearby = network.countActiveNearby(level, owner, pos, key);
        if (nearby >= PylonRules.MAX_ACTIVE_PER_TERRITORY) {
            record.active = false;
            network.setDirty();
            return Activation.OVERLOADED;
        }
        if (record.active) {
            network.setDirty();
            return Activation.ALREADY_ACTIVE;
        }
        record.active = true;
        network.setDirty();
        return Activation.ACTIVATED;
    }

    public static void setActive(ServerLevel level, BlockPos pos, UUID owner,
                                 PylonType type, boolean active) {
        PylonNetwork network = get(level);
        Record record = network.records.get(key(level, pos));
        if (record == null) {
            network.register(level, pos, owner, type);
            record = network.records.get(key(level, pos));
        }
        record.owner = owner;
        record.type = type;
        String key = key(level, pos);
        record.active = active && network.countActiveNearby(level, owner, pos, key)
                < PylonRules.MAX_ACTIVE_PER_TERRITORY;
        network.setDirty();
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        PylonNetwork network = get(level);
        if (network.records.remove(key(level, pos)) != null) {
            network.setDirty();
        }
    }

    public static boolean isActive(ServerLevel level, BlockPos pos) {
        Record record = get(level).records.get(key(level, pos));
        return record != null && record.active;
    }

    /** Finds an active iron pylon for corrupted-mob targeting. */
    public static BlockPos findNearestIron(ServerLevel level, BlockPos from, double radius) {
        Record best = null;
        double bestDistance = radius * radius;
        for (Record record : get(level).records.values()) {
            if (!record.active || record.type != PylonType.IRON
                    || !record.dimension.equals(level.dimension().location().toString())) {
                continue;
            }
            double distance = record.pos.distSqr(from);
            if (distance <= bestDistance) {
                best = record;
                bestDistance = distance;
            }
        }
        return best == null ? null : best.pos;
    }

    /** Finds the nearest active pylon of any type for infrastructure attackers. */
    public static BlockPos findNearestActive(ServerLevel level, BlockPos from, double radius) {
        Record best = null;
        double bestDistance = radius * radius;
        for (Record record : get(level).records.values()) {
            if (!record.active || record.type == null
                    || !record.dimension.equals(level.dimension().location().toString())) {
                continue;
            }
            double distance = record.pos.distSqr(from);
            if (distance <= bestDistance) {
                best = record;
                bestDistance = distance;
            }
        }
        return best == null ? null : best.pos;
    }

    /** Deactivates excess active records deterministically in each local territory. */
    public static void reconcile(ServerLevel level) {
        PylonNetwork network = get(level);
        List<Record> active = new ArrayList<>();
        String dimension = level.dimension().location().toString();
        for (Record record : network.records.values()) {
            if (record.active && dimension.equals(record.dimension)) {
                active.add(record);
            }
        }
        active.sort(Comparator.comparing((Record record) -> record.owner.toString())
                .thenComparing(record -> record.pos.asLong()));
        List<Record> remove = new ArrayList<>();
        for (Record candidate : active) {
            int lowerNearby = 0;
            for (Record other : active) {
                if (other == candidate || !candidate.owner.equals(other.owner)) {
                    continue;
                }
                if (withinTerritory(other.pos, candidate.pos)
                        && other.key().compareTo(candidate.key()) < 0) {
                    lowerNearby++;
                }
            }
            if (lowerNearby >= PylonRules.MAX_ACTIVE_PER_TERRITORY) {
                remove.add(candidate);
            }
        }
        for (Record record : remove) {
            record.active = false;
            network.setDirty();
            if (level.getBlockEntity(record.pos) instanceof PylonBlockEntity pylon) {
                pylon.setDormant(true);
                pylon.setActive(false);
            }
        }
    }

    private static int countActiveNearby(ServerLevel level, UUID owner, BlockPos center,
                                         String excludedKey) {
        int count = 0;
        String dimension = level.dimension().location().toString();
        for (Record record : get(level).records.values()) {
            if (record.key().equals(excludedKey)) {
                continue;
            }
            if (record.active && owner.equals(record.owner)
                    && dimension.equals(record.dimension)
                    && withinTerritory(record.pos, center)) {
                count++;
            }
        }
        return count;
    }

    private static boolean withinTerritory(BlockPos first, BlockPos second) {
        return PylonRules.withinTerritory(first.getX(), first.getZ(), second.getX(), second.getZ());
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "@" + pos.asLong();
    }
}
