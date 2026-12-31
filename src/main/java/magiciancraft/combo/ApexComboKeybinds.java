package magiciancraft.combo;

/** Stable server-owned keybind id for the dedicated Apex activation control. */
public final class ApexComboKeybinds {
    public static final String ID = "apex_combo";
    /** GLFW Z, kept as a plain integer so the model remains JVM-testable. */
    public static final int DEFAULT_KEY_CODE = 90;

    private ApexComboKeybinds() {
    }

    public static boolean isApexKeybind(String id) {
        return ID.equals(id);
    }
}
