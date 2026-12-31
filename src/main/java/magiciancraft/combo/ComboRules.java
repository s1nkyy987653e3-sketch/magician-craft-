package magiciancraft.combo;

/** Pure combo arithmetic shared by gameplay and JVM regression tests. */
public final class ComboRules {
    public static final float MAX_CHARGE = 100.0F;
    public static final float SPELL_DAMAGE_PER_CHARGE = 2.5F;
    public static final float NIGHT_INVASION_KILL_CHARGE = 4.0F;
    public static final float PERFECT_PARRY_CHARGE = 15.0F;
    public static final float BOSS_HIT_CHARGE = 2.0F;
    public static final int DECAY_DELAY_TICKS = 300;
    public static final float DECAY_PER_SECOND = 2.0F;
    public static final float DECAY_PER_TICK = DECAY_PER_SECOND / 20.0F;

    private ComboRules() {
    }

    public static float clampCharge(float charge) {
        if (!Float.isFinite(charge)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(MAX_CHARGE, charge));
    }

    /** One percent for each 2.5 magic damage, including fractional damage. */
    public static float spellDamageCharge(float magicDamage) {
        if (!Float.isFinite(magicDamage) || magicDamage <= 0.0F) {
            return 0.0F;
        }
        return magicDamage / SPELL_DAMAGE_PER_CHARGE;
    }

    public static float addCharge(float charge, float amount) {
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return clampCharge(charge);
        }
        return clampCharge(charge + amount);
    }

    /** Applies one tick of the post-delay decay; the 300th idle tick decays. */
    public static float decayAfterTick(float charge, int ticksSinceSpellDamage) {
        return ticksSinceSpellDamage >= DECAY_DELAY_TICKS
                ? clampCharge(charge - DECAY_PER_TICK) : clampCharge(charge);
    }

    public static void noteSpellDamageDealt(ComboData data, float magicDamage) {
        if (data == null) {
            return;
        }
        data.setTicksSinceSpellDamage(0);
        data.setCharge(addCharge(data.getCharge(), spellDamageCharge(magicDamage)));
    }

    /** Taking spell damage postpones decay but never awards charge. */
    public static void noteSpellDamageTaken(ComboData data) {
        if (data != null) {
            data.setTicksSinceSpellDamage(0);
        }
    }

    public static void noteBossHit(ComboData data) {
        if (data != null) {
            data.setCharge(addCharge(data.getCharge(), BOSS_HIT_CHARGE));
        }
    }

    public static void noteNightInvasionKill(ComboData data) {
        if (data != null) {
            data.setCharge(addCharge(data.getCharge(), NIGHT_INVASION_KILL_CHARGE));
        }
    }

    public static void notePerfectParry(ComboData data) {
        if (data != null) {
            data.setCharge(addCharge(data.getCharge(), PERFECT_PARRY_CHARGE));
        }
    }

    /** Advances the idle clock and applies at most one decay increment. */
    public static void tick(ComboData data) {
        if (data == null) {
            return;
        }
        int ticks = data.getTicksSinceSpellDamage();
        ticks = ticks >= Integer.MAX_VALUE ? Integer.MAX_VALUE : ticks + 1;
        data.setTicksSinceSpellDamage(ticks);
        data.setCharge(decayAfterTick(data.getCharge(), ticks));
    }
}
