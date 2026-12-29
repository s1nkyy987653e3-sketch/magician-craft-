package magiciancraft.network;

import magiciancraft.skills.RadialAbility;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Authoritative cooldown snapshot used by the physical-key ability quickbar. */
public final class SyncAbilityCooldownsS2CPacket {
    private static final int MAX_ABILITY_ID_LENGTH = 64;

    /** Remaining and total duration are both in server game ticks. */
    public record Cooldown(int remainingTicks, int durationTicks) {
        public Cooldown {
            if (remainingTicks < 0 || durationTicks <= 0 || remainingTicks > durationTicks) {
                throw new IllegalArgumentException("Invalid ability cooldown");
            }
        }
    }

    private final Map<String, Cooldown> cooldowns;

    public SyncAbilityCooldownsS2CPacket(Map<String, Cooldown> cooldowns) {
        if (cooldowns == null || cooldowns.isEmpty()) {
            this.cooldowns = Map.of();
            return;
        }
        if (cooldowns.size() > RadialAbility.values().length) {
            throw new IllegalArgumentException("Too many ability cooldowns");
        }
        Map<String, Cooldown> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Cooldown> entry : cooldowns.entrySet()) {
            if (RadialAbility.byId(entry.getKey()) == null || entry.getValue() == null) {
                throw new IllegalArgumentException("Invalid ability cooldown id");
            }
            if (copy.put(entry.getKey(), entry.getValue()) != null) {
                throw new IllegalArgumentException("Duplicate ability cooldown id");
            }
        }
        this.cooldowns = Collections.unmodifiableMap(copy);
    }

    public Map<String, Cooldown> getCooldowns() {
        return cooldowns;
    }

    public static void encode(SyncAbilityCooldownsS2CPacket packet, FriendlyByteBuf buffer) {
        List<Map.Entry<String, Cooldown>> entries = new ArrayList<>(packet.cooldowns.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        buffer.writeVarInt(entries.size());
        for (Map.Entry<String, Cooldown> entry : entries) {
            buffer.writeUtf(entry.getKey(), MAX_ABILITY_ID_LENGTH);
            buffer.writeVarInt(entry.getValue().remainingTicks());
            buffer.writeVarInt(entry.getValue().durationTicks());
        }
    }

    public static SyncAbilityCooldownsS2CPacket decode(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > RadialAbility.values().length) {
            throw new IllegalArgumentException("Invalid ability cooldown count: " + size);
        }
        Map<String, Cooldown> cooldowns = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            String id = buffer.readUtf(MAX_ABILITY_ID_LENGTH);
            Cooldown cooldown = new Cooldown(buffer.readVarInt(), buffer.readVarInt());
            if (cooldowns.put(id, cooldown) != null) {
                throw new IllegalArgumentException("Duplicate ability cooldown id");
            }
        }
        return new SyncAbilityCooldownsS2CPacket(cooldowns);
    }

    /** Called on the client main thread by the registered client-only handler. */
    public static void handle(SyncAbilityCooldownsS2CPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientAbilityCooldowns(packet);
    }
}
