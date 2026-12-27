package io.github.ffenuss.modkit.space

import io.github.ffenuss.modkit.data.InstalledAppTarget

/** Preserve the repository's alphabetical ordering and each distinct package. */
internal object SpaceGameCatalog {
    fun eligible(app: InstalledAppTarget): Boolean =
        app.isGame && app.hasLauncherActivity && !app.isSystemApp

    fun results(apps: List<InstalledAppTarget>, query: String): List<InstalledAppTarget> {
        val term = query.trim()
        return apps.filter { app ->
            eligible(app) && (term.isEmpty() || app.label.contains(term, ignoreCase = true) ||
                app.packageName.contains(term, ignoreCase = true))
        }
    }
}
