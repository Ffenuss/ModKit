package io.github.ffenuss.modkit.space

import org.junit.Assert.*
import org.junit.Test

class PracticeOptionsTest {
    private val source = DeveloperSource("dev.modkit.fixture", 1L, "1")
    private val game = DeveloperProfile(source, "a".repeat(64), emptyList(), emptyList(), 0, 0, emptyList(), false)

    @Test fun nativeChoiceNeverInheritsShield() {
        val polar = game.copy(source = source.copy(packageName = "dev.modkit.polar"))
        val spec = requireNotNull(PracticeOptions.spec(polar))
        assertEquals(1, PracticeOptions.initial(null, spec))
        assertEquals(0, PracticeOptions.initial(0, spec))
        assertNull(PracticeOptions.initial(PracticeOptions.SHIELD, spec))
        assertNull(PracticeOptions.initial(PracticeOptions.BOTH, spec))
        assertNotEquals(PracticeOptions.key(game), PracticeOptions.key(polar))
        assertTrue(PracticeOptions.key(polar).contains("polar_route_v1"))
        assertFalse(PracticeOptions.eligible(game.copy(source = source.copy(packageName = "dev.modkit.nativefixture"))))
    }

    @Test fun optionsBelongToOneArtifact() {
        val key = PracticeOptions.key(game)
        val saved = mapOf(key to PracticeOptions.SHIELD)
        assertEquals(PracticeOptions.SHIELD, saved[PracticeOptions.key(game.copy())])
        listOf(game.copy(source = source.copy(versionCode = 2L)),
            game.copy(source = source.copy(packageName = "dev.modkit.other")),
            game.copy(sha256 = "b".repeat(64)), game.copy(apkCount = 5)).forEach {
            assertNull(saved[PracticeOptions.key(it)])
        }
    }

    @Test fun supportedVersionAndPackageAreBothRequired() {
        assertTrue(PracticeOptions.eligible(game))
        assertFalse(PracticeOptions.eligible(game.copy(source = source.copy(versionCode = 2L))))
        assertFalse(PracticeOptions.eligible(game.copy(source = source.copy(packageName = "dev.modkit.other"))))
    }

    @Test fun corruptStoredOptionsAreDistinctFromNoPreference() {
        assertEquals(3, PracticeOptions.initial(null))
        for (mask in 0..3) assertEquals(mask, PracticeOptions.initial(mask))
        listOf(-1, 4, true, "3", 1L).forEach { assertNull(PracticeOptions.initial(it)) }
    }
}
