package io.github.ffenuss.modkit.space

import io.github.ffenuss.modkit.analysis.ArtifactIndex
import io.github.ffenuss.modkit.analysis.ArtifactSource
import io.github.ffenuss.modkit.analysis.ArtifactIdentity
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

    @Test fun splitSetMatchesCompanionAndIsOrderIndependent() {
        val members = listOf(ArtifactSource("split.config.en.apk", 29L, "b".repeat(64)),
            ArtifactSource("base.apk", 17L, hash))
        val digest = "fbf8719ee78d43b5f1ace90641e410f89b322092eff6bf61b592b6f4216320de"
        assertEquals(digest, ArtifactIdentity.combine(members.reversed()))
        val index = ArtifactIndex(digest, members, emptyList())
        val result = DeveloperProfile.create(profile.source, index, 12, emptyList(), false)
        assertEquals(2, result.apkCount)
        assertEquals(digest, result.sha256)
        assertThrows(IllegalArgumentException::class.java) {
            DeveloperProfile.create(profile.source, index.copy(sources = members.take(1)), 12, emptyList(), false)
        }
        val duplicate = listOf(members.first(), members.first())
        assertThrows(IllegalArgumentException::class.java) {
            DeveloperProfile.create(profile.source, ArtifactIndex(ArtifactIdentity.combine(duplicate),
                duplicate, emptyList()), 12, emptyList(), false)
        }
        assertThrows(IllegalArgumentException::class.java) { result.copy(apkCount = 0) }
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
