package magiciancraft.client;

import magiciancraft.network.SyncAbilityCooldownsS2CPacket;

import java.util.HashMap;
import java.util.Map;

/** Client mirror of the server cooldown snapshot, with smooth local ticking. */
public final class ClientAbilityCooldownData {
    private static Map<String, SyncAbilityCooldownsS2CPacket.Cooldown> cooldowns = Map.of();

    private ClientAbilityCooldownData() {
    }

    public static synchronized void update(SyncAbilityCooldownsS2CPacket packet) {
        if (packet == null) {
            clear();
            return;
        }
        cooldowns = Map.copyOf(packet.getCooldowns());
    }

    /** Called once per client tick; the next server snapshot corrects drift. */
    public static synchronized void tick() {
        if (cooldowns.isEmpty()) {
            return;
        }
        Map<String, SyncAbilityCooldownsS2CPacket.Cooldown> copy = new HashMap<>();
        for (Map.Entry<String, SyncAbilityCooldownsS2CPacket.Cooldown> entry : cooldowns.entrySet()) {
            SyncAbilityCooldownsS2CPacket.Cooldown value = entry.getValue();
            copy.put(entry.getKey(), new SyncAbilityCooldownsS2CPacket.Cooldown(
                    Math.max(0, value.remainingTicks() - 1), value.durationTicks()));
        }
        cooldowns = Map.copyOf(copy);
    }

    public static synchronized int getRemainingTicks(String abilityId) {
        SyncAbilityCooldownsS2CPacket.Cooldown value = cooldowns.get(abilityId);
        return value == null ? 0 : value.remainingTicks();
    }

    public static synchronized int getDurationTicks(String abilityId) {
        SyncAbilityCooldownsS2CPacket.Cooldown value = cooldowns.get(abilityId);
        return value == null ? 0 : value.durationTicks();
    }

    public static synchronized void clear() {
        cooldowns = Map.of();
    }
}
