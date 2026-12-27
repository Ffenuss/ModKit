package dev.modkit.practice;

/** Only developer-owned, declared package/version/protocol combinations are accepted. */
public enum PracticeSpec {
    LEGACY("dev.modkit.fixture", 1, "owned_movement_shield_v1", 3, false),
    TRAINING("dev.modkit.fixture", 1, "owned_movement_shield_v2", 3, true),
    POLAR("dev.modkit.polar", 1, "polar_route_v1", 1, true);

    public static final String PERMISSION = "io.github.ffenuss.modkit.spacecompanion.permission.PRACTICE";
    public static final String METADATA = "dev.modkit.fixture.PRESET";
    public static final int FINISH = 20;
    public final String pkg, preset;
    public final long version;
    public final int effects;
    public final boolean editable;

    PracticeSpec(String pkg, long version, String preset, int effects, boolean editable) {
        this.pkg = pkg;
        this.version = version;
        this.preset = preset;
        this.effects = effects;
        this.editable = editable;
    }

    public static PracticeSpec match(String pkg, long version, String preset) {
        for (PracticeSpec spec : values()) {
            if (spec.pkg.equals(pkg) && spec.version == version && spec.preset.equals(preset)) return spec;
        }
        return null;
    }

    public static PracticeSpec preferred(String pkg, long version) {
        for (PracticeSpec spec : values()) {
            if (spec.editable && spec.pkg.equals(pkg) && spec.version == version) return spec;
        }
        return null;
    }

    public boolean valid(int mask) { return mask >= 0 && (mask & ~effects) == 0; }
    public boolean validStart(int mask) { return valid(mask) && (editable || mask == effects); }
    public boolean hasShield() { return (effects & 2) != 0; }
    public String primaryLabel() { return this == POLAR ? "Турбо" : "Шаг ×2"; }
    public String[] labels() {
        return hasShield() ? new String[]{primaryLabel(), "Щит"} : new String[]{primaryLabel()};
    }
}
