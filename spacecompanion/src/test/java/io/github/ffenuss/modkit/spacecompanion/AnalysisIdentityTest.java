package io.github.ffenuss.modkit.spacecompanion;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnalysisIdentityTest {
    @Test public void sharesCanonicalDigestWithModKit() throws Exception {
        Map<String,String> set = new LinkedHashMap<>();
        String a = "a".repeat(64);
        set.put("base.apk", a + ":17");
        assertEquals(a, AnalysisIdentity.combine(set));
        set.put("split.config.en.apk", "b".repeat(64) + ":29");
        String expected = "fbf8719ee78d43b5f1ace90641e410f89b322092eff6bf61b592b6f4216320de";
        assertEquals(expected, AnalysisIdentity.combine(set));
        set.put("split.config.en.apk", "b".repeat(64) + ":30");
        assertNotEquals(expected, AnalysisIdentity.combine(set));
        set.put("split.config.en.apk", "c".repeat(64) + ":29");
        assertNotEquals(expected, AnalysisIdentity.combine(set));
    }

    @Test public void failClosedOnMalformedSets() {
        Map<String,String> set = new LinkedHashMap<>();
        assertThrows(IllegalArgumentException.class, () -> AnalysisIdentity.combine(set));
        set.put("base.apk", "wrong:17");
        assertThrows(IllegalArgumentException.class, () -> AnalysisIdentity.combine(set));
        set.clear();
        set.put("../base.apk", "a".repeat(64) + ":17");
        assertThrows(IllegalArgumentException.class, () -> AnalysisIdentity.combine(set));
    }
}
