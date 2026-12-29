package magiciancraft.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server-to-client snapshot of the local player's mana state. */
public final class SyncManaS2CPacket {
    private final float currentMana;
    private final float maxMana;
    private final float manaRegen;
    private final boolean manaActive;

    public SyncManaS2CPacket(float currentMana, float maxMana, float manaRegen, boolean manaActive) {
        this.currentMana = finiteNonNegative(currentMana);
        this.maxMana = Math.max(1.0F, finiteNonNegative(maxMana));
        this.manaRegen = finiteNonNegative(manaRegen);
        this.manaActive = manaActive && this.currentMana > 0.0F;
    }

    private static float finiteNonNegative(float value) {
        return Float.isFinite(value) ? Math.max(0.0F, value) : 0.0F;
    }

    public float getCurrentMana() {
        return currentMana;
    }

    public float getMaxMana() {
        return maxMana;
    }

    public float getManaRegen() {
        return manaRegen;
    }

    public boolean isManaActive() {
        return manaActive;
    }

    public static void encode(SyncManaS2CPacket packet, FriendlyByteBuf buffer) {
        buffer.writeFloat(packet.currentMana);
        buffer.writeFloat(packet.maxMana);
        buffer.writeFloat(packet.manaRegen);
        buffer.writeBoolean(packet.manaActive);
    }

    public static SyncManaS2CPacket decode(FriendlyByteBuf buffer) {
        return new SyncManaS2CPacket(buffer.readFloat(), buffer.readFloat(),
                buffer.readFloat(), buffer.readBoolean());
    }

    /** Called on the client main thread by the registered client-only handler. */
    public static void handle(SyncManaS2CPacket packet, Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientManaSync(packet);
    }
}
