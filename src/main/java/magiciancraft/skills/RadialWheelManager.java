package magiciancraft.skills;

import magiciancraft.characters.CharacterAbilityManager;
import magiciancraft.characters.EarthRuptureManager;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.combat.CombatSpellManager;
import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.combo.ApexComboSequence;
import magiciancraft.combo.ComboCapabilities;
import magiciancraft.combo.ComboData;
import magiciancraft.combo.ApexElement;
import magiciancraft.mana.LightOrbManager;
import magiciancraft.mana.MeditationManager;
import magiciancraft.mining.MiningAbilityManager;
import magiciancraft.mining.MiningSkills;
import magiciancraft.mining.TelekineticMegalithManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/** Server-authoritative radial layout, quick-cast, and physical-key dispatch. */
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
            // Locked default entries are safe to retain; casting checks unlocks.
            if (ability == null || !ability.isValidForStance(stance)) {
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
        return ability != null && ability.isValidForStance(stance) && ability.isUnlocked(data)
                ? ability : null;
    }

    /** Resolves the slot on the server; the client never chooses an ability id. */
    public static boolean cast(ServerPlayer player, SkillData data, int slot) {
        return castAbility(player, data, getAssigned(player, data, slot));
    }

    /** Dispatches an already validated ability without trusting a client id. */
    public static boolean castAbility(ServerPlayer player, SkillData data, RadialAbility ability) {
        if (player == null || data == null || ability == null
                || ApexComboSequence.isInputLocked(player)
                || !ability.isValidForStance(data.getMagicStance()) || !ability.isUnlocked(data)) {
            return false;
        }
        if (ability == RadialAbility.MEDITATION) {
            return MeditationManager.activate(player, data);
        }
        if (ability == RadialAbility.LIGHT_ORB) {
            return LightOrbManager.activate(player, data);
        }
        if (ability == RadialAbility.EARTH_RUPTURE) {
            return EarthRuptureManager.activate(player, data);
        }
        if (ability == RadialAbility.TELEKINETIC_ARSENAL) {
            return MiningAbilityManager.activate(player, data, MiningSkills.Ability.TELEKINETIC_ARSENAL);
        }
        if (ability == RadialAbility.MEGALITH) {
            return TelekineticMegalithManager.activate(player, data);
        }
        if (ability == RadialAbility.MANA_BLADE || ability == RadialAbility.FROST_NOVA) {
            return CombatSpellManager.activate(player, data, ability);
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
        if (ability == RadialAbility.DASH || ability == RadialAbility.DOUBLE_JUMP
                || ability == RadialAbility.FLIGHT) {
            return CharacterAbilityManager.activate(player, data, ability);
        }
        return CombatAbilityEvents.activateRadial(player, data, ability);
    }

    /** Resolves a physical key through the server-owned keybind map. */
    public static boolean castKeybind(ServerPlayer player, SkillData data, int keyCode) {
        if (player == null || data == null || keyCode <= 0) {
            return false;
        }
        for (Map.Entry<String, Integer> entry : data.getAbilityKeybinds().entrySet()) {
            if (entry.getValue() != null && entry.getValue() == keyCode) {
                if (ApexComboKeybinds.isApexKeybind(entry.getKey())) {
                    continue;
                }
                RadialAbility ability = RadialAbility.byId(entry.getKey());
                // R is reserved for the tap/hold Mana Mode and Meditation gesture.
                if (keyCode == 82) {
                    return false;
                }
                return castAbility(player, data, ability);
            }
        }
        return false;
    }

    /** Persists one server-owned physical-key assignment. */
    public static boolean updateKeybind(ServerPlayer player, SkillData data,
                                        String abilityId, int keyCode) {
        RadialAbility ability = RadialAbility.byId(abilityId);
        boolean apex = ApexComboKeybinds.isApexKeybind(abilityId);
        if (player == null || data == null || (ability == null && !apex)
                || keyCode < 0 || keyCode > 65535) {
            return false;
        }
        if (apex) {
            ComboData combo = ComboCapabilities.get(player).orElse(null);
            ApexElement element = combo == null ? ApexElement.NONE : combo.getUnlockedApexElement();
            if (keyCode != 0 && (element == ApexElement.NONE
                    || !data.isUnlocked(element.getNodeId()))) {
                return false;
            }
            if (keyCode == 82) {
                return false;
            }
            data.setAbilityKeybind(ApexComboKeybinds.ID, keyCode);
            SkillNetwork.sync(player, data);
            return true;
        }
        // Only unlocked abilities can receive a new binding. Clearing an old
        // binding remains allowed if progression state changes later.
        if (keyCode != 0 && !ability.isUnlocked(data)) {
            return false;
        }
        if (keyCode == 82) {
            return false;
        }
        // Reassigning a physical key gives it one unambiguous owner. The data
        // object removes the previous owner, matching the editor's optimistic
        // update instead of rejecting it and then restoring the old binding.
        data.setAbilityKeybind(ability.getId(), keyCode);
        SkillNetwork.sync(player, data);
        return true;
    }
}
