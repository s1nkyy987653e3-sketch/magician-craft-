package magiciancraft.client;

/**
 * Compatibility name for the former player-render hook.
 *
 * <p>The shield uses {@link MagicianEffectRenderer} with a world-space aura
 * entity in third person only. First person has no shield render hook, keeping
 * the view clean and preventing duplicate spheres.</p>
 */
@Deprecated
public final class ManaShieldRenderer {
    public static final int SHIELD_ALPHA = 90;

    private ManaShieldRenderer() {
    }
}
