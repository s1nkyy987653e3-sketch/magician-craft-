package magiciancraft.client;

/** Client-only mirror of the server mana snapshot used by input and HUD code. */
public final class ClientManaData {
    private static float currentMana = 50.0F;
    private static float maxMana = 50.0F;
    private static float manaRegen = 2.0F;
    private static boolean manaActive;

    private ClientManaData() {
    }

    public static synchronized void update(float current, float max, float regen, boolean active) {
        maxMana = Math.max(1.0F, max);
        currentMana = Math.max(0.0F, Math.min(maxMana, current));
        manaRegen = Math.max(0.0F, regen);
        manaActive = active && currentMana > 0.0F;
    }

    public static synchronized float getCurrentMana() {
        return currentMana;
    }

    public static synchronized float getMaxMana() {
        return maxMana;
    }

    public static synchronized float getManaRegen() {
        return manaRegen;
    }

    public static synchronized boolean isManaActive() {
        return manaActive && currentMana > 0.0F;
    }

    public static synchronized void clear() {
        currentMana = 50.0F;
        maxMana = 50.0F;
        manaRegen = 2.0F;
        manaActive = false;
    }
}
