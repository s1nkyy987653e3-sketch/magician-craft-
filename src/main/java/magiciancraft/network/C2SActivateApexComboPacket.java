package magiciancraft.network;

import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.combo.ApexComboManager;
import magiciancraft.combo.ComboCapabilities;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Request only: the server validates the saved key, charge, unlock and player state. */
public final class C2SActivateApexComboPacket {
    private final int keyCode;

    public C2SActivateApexComboPacket() {
        this(ApexComboKeybinds.DEFAULT_KEY_CODE);
    }

    public C2SActivateApexComboPacket(int keyCode) {
        if (keyCode < 0 || keyCode > 65535) {
            throw new IllegalArgumentException("Invalid Apex key code");
        }
        this.keyCode = keyCode;
    }

    public int getKeyCode() {
        return keyCode;
    }

    public static void encode(C2SActivateApexComboPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.keyCode);
    }

    public static C2SActivateApexComboPacket decode(FriendlyByteBuf buffer) {
        return new C2SActivateApexComboPacket(buffer.readVarInt());
    }

    public static void handle(C2SActivateApexComboPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData skills = SkillCapabilities.get(sender).orElse(null);
        var combo = ComboCapabilities.get(sender).orElse(null);
        ApexComboManager.activate(sender, skills, combo, packet.keyCode);
    }
}
