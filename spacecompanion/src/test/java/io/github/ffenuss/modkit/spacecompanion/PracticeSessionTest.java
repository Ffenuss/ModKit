package io.github.ffenuss.modkit.spacecompanion;

import static org.junit.Assert.*;
import dev.modkit.practice.PracticeSpec;
import static io.github.ffenuss.modkit.spacecompanion.PracticeSession.*;
import org.junit.Test;

public final class PracticeSessionTest {
    @Test public void polarRequiresItsOwnVersionAndOnlyTurbo() {
        String polar = PracticeSpec.POLAR.preset;
        assertEquals(1, initial("dev.modkit.polar", 1, polar, 1));
        assertEquals(0, initial("dev.modkit.polar", 1, polar, 0));
        assertEquals(-1, initial("dev.modkit.polar", 1, polar, 2));
        assertEquals(-1, initial("dev.modkit.polar", 1, polar, 3));
        assertEquals(-1, initial("dev.modkit.polar", 2, polar, 0));
        assertEquals(-1, initial("dev.modkit.fixture", 1, polar, 1));
        assertEquals(-1, initial("dev.modkit.polar", 1, CUSTOM, 1));
        assertArrayEquals(new String[]{"Турбо"}, PracticeSpec.POLAR.labels());
    }

    @Test public void polarHasNoDamageChannelAndStopsAtFinish() {
        PracticeSession s = new PracticeSession(PracticeSpec.POLAR);
        assertThrows(IllegalStateException.class, () -> s.request(OPEN, SHIELD));
        assertTrue(s.accept(s.request(OPEN, 0), 99001, 10100, 10101, 0, 0));
        assertThrows(IllegalStateException.class, () -> s.request(HIT, 0));
        assertTrue(s.accept(s.request(STEP, 0), 99001, 10100, 10101, 0, 2));
        assertTrue(s.accept(s.request(CONFIGURE, 1), 99001, 10100, 10101, 1, 2));
        for (int km : new int[]{6, 10, 14, 18, 20}) {
            assertTrue(s.accept(s.request(STEP, 1), 99001, 10100, 10101, 1, km));
        }
        assertTrue(s.finished());
        assertThrows(IllegalStateException.class, () -> s.request(STEP, 1));
    }

    @Test public void polarRejectsForeignHealthAndWrongDistance() {
        PracticeSession s = new PracticeSession(PracticeSpec.POLAR);
        assertFalse(s.accept(s.request(OPEN, 1), 99001, 10100, 10101, 81, 0));
        PracticeSession t = new PracticeSession(PracticeSpec.POLAR);
        assertTrue(t.accept(t.request(OPEN, 1), 99001, 10100, 10101, 1, 0));
        assertFalse(t.accept(t.request(STEP, 1), 99001, 10100, 10101, 1, 2));
    }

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

    @Test public void customOpenAppliesEveryCombinationOnTheFirstFrame() {
        for (int mask = 0; mask <= BOTH; mask++) {
            assertEquals(mask, initial("dev.modkit.fixture", 1, CUSTOM, mask));
            assertTrue(allows(CUSTOM, mask));
            PracticeSession s = new PracticeSession();
            assertTrue(s.accept(s.request(OPEN, mask), 99001, 10100, 10101, 80 | mask, 0));
            assertEquals(mask, s.flags());
            int traveled = (mask & DOUBLE_STEP) != 0 ? 2 : 1;
            assertTrue(s.accept(s.request(STEP, mask), 99001, 10100, 10101, 80 | mask, traveled));
            int health = (mask & SHIELD) != 0 ? 20 : 13;
            assertTrue(s.accept(s.request(HIT, mask), 99001, 10100, 10101, (health << 2) | mask, traveled));
            assertEquals(health, s.health());
        }
    }

    @Test public void fixedStartsRemainCompatibleButCannotBeOverridden() {
        assertEquals(BOTH, initial("dev.modkit.fixture", 1, PRESET, null));
        assertEquals(-1, initial("dev.modkit.fixture", 1, PRESET, 0));
        assertTrue(allows(PRESET, BOTH));
        assertFalse(allows(PRESET, SHIELD));
        assertFalse(allows(CUSTOM, 4));
        assertFalse(allows("unknown", BOTH));
    }

    @Test public void invalidStartsNeverDefaultToBoth() {
        for (Object value : new Object[]{null, -1, 4, "1", true, 1.0, 4294967296L}) {
            assertEquals(-1, initial("dev.modkit.fixture", 1, CUSTOM, value));
        }
        assertEquals(-1, initial("dev.modkit.fixture", 2, CUSTOM, SHIELD));
        assertEquals(-1, initial("dev.modkit.other", 1, CUSTOM, SHIELD));
        assertEquals(-1, initial("dev.modkit.fixture", 1, "unknown", SHIELD));
    }

    @Test public void openingWithUnexpectedEffectsNeverEnablesControls() {
        PracticeSession s = new PracticeSession();
        assertFalse(s.accept(s.request(OPEN, 0), 99001, 10100, 10101, 83, 0));
        assertFalse(s.ready());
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
