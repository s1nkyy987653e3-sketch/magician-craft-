package magiciancraft.client.network;

import magiciancraft.client.ClientApexCinematic;
import magiciancraft.client.ClientComboData;
import magiciancraft.network.ArsenalStateS2CPacket;
import magiciancraft.network.S2CCompleteApexCinematicPacket;
import magiciancraft.network.S2CStartApexCinematicPacket;
import magiciancraft.network.S2CSyncComboPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.SyncManaS2CPacket;
import magiciancraft.network.SyncManaShieldS2CPacket;
import magiciancraft.network.SyncAbilityCooldownsS2CPacket;
import magiciancraft.network.SyncSkillsS2CPacket;
import magiciancraft.network.UnlockSkillC2SPacket;
import magiciancraft.client.ClientAbilityCooldownData;
import magiciancraft.client.ClientArsenalData;
import magiciancraft.client.ClientCameraEffects;
import magiciancraft.client.ClientManaData;
import magiciancraft.client.ClientManaShieldData;
import magiciancraft.client.ClientMegalithData;
import magiciancraft.client.ClientSkillData;
import magiciancraft.client.ClientKeyBindings;
import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.client.gui.SkillTreeScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/** Client-only network entry points. */
public final class ClientSkillNetwork {
    private ClientSkillNetwork() {
    }

    /** Called from the client-only mod-bus setup. */
    public static void register() {
        SkillNetwork.setClientSyncHandler(ClientSkillNetwork::handleSync);
        SkillNetwork.setClientManaSyncHandler(ClientSkillNetwork::handleManaSync);
        SkillNetwork.setClientCombatVisualHandler(ClientCameraEffects::receive);
        SkillNetwork.setClientMiningVisualHandler(ClientCameraEffects::receiveMining);
        SkillNetwork.setClientMegalithTargetHandler(ClientMegalithData::update);
        SkillNetwork.setClientArsenalStateHandler(ClientArsenalData::update);
        SkillNetwork.setClientManaShieldHandler(ClientManaShieldData::update);
        SkillNetwork.setClientAbilityCooldownHandler(ClientAbilityCooldownData::update);
        SkillNetwork.setClientComboSyncHandler(ClientComboData::update);
        SkillNetwork.setClientApexStartHandler(ClientApexCinematic::start);
        SkillNetwork.setClientApexCompleteHandler(ClientApexCinematic::complete);
    }

    public static void handleSync(SyncSkillsS2CPacket packet) {
        ClientSkillData.update(packet.getUnlockedSkills(), packet.getSkillPoints(),
                packet.getExperience(), packet.getMiningAbilitySelection(), packet.getMagicStance(),
                packet.getTelekinesisTier(), packet.getRadialWheel(magiciancraft.skills.MagicStance.MINING),
                packet.getRadialWheel(magiciancraft.skills.MagicStance.COMBAT),
                packet.getAbilityKeybinds(), packet.getSkillLevels());
        int apexKey = packet.getAbilityKeybinds().getOrDefault(
                ApexComboKeybinds.ID, ApexComboKeybinds.DEFAULT_KEY_CODE);
        if (apexKey > 0) {
            ClientKeyBindings.APEX_COMBO.setKey(InputConstants.getKey(apexKey));
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.screen instanceof SkillTreeScreen screen) {
            screen.onSkillDataSync();
        }
    }

    public static void handleManaSync(SyncManaS2CPacket packet) {
        ClientManaData.update(packet.getCurrentMana(), packet.getMaxMana(),
                packet.getManaRegen(), packet.isManaActive());
    }

    public static void handleManaShieldSync(SyncManaShieldS2CPacket packet) {
        ClientManaShieldData.update(packet);
    }

    public static void requestUnlock(String skillId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            SkillNetwork.channel().sendToServer(new UnlockSkillC2SPacket(skillId));
        }
    }
}
