package io.github.ffenuss.modkit.space

import org.junit.Assert.*
import org.junit.Test

class DeveloperProfileTest {
    private val hash = "a".repeat(64)
    private val profile = DeveloperProfile(DeveloperSource("dev.modkit.fixture", 1L, "1"),
        hash, listOf("DEX"), emptyList(), 50, 0, emptyList(), false)

    @Test fun exactArtifactOnly() {
        assertTrue(profile.matches("dev.modkit.fixture", 1L, hash))
        assertFalse(profile.matches("dev.modkit.other", 1L, hash))
        assertFalse(profile.matches("dev.modkit.fixture", 2L, hash))
        assertFalse(profile.matches("dev.modkit.fixture", 1L, "b".repeat(64)))
    }

    @Test fun rejectInvalidIdentitiesAndImpossibleCounts() {
        assertThrows(IllegalArgumentException::class.java) { profile.copy(sha256 = "../file") }
        assertThrows(IllegalArgumentException::class.java) {
            profile.copy(source = profile.source.copy(packageName = "bad/path"))
        }
        assertThrows(IllegalArgumentException::class.java) { profile.copy(hints = listOf("unexpected")) }
        assertThrows(IllegalArgumentException::class.java) { profile.copy(methods = -1) }
    }
}
