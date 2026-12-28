package magiciancraft.skills;

import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.mining.MiningAbilityManager;
import magiciancraft.mining.MiningSkills;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Server-authoritative radial layout validation and slot-based quick-cast. */
public final class RadialWheelManager {
    private RadialWheelManager() {
    }

    public static boolean update(ServerPlayer player, SkillData data, MagicStance stance,
                                 List<String> wheel) {
        if (player == null || data == null || stance == null || !isValidWheel(stance, wheel)) {
            return false;
        }
        data.setRadialWheel(stance, wheel);
        SkillNetwork.sync(player, data);
        return true;
    }

    private static boolean isValidWheel(MagicStance stance, List<String> wheel) {
        if (wheel == null || wheel.size() != RadialAbility.WHEEL_SLOTS) {
            return false;
        }
        for (String id : wheel) {
            if (id == null || id.isEmpty()) {
                continue;
            }
            RadialAbility ability = RadialAbility.byId(id);
            // Layouts may retain a temporarily locked default entry. Casting
            // still checks unlock state, while the editor palette only offers
            // currently unlocked abilities.
            if (ability == null || ability.getStance() != stance) {
                return false;
            }
        }
        return true;
    }

    public static RadialAbility getAssigned(ServerPlayer player, SkillData data, int slot) {
        if (player == null || data == null || slot < 0 || slot >= RadialAbility.WHEEL_SLOTS) {
            return null;
        }
        MagicStance stance = data.getMagicStance();
        String id = data.getRadialWheel(stance).get(slot);
        RadialAbility ability = RadialAbility.byId(id);
        return ability != null && ability.getStance() == stance && ability.isUnlocked(data)
                ? ability : null;
    }

    /** Resolves the slot on the server; the client never chooses an ability id. */
    public static boolean cast(ServerPlayer player, SkillData data, int slot) {
        RadialAbility ability = getAssigned(player, data, slot);
        if (ability == null) {
            return false;
        }
        if (ability == RadialAbility.TELEKINETIC_ARSENAL) {
            return MiningAbilityManager.activate(player, data, MiningSkills.Ability.TELEKINETIC_ARSENAL);
        }
        if (ability.getStance() == MagicStance.MINING) {
            MiningSkills.Ability mining = switch (ability) {
                case TITAN_SLAM -> MiningSkills.Ability.TITAN_SLAM;
                case TELEKINETIC_QUARRY -> MiningSkills.Ability.TELEKINETIC_QUARRY;
                case RAPID_FISTS -> MiningSkills.Ability.RAPID_FISTS;
                default -> null;
            };
            return mining != null && MiningAbilityManager.activate(player, data, mining);
        }
        return CombatAbilityEvents.activateRadial(player, data, ability);
    }
}
