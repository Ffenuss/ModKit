package io.github.ffenuss.modkit.spacecompanion;

/** Finite, typed request/acknowledgement protocol; one in-flight request per foreground session. */
final class PracticeSession {
    static final String PRESET = "owned_movement_shield_v1";
    static final int OPEN = 1, CONFIGURE = 2, STEP = 3, HIT = 4;
    static final int DOUBLE_STEP = 1, SHIELD = 2;
    static final int BOTH = DOUBLE_STEP | SHIELD;

    static boolean supports(String pkg, long version, String preset) {
        return "dev.modkit.fixture".equals(pkg) && version == 1 && PRESET.equals(preset);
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
        if (closed || pending != 0 || mask < 0 || mask > BOTH ||
                operation < OPEN || operation > HIT ||
                (operation == OPEN) != (sequence == 0) ||
                (operation == OPEN && mask != BOTH) ||
                (operation > CONFIGURE && mask != flags)) throw new IllegalStateException();
        pending = operation;
        requested = mask;
        return ++sequence;
    }

    boolean accept(int serial, int sender, int owner, int game, int packed, int traveled) {
        if (closed || pending == 0 || serial != sequence || sender < 0 || sender == owner ||
                sender == game || (remoteUid >= 0 && sender != remoteUid) ||
                (packed & BOTH) != requested || packed < 0 || (packed >>> 2) > 20 || traveled < 0 ||
                (pending == OPEN && (traveled != 0 || (packed >>> 2) != 20)) ||
                (pending == CONFIGURE && (traveled != distance || (packed >>> 2) != health)) ||
                (pending == HIT && (traveled != distance || (packed >>> 2) !=
                    ((flags & SHIELD) != 0 ? health : Math.max(0, health - 7)))) ||
                (pending == STEP && (traveled != distance + ((flags & DOUBLE_STEP) != 0 ? 2 : 1)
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
