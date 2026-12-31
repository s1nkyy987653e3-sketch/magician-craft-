package magiciancraft.skills;

import magiciancraft.MagicianCraft;
import magiciancraft.characters.CharacterAbilityManager;
import magiciancraft.characters.EarthRuptureManager;
import magiciancraft.combat.CombatSpellManager;
import magiciancraft.mana.LightOrbManager;
import magiciancraft.mana.MeditationManager;
import magiciancraft.mining.TelekineticArsenalManager;
import magiciancraft.mining.TelekineticMegalithManager;
import magiciancraft.network.SyncAbilityCooldownsS2CPacket;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/** Periodically publishes server cooldowns for the client ability quickbar. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class AbilityCooldownManager {
    private static final int SYNC_INTERVAL_TICKS = 5;
    private static long serverTicks;

    private AbilityCooldownManager() {
    }

    public static void sync(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Map<String, SyncAbilityCooldownsS2CPacket.Cooldown> values = new LinkedHashMap<>();
        for (RadialAbility ability : RadialAbility.values()) {
            int duration = duration(player, ability);
            if (duration <= 0) {
                continue;
            }
            int remaining = remaining(player, ability);
            values.put(ability.getId(), new SyncAbilityCooldownsS2CPacket.Cooldown(
                    Math.max(0, Math.min(duration, remaining)), duration));
        }
        SkillNetwork.sendAbilityCooldowns(player,
                new SyncAbilityCooldownsS2CPacket(values));
    }

    private static int duration(ServerPlayer player, RadialAbility ability) {
        return switch (ability) {
            case DASH -> CharacterAbilityManager.DASH_COOLDOWN_TICKS;
            case EARTH_RUPTURE -> EarthRuptureManager.COOLDOWN_TICKS;
            case LIGHT_ORB -> LightOrbManager.COOLDOWN_TICKS;
            case MEDITATION -> MeditationManager.COOLDOWN_TICKS;
            case MEGALITH -> TelekineticMegalithManager.COOLDOWN_TICKS;
            case MANA_BLADE -> CombatSpellManager.MANA_BLADE_COOLDOWN_TICKS;
            case FROST_NOVA -> CombatSpellManager.FROST_NOVA_COOLDOWN_TICKS;
            case TELEKINETIC_ARSENAL -> TelekineticArsenalManager.COOLDOWN_TICKS;
            default -> 0;
        };
    }

    private static int remaining(ServerPlayer player, RadialAbility ability) {
        return switch (ability) {
            case DASH -> CharacterAbilityManager.getDashCooldownRemainingTicks(player);
            case EARTH_RUPTURE -> EarthRuptureManager.getCooldownRemainingTicks(player);
            case LIGHT_ORB -> LightOrbManager.getCooldownRemainingTicks(player);
            case MEDITATION -> MeditationManager.getCooldownRemainingTicks(player);
            case MEGALITH -> TelekineticMegalithManager.getCooldownRemainingTicks(player);
            case MANA_BLADE -> CombatSpellManager.getCooldownRemainingTicks(player, ability);
            case FROST_NOVA -> CombatSpellManager.getCooldownRemainingTicks(player, ability);
            case TELEKINETIC_ARSENAL -> TelekineticArsenalManager.getCooldownRemainingTicks(player);
            default -> 0;
        };
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        serverTicks++;
        if (serverTicks % SYNC_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        serverTicks = 0L;
    }
}
