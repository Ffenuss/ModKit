package io.github.ffenuss.modkit.spacecompanion;

import static org.junit.Assert.*;
import static io.github.ffenuss.modkit.spacecompanion.PracticeSession.*;
import org.junit.Test;

public final class PracticeSessionTest {
    private PracticeSession open() {
        PracticeSession s = new PracticeSession();
        assertFalse(s.ready());
        int id = s.request(OPEN, BOTH);
        assertTrue(s.accept(id, 99001, 10100, 10101, 83, 0));
        assertTrue(s.ready());
        return s;
    }

    @Test public void onlyOwnedVersionWithDeclaredPreset() {
        assertTrue(supports("dev.modkit.fixture", 1, PRESET));
        assertFalse(supports("dev.modkit.fixture", 2, PRESET));
        assertFalse(supports("dev.modkit.fixture", 1, null));
        assertFalse(supports("dev.modkit.other", 1, PRESET));
    }

    @Test public void noHostOrGameUidCanActAsIsolatedService() {
        for (int uid : new int[]{-1, 10100, 10101}) {
            PracticeSession s = new PracticeSession();
            assertFalse(s.accept(s.request(OPEN, BOTH), uid, 10100, 10101, 83, 0));
            assertFalse(s.ready());
        }
    }

    @Test public void cannotReplayOrChangeProcess() {
        PracticeSession s = open();
        assertFalse(s.accept(1, 99001, 10100, 10101, 83, 0));
        assertFalse(s.ready());
        PracticeSession t = open();
        assertFalse(t.accept(t.request(STEP, BOTH), 99002, 10100, 10101, 83, 2));
    }

    @Test public void configureOnlyAfterAckAndStopOnClose() {
        PracticeSession s = open();
        int id = s.request(CONFIGURE, SHIELD);
        assertFalse(s.ready());
        assertEquals(BOTH, s.flags());
        assertThrows(IllegalStateException.class, () -> s.request(STEP, BOTH));
        assertTrue(s.accept(id, 99001, 10100, 10101, 82, 0));
        assertEquals(SHIELD, s.flags());
        s.close();
        assertThrows(IllegalStateException.class, () -> s.request(HIT, SHIELD));
    }

    @Test public void invalidCommandsAndChangedStateFailClosed() {
        PracticeSession s = open();
        assertThrows(IllegalStateException.class, () -> s.request(OPEN, BOTH));
        assertThrows(IllegalStateException.class, () -> s.request(CONFIGURE, 4));
        assertThrows(IllegalStateException.class, () -> s.request(17, 0));
        assertThrows(IllegalStateException.class, () -> s.request(STEP, 0));
        assertFalse(s.accept(s.request(CONFIGURE, 0), 99001, 10100, 10101, 80, 1));
        assertFalse(s.ready());
    }

    @Test public void rejectAServiceThatClaimsEffectsWithoutApplyingThem() {
        PracticeSession s = open();
        assertFalse(s.accept(s.request(STEP, BOTH), 99001, 10100, 10101, 83, 1));
        PracticeSession t = open();
        assertFalse(t.accept(t.request(HIT, BOTH), 99001, 10100, 10101, (13 << 2) | BOTH, 0));
        PracticeSession u = open();
        assertTrue(u.accept(u.request(CONFIGURE, 0), 99001, 10100, 10101, 80, 0));
        assertFalse(u.accept(u.request(HIT, 0), 99001, 10100, 10101, 80, 0));
    }

    @Test public void noUnacknowledgedOrLateEffects() {
        PracticeSession s = open();
        int id = s.request(STEP, BOTH);
        s.close();
        assertFalse(s.accept(id, 99001, 10100, 10101, 83, 2));
        assertEquals(0, s.distance());
    }
}
