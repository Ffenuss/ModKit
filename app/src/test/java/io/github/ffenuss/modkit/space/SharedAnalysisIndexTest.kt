package io.github.ffenuss.modkit.space

import org.junit.Assert.*
import org.junit.Test

class SharedAnalysisIndexTest {
    private fun game(id: Int, code: Long = 1L) = DeveloperProfile(
        DeveloperSource("dev.test.game$id", code, code.toString()),
        (id * 100 + code).toString(16).padStart(64, '0'),
        listOf("DEX"), emptyList(), 10, 0, emptyList(), false)

    @Test fun promoteWithoutDuplicatingOrDroppingOtherGames() {
        val a = game(1)
        val b = game(2)
        assertEquals(listOf(a, b), SharedAnalysisIndex.add(listOf(b, a), a))
        assertEquals(listOf(b), SharedAnalysisIndex.remove(listOf(a, b), a.sha256))
    }

    @Test fun staleRevokeCannotRemoveAnUpdatedGame() {
        val old = game(1)
        val current = game(1, 2)
        val entries = SharedAnalysisIndex.add(listOf(old, game(2)), current)
        assertEquals(listOf(current, game(2)), entries)
        assertEquals(entries, SharedAnalysisIndex.remove(entries, old.sha256))
    }

    @Test fun legacySelectionMigratesOnlyWhenNoNewIndexExists() {
        val a = game(1)
        assertEquals(listOf(a), SharedAnalysisIndex.restore(null, a.sha256) { a })
        assertTrue(SharedAnalysisIndex.restore("", a.sha256) { a }.isEmpty())
    }

    @Test fun storageRejectsDuplicateAndInconsistentEntries() {
        val a = game(1)
        val b = game(1, 2)
        assertTrue(SharedAnalysisIndex.restore("${a.sha256},${a.sha256}", null) { a }.isEmpty())
        assertTrue(SharedAnalysisIndex.restore("${a.sha256},${b.sha256}", null) {
            if (it == a.sha256) a else b
        }.isEmpty())
        assertTrue(SharedAnalysisIndex.restore(a.sha256, null) { b }.isEmpty())
        assertTrue(SharedAnalysisIndex.restore("../profile", null) { error("Invalid path read") }.isEmpty())
    }

    @Test fun keepOtherSelectionsWhenOneLocalRecordIsMissing() {
        val a = game(1)
        val b = game(2)
        assertEquals(listOf(b), SharedAnalysisIndex.restore("${a.sha256},${b.sha256}", null) {
            if (it == b.sha256) b else null
        })
    }

    @Test fun limitIsExplicitAndStillAllowsUpdates() {
        val full = (1..SharedAnalysisIndex.LIMIT).map { game(it) }
        assertThrows(IllegalStateException::class.java) { SharedAnalysisIndex.add(full, game(33)) }
        val update = SharedAnalysisIndex.add(full, game(4, 2))
        assertEquals(SharedAnalysisIndex.LIMIT, update.size)
        assertEquals(game(4, 2), update.first())
        val overflow = (full + game(33)).joinToString(",") { it.sha256 }
        assertTrue(SharedAnalysisIndex.restore(overflow, null) { error("Oversized index") }.isEmpty())
    }
}
