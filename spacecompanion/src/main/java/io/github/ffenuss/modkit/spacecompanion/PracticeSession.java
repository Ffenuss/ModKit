package io.github.ffenuss.modkit.spacecompanion;

import dev.modkit.practice.PracticeSpec;

/** Finite, typed request/acknowledgement protocol; one in-flight request per foreground session. */
final class PracticeSession {
    static final String PRESET = PracticeSpec.LEGACY.preset;
    static final String CUSTOM = PracticeSpec.TRAINING.preset;
    static final int OPEN = 1, CONFIGURE = 2, STEP = 3, HIT = 4;
    static final int DOUBLE_STEP = 1, SHIELD = 2;
    static final int BOTH = DOUBLE_STEP | SHIELD;

    static boolean supports(String pkg, long version, String preset) {
        return PracticeSpec.match(pkg, version, preset) != null;
    }

    static int initial(String pkg, long version, String preset, Object value) {
        PracticeSpec spec = PracticeSpec.match(pkg, version, preset);
        if (spec == null) return -1;
        if (!spec.editable) return value == null ? spec.effects : -1;
        if (!(value instanceof Integer)) return -1;
        int mask = (Integer) value;
        return spec.validStart(mask) ? mask : -1;
    }

    static boolean allows(String preset, int mask) {
        for (PracticeSpec spec : PracticeSpec.values())
            if (spec.preset.equals(preset)) return spec.validStart(mask);
        return false;
    }

    private final PracticeSpec spec;

    PracticeSession() { this(PracticeSpec.TRAINING); }
    PracticeSession(PracticeSpec spec) { this.spec = java.util.Objects.requireNonNull(spec); }

    boolean finished() { return spec == PracticeSpec.POLAR && distance == PracticeSpec.FINISH; }

    private int nextDistance() {
        int step = (flags & DOUBLE_STEP) != 0 ? 2 : 1;
        return spec == PracticeSpec.POLAR ? Math.min(PracticeSpec.FINISH, distance + 2 * step)
                : distance + step;
    }

    private int sequence, pending, requested, remoteUid = -1;
    private boolean closed;
    private int flags, health, distance;

    boolean ready() { return !closed && pending == 0 && remoteUid >= 0; }
    int flags() { return flags; }
    int health() { return health; }
    int distance() { return distance; }
    int uid() { return remoteUid; }
    void close() { closed = true; }

    int request(int operation, int mask) {
        if (closed || pending != 0 || !spec.valid(mask) || finished() ||
                (operation == OPEN && !spec.validStart(mask)) ||
                (operation == HIT && !spec.hasShield()) ||
                operation < OPEN || operation > HIT ||
                (operation == OPEN) != (sequence == 0) ||
                (operation > CONFIGURE && mask != flags)) throw new IllegalStateException();
        pending = operation;
        requested = mask;
        return ++sequence;
    }

    boolean accept(int serial, int sender, int owner, int game, int packed, int traveled) {
        if (closed || pending == 0 || serial != sequence || sender < 0 || sender == owner ||
                sender == game || (remoteUid >= 0 && sender != remoteUid) ||
                (packed & BOTH) != requested || packed < 0 || (packed >>> 2) > 20 || traveled < 0 ||
                (pending == OPEN && (traveled != 0 || (packed >>> 2) != (spec.hasShield() ? 20 : 0))) ||
                (pending == CONFIGURE && (traveled != distance || (packed >>> 2) != health)) ||
                (pending == HIT && (traveled != distance || (packed >>> 2) !=
                    ((flags & SHIELD) != 0 ? health : Math.max(0, health - 7)))) ||
                (pending == STEP && (traveled != nextDistance()
                    || (packed >>> 2) != health))) {
            closed = true;
            return false;
        }
        remoteUid = sender;
        flags = packed & BOTH;
        health = packed >>> 2;
        distance = traveled;
        pending = 0;
        return true;
    }
}
