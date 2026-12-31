package magiciancraft.client;

import magiciancraft.combo.ApexElement;
import magiciancraft.combo.ComboRules;
import magiciancraft.network.S2CSyncComboPacket;

/** Non-authoritative client combo snapshot used by the HUD and screens. */
public final class ClientComboData {
    private static float charge;
    private static int ticksSinceSpellDamage;
    private static ApexElement unlockedApexElement = ApexElement.NONE;

    private ClientComboData() {
    }

    public static synchronized void update(S2CSyncComboPacket packet) {
        if (packet == null) {
            return;
        }
        charge = ComboRules.clampCharge(packet.getCharge());
        ticksSinceSpellDamage = Math.max(0, packet.getTicksSinceSpellDamage());
        unlockedApexElement = packet.getUnlockedApexElement() == null
                ? ApexElement.NONE : packet.getUnlockedApexElement();
    }

    public static synchronized float getCharge() {
        return charge;
    }

    public static synchronized int getTicksSinceSpellDamage() {
        return ticksSinceSpellDamage;
    }

    public static synchronized ApexElement getUnlockedApexElement() {
        return unlockedApexElement;
    }

    public static synchronized boolean isReady() {
        return charge >= ComboRules.MAX_CHARGE && unlockedApexElement != ApexElement.NONE;
    }

    public static synchronized void clear() {
        charge = 0.0F;
        ticksSinceSpellDamage = 0;
        unlockedApexElement = ApexElement.NONE;
    }
}
