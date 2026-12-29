package magiciancraft.network;

import magiciancraft.skills.RadialWheelManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/** Client intent to assign one physical key; the server validates ownership. */
public final class UpdateAbilityKeybindC2SPacket {
    private static final int MAX_ID_LENGTH = 64;
    private final String abilityId;
    private final int keyCode;

    public UpdateAbilityKeybindC2SPacket(String abilityId, int keyCode) {
        this.abilityId = Objects.requireNonNull(abilityId, "abilityId");
        if (abilityId.length() > MAX_ID_LENGTH || keyCode < 0 || keyCode > 65535) {
            throw new IllegalArgumentException("Invalid ability keybind");
        }
        this.keyCode = keyCode;
    }

    public String getAbilityId() {
        return abilityId;
    }

    public int getKeyCode() {
        return keyCode;
    }

    public static void encode(UpdateAbilityKeybindC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUtf(packet.abilityId, MAX_ID_LENGTH);
        buffer.writeVarInt(packet.keyCode);
    }

    public static UpdateAbilityKeybindC2SPacket decode(FriendlyByteBuf buffer) {
        return new UpdateAbilityKeybindC2SPacket(buffer.readUtf(MAX_ID_LENGTH), buffer.readVarInt());
    }

    public static void handle(UpdateAbilityKeybindC2SPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data != null && !RadialWheelManager.updateKeybind(
                sender, data, packet.abilityId, packet.keyCode)) {
            SkillNetwork.sync(sender, data);
        }
    }
}
