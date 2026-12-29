package magiciancraft.network;

import magiciancraft.characters.CharacterAbilityManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client jump intent; the server decides whether an airborne jump is legal. */
public final class DoubleJumpC2SPacket {
    public static void encode(DoubleJumpC2SPacket packet, FriendlyByteBuf buffer) {
        // Intentionally empty: no velocity or player state is trusted.
    }

    public static DoubleJumpC2SPacket decode(FriendlyByteBuf buffer) {
        return new DoubleJumpC2SPacket();
    }

    public static void handle(DoubleJumpC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null) {
            CharacterAbilityManager.tryDoubleJump(sender, data);
        }
    }
}
