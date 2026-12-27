package io.github.ffenuss.modkit.space

import android.content.Context
import android.net.Uri
import io.github.ffenuss.modkit.analysis.CancellationSignal
import io.github.ffenuss.modkit.analysis.TargetShaVerifier
import io.github.ffenuss.modkit.data.InstalledAppRepository
import io.github.ffenuss.modkit.data.InstalledAppTarget
import org.json.JSONObject

/** One explicit, revocable selection. Independent of signed build and legacy menu stores. */
internal object SpaceAnalysisSelection {
    private const val KEY = "source"
    private const val SCHEMA = "modkit.space.analysis.v1"
    private fun prefs(context: Context) =
        context.getSharedPreferences("space-selected-analysis", Context.MODE_PRIVATE)

    fun selected(context: Context): String? = prefs(context).getString(KEY, null)

    fun resolve(context: Context, game: InstalledAppTarget, signal: CancellationSignal): DeveloperProfile? {
        val hash = TargetShaVerifier.installedDigest(game.apkFiles, signal)
        val profile = DeveloperProfiles.read(context, hash) ?: return null
        return profile.takeIf {
            it.apkCount == game.apkFiles.size && it.matches(game.packageName, game.versionCode, hash)
        }
    }

    /** Called on a worker thread. Never publish merely because a package name matched. */
    fun select(context: Context, profile: DeveloperProfile, signal: CancellationSignal) {
        check(SpaceTrustedHost.companionInstalled(context)) {
            "Установите Space Companion из той же сборки ModKit."
        }
        val game = InstalledAppRepository(context).find(profile.source.packageName)
            ?: error("Приложение не установлено.")
        check(game.hasLauncherActivity && resolve(context, game, signal) == profile) {
            "Установленная версия или состав APK изменились. Повторите анализ."
        }
        check(!signal.isCancelled()) { "Передача отменена." }
        update(context, profile.sha256)
    }

    fun clear(context: Context) = update(context, null)

    @Synchronized private fun update(context: Context, digest: String?) {
        check(prefs(context).edit().putString(KEY, digest).commit()) { "Не удалось сохранить выбор." }
        val uri = Uri.parse("content://${context.packageName}.space-menu/analysis")
        context.contentResolver.notifyChange(uri, null)
    }

    /** Send a summary, never filenames, code locations, instructions or APK data. */
    @Synchronized fun payload(context: Context): ByteArray {
        val record = selected(context)?.let { DeveloperProfiles.read(context, it) }
        return JSONObject().apply {
            put("schema", SCHEMA)
            put("backend", "none")
            put("selected", record != null)
            if (record != null) {
                put("packageName", record.source.packageName)
                put("versionCode", record.source.versionCode)
                put("artifactSha256", record.sha256)
                put("apkCount", record.apkCount)
                put("candidates", record.candidates)
                put("partial", record.partial)
                put("engineSummary", record.engines.joinToString(", ").take(512))
            }
        }.toString().toByteArray(Charsets.UTF_8)
    }
}
