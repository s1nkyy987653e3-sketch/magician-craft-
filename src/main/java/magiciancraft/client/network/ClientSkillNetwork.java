package magiciancraft.client.network;

import magiciancraft.network.SkillNetwork;
import magiciancraft.network.SyncSkillsS2CPacket;
import magiciancraft.network.UnlockSkillC2SPacket;
import magiciancraft.client.ClientSkillData;
import net.minecraft.client.Minecraft;

/** Client-only network entry points. */
public final class ClientSkillNetwork {
    private ClientSkillNetwork() {
    }

    /** Called from the client-only mod-bus setup. */
    public static void register() {
        SkillNetwork.setClientSyncHandler(ClientSkillNetwork::handleSync);
    }

    public static void handleSync(SyncSkillsS2CPacket packet) {
        ClientSkillData.update(packet.getUnlockedSkills(), packet.getSkillPoints(), packet.getExperience());
    }

    public static void requestUnlock(String skillId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            SkillNetwork.channel().sendToServer(new UnlockSkillC2SPacket(skillId));
        }
    }
}
