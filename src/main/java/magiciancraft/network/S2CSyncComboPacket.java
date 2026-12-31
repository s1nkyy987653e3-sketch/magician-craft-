package magiciancraft.network;

import magiciancraft.combo.ApexElement;
import magiciancraft.combo.ComboRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Authoritative combo charge and permanent Apex attunement snapshot. */
public final class S2CSyncComboPacket {
    private final float charge;
    private final int ticksSinceSpellDamage;
    private final ApexElement unlockedApexElement;

    public S2CSyncComboPacket(float charge, ApexElement unlockedApexElement) {
        this(charge, 0, unlockedApexElement);
    }

    public S2CSyncComboPacket(float charge, int ticksSinceSpellDamage,
                              ApexElement unlockedApexElement) {
        this.charge = ComboRules.clampCharge(charge);
        this.ticksSinceSpellDamage = Math.max(0, ticksSinceSpellDamage);
        this.unlockedApexElement = unlockedApexElement == null
                ? ApexElement.NONE : unlockedApexElement;
    }

    public float getCharge() {
        return charge;
    }

    public int getTicksSinceSpellDamage() {
        return ticksSinceSpellDamage;
    }

    public ApexElement getUnlockedApexElement() {
        return unlockedApexElement;
    }

    public static void encode(S2CSyncComboPacket packet, FriendlyByteBuf buffer) {
        buffer.writeFloat(packet.charge);
        buffer.writeVarInt(packet.ticksSinceSpellDamage);
        buffer.writeVarInt(packet.unlockedApexElement.ordinal());
    }

    public static S2CSyncComboPacket decode(FriendlyByteBuf buffer) {
        float charge = buffer.readFloat();
        int ticks = buffer.readVarInt();
        int ordinal = buffer.readVarInt();
        if (ordinal < 0 || ordinal >= ApexElement.values().length) {
            throw new IllegalArgumentException("Invalid Apex element");
        }
        return new S2CSyncComboPacket(charge, ticks, ApexElement.values()[ordinal]);
    }

    public static void handle(S2CSyncComboPacket packet,
                              Supplier<NetworkEvent.Context> context) {
        SkillNetwork.handleClientComboSync(packet);
    }
}
