package magiciancraft.client;

/**
 * Compatibility name for the former player-render hook.
 *
 * <p>The shield uses {@link MagicianEffectRenderer} with a world-space aura
 * entity in third person and the AFTER_LEVEL stage hook in first person.
 * Keeping this class free of a render hook prevents duplicate spheres.</p>
 */
@Deprecated
public final class ManaShieldRenderer {
    public static final int SHIELD_ALPHA = 90;

    private ManaShieldRenderer() {
    }
}
