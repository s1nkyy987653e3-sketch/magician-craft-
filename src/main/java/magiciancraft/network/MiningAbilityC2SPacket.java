package magiciancraft.network;

import magiciancraft.mining.MiningAbilityManager;
import magiciancraft.mining.TelekineticQuarryManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/** Client intent for mining selection/activation; never a client-authoritative action. */
public final class MiningAbilityC2SPacket {
    public enum Action {
        ACTIVATE,
        ACTIVATE_TITAN_SLAM,
        CYCLE,
        LAUNCH
    }

    private final Action action;

    public MiningAbilityC2SPacket(Action action) {
        this.action = Objects.requireNonNull(action, "action");
    }

    public Action getAction() {
        return action;
    }

    public static void encode(MiningAbilityC2SPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.action.ordinal());
    }

    public static MiningAbilityC2SPacket decode(FriendlyByteBuf buffer) {
        int ordinal = buffer.readVarInt();
        Action[] actions = Action.values();
        if (ordinal < 0 || ordinal >= actions.length) {
            throw new IllegalArgumentException("Invalid mining ability action: " + ordinal);
        }
        return new MiningAbilityC2SPacket(actions[ordinal]);
    }

    /** Called on the server main thread by SimpleChannel.consumerMainThread. */
    public static void handle(MiningAbilityC2SPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        SkillData data = SkillCapabilities.get(sender).orElse(null);
        if (data == null) {
            return;
        }
        switch (packet.action) {
            case ACTIVATE -> MiningAbilityManager.activateSelected(sender, data);
            case ACTIVATE_TITAN_SLAM -> MiningAbilityManager.activateTitanSlam(sender, data);
            case CYCLE -> MiningAbilityManager.cycle(sender, data);
            case LAUNCH -> TelekineticQuarryManager.launchHeld(sender);
        }
    }
}
