package io.github.ffenuss.modkit.space

import io.github.ffenuss.modkit.data.InstalledAppTarget
import org.junit.Assert.*
import org.junit.Test

class SpaceGameCatalogTest {
    private val game = InstalledAppTarget(
        label = "Лунная гавань", packageName = "dev.example.moon", versionName = null,
        versionCode = 1L, apkFiles = emptyList(), isSystemApp = false,
        isGame = true, hasLauncherActivity = true,
    )

    @Test fun noSilentLimitOrLabelDeduplication() {
        val games = (1..85).map { game.copy(packageName = "dev.fixture.$it") }
        assertEquals(games, SpaceGameCatalog.results(games, "  "))
        assertEquals(listOf(games.last()), SpaceGameCatalog.results(games, " FIXTURE.85 "))
    }

    @Test fun titleAndPackageSearchIgnoreCase() {
        val games = listOf(game)
        assertEquals(games, SpaceGameCatalog.results(games, "  ЛУНнАЯ "))
        assertEquals(games, SpaceGameCatalog.results(games, "Example.MOON"))
        assertTrue(SpaceGameCatalog.results(games, "другой").isEmpty())
    }

    @Test fun searchNeverPromotesIneligiblePackages() {
        val hidden = listOf(game.copy(isGame = false), game.copy(isSystemApp = true),
            game.copy(hasLauncherActivity = false))
        for (term in listOf("", "moon", "гавань")) {
            assertTrue(SpaceGameCatalog.results(hidden, term).isEmpty())
        }
    }
}
