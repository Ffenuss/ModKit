package io.github.ffenuss.modkit.space;

import java.util.*;
import static io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings.Field.*;
import static io.github.ffenuss.modkit.space.ReaderReview.Status.*;

public class ReviewChecks {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static void reject(Runnable r) {
        try { r.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Unexpected transfer");
    }
    public static void main(String[] args) {
        var saved = DisplayContract.ReaderSettings.of("sepia", 30);
        var pins = List.of("0".repeat(64), "a".repeat(64), "b".repeat(64), "c".repeat(64), "d".repeat(64));
        String raw = "stale|" + saved.encode("A", pins.get(1), 1);
        var view = ReaderReview.inspect("A", raw, pins, 4, pins.get(4));
        check(view.sourceVersion == 1 && view.settings.equals(saved));
        check(view.changes.equals(Map.of(THEME, KEEP, TEXT_SP, KEEP)));
        reject(() -> ReaderReview.inspect("B", raw, pins, 4, pins.get(4)));
        reject(() -> ReaderReview.inspect("A", raw + "x", pins, 4, pins.get(4)));
        reject(() -> ReaderReview.inspect("A", raw, pins, 3, pins.get(3)));
        reject(() -> ReaderReview.inspect("A", raw, pins, 4, pins.get(2)));
        reject(() -> ReaderReview.inspect("A", raw.replace(pins.get(1), pins.get(2)), pins, 4, pins.get(4)));
        check(ReaderReview.compare(Map.of(THEME, Set.of("night")), Map.of(TEXT_SP, Set.of(24)),
                Map.of(THEME, "night")).equals(Map.of(THEME, REMOVED, TEXT_SP, ADDED)));
        check(ReaderReview.compare(Map.of(TEXT_SP, Set.of(24,30)), Map.of(TEXT_SP, Set.of(24)),
                Map.of(TEXT_SP, 30)).get(TEXT_SP) == RESELECT);
        check(ReaderReview.compare(Map.of(TEXT_SP, Set.of(24)), Map.of(TEXT_SP, Set.of(24,30)),
                Map.of(TEXT_SP, 24)).get(TEXT_SP) == DOMAIN_CHANGED);
        check(ReaderReview.compare(Map.of(TEXT_SP, Set.of(24)), Map.of(TEXT_SP, Set.of(24)),
                Map.of(TEXT_SP, "24")).get(TEXT_SP) == INVALID);
        System.out.println("PASS 11 reader review checks");
    }
}
