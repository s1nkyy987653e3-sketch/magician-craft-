package magiciancraft.client.network;

import magiciancraft.network.SkillNetwork;
import magiciancraft.network.UnlockSkillC2SPacket;
import magiciancraft.client.ClientSkillData;
import net.minecraft.client.Minecraft;

import java.util.Collection;

/** Client-only network entry points. */
public final class ClientSkillNetwork {
    private ClientSkillNetwork() {
    }

    public static void handleSync(Collection<String> unlockedSkills, int skillPoints) {
        ClientSkillData.update(unlockedSkills, skillPoints);
    }

    public static void requestUnlock(String skillId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            SkillNetwork.channel().sendToServer(new UnlockSkillC2SPacket(skillId));
        }
    }
}
