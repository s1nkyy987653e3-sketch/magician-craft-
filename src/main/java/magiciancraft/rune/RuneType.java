package magiciancraft.rune;

/** The three tactical floor-trap behaviors. */
public enum RuneType {
    BLAST("rune_blast"),
    BINDING("rune_binding"),
    EXHAUSTION("rune_exhaustion");

    private final String id;

    RuneType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
