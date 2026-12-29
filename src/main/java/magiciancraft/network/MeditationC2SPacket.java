package magiciancraft.network;

import magiciancraft.mana.MeditationManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/** Client intent for the R-hold Meditation channel or its movement cancellation. */
public final class MeditationC2SPacket {
    public enum Action {
        START,
        CANCEL
    }

    private final Action action;

    public MeditationC2SPacket(Action action) {
        this.action = Objects.requireNonNull(action, "action");
    }

    public Action getAction() {
        return action;
    }

    public static void encode(MeditationC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.action.ordinal());
    }

    public static MeditationC2SPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        Action[] actions = Action.values();
        if (ordinal < 0 || ordinal >= actions.length) {
            throw new IllegalArgumentException("Invalid Meditation action: " + ordinal);
        }
        return new MeditationC2SPacket(actions[ordinal]);
    }

    public static void handle(MeditationC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data == null) {
            return;
        }
        if (packet.action == Action.START) {
            // R-hold START is idempotent. Wheel/keybind activation retains its
            // toggle behavior, but a second START must not cancel a channel.
            if (!MeditationManager.isActive(sender)) {
                MeditationManager.activate(sender, data);
            }
        } else {
            MeditationManager.cancel(sender, false);
        }
    }
}
