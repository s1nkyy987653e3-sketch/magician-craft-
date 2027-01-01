package magiciancraft.combo;

/** Pure timing and damage arithmetic for the three Apex execution sequences. */
public final class ApexSequenceRules {
    public static final int VOLLEY_START_TICK = 20;
    public static final int FINAL_TICK = 55;
    public static final int SEQUENCE_TICKS = 75;
    public static final int FAILSAFE_TICKS = 85;

    private ApexSequenceRules() {
    }

    public static int volleyCount(ApexElement element) {
        if (element == null) {
            return 0;
        }
        return switch (element) {
            case WIND -> 7;
            case WATER, VOID -> 6;
            case NONE -> 0;
        };
    }

    public static float volleyDamage(ApexElement element) {
        if (element == null) {
            return 0.0F;
        }
        return switch (element) {
            case WIND -> 4.0F;
            case WATER -> 5.0F;
            case VOID -> 6.0F;
            case NONE -> 0.0F;
        };
    }

    public static float totalVolleyDamage(ApexElement element) {
        return volleyCount(element) * volleyDamage(element);
    }

    public static float finalDamage(ApexElement element) {
        if (element == null) {
            return 0.0F;
        }
        return switch (element) {
            case WIND -> 30.0F;
            case WATER -> 32.0F;
            case VOID -> 35.0F;
            case NONE -> 0.0F;
        };
    }

    /** Returns true only on the exact server ticks reserved for each volley. */
    public static boolean isVolleyTick(ApexElement element, int age) {
        int count = volleyCount(element);
        if (count == 0 || age < VOLLEY_START_TICK || age >= FINAL_TICK) {
            return false;
        }
        int interval = element == ApexElement.WATER ? 6 : 5;
        int index = (age - VOLLEY_START_TICK) / interval;
        return index >= 0 && index < count
                && age == VOLLEY_START_TICK + index * interval;
    }
}
