package io.github.ffenuss.modkit.space

import android.content.Context
import android.net.Uri
import io.github.ffenuss.modkit.analysis.CancellationSignal
import io.github.ffenuss.modkit.analysis.TargetShaVerifier
import io.github.ffenuss.modkit.data.InstalledAppRepository
import io.github.ffenuss.modkit.data.InstalledAppTarget
import org.json.JSONArray
import org.json.JSONObject

/** One explicit, revocable selection per package. Independent of signed build and legacy menu stores. */
internal object SpaceAnalysisSelection {
    private const val KEY = "source"
    private const val CATALOG = "shared-sources-v2"
    private const val FOCUS = "last-explicit-open"
    private const val SCHEMA = "modkit.space.analysis.v1"
    private fun prefs(context: Context) =
        context.getSharedPreferences("space-selected-analysis", Context.MODE_PRIVATE)

    @Synchronized fun shared(context: Context): List<DeveloperProfile> {
        val store = prefs(context)
        return SharedAnalysisIndex.restore(store.getString(CATALOG, null), store.getString(KEY, null)) {
            DeveloperProfiles.read(context, it)
        }
    }

    fun selected(context: Context): String? = shared(context).firstOrNull()?.sha256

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
        update(context, focus = true) { SharedAnalysisIndex.add(it, profile) }
    }

    fun clear(context: Context) = update(context) { emptyList() }

    fun revoke(context: Context, digest: String) =
        update(context) { SharedAnalysisIndex.remove(it, digest) }

    private fun update(context: Context, focus: Boolean = false, transform: (List<DeveloperProfile>) -> List<DeveloperProfile>) {
        synchronized(this) {
            val records = transform(shared(context))
            val edit = prefs(context).edit()
            // An explicit re-open of the same primary game must override a local choice.
            if (focus) edit.putString(FOCUS, java.util.UUID.randomUUID().toString())
            if (records.isEmpty()) edit.remove(FOCUS)
            check(edit
                .putString(KEY, records.firstOrNull()?.sha256)
                .putString(CATALOG, records.joinToString(",") { it.sha256 })
                .commit()) { "Не удалось сохранить выбор." }
        }
        // Both readers observe the authority recursively. One invalidation suffices.
        val uri = Uri.parse("content://${context.packageName}.space-menu/analysis")
        context.contentResolver.notifyChange(uri, null)
    }

    private fun summary(record: DeveloperProfile) = JSONObject().apply {
        put("packageName", record.source.packageName)
        put("versionCode", record.source.versionCode)
        put("artifactSha256", record.sha256)
        put("apkCount", record.apkCount)
        put("candidates", record.candidates)
        put("partial", record.partial)
        put("engineSummary", record.engines.joinToString(", ").take(512))
    }

    /** Existing Companion builds still receive only the most recent selection. */
    fun payload(context: Context): ByteArray {
        val record = shared(context).firstOrNull()
        val response = if (record == null) JSONObject() else summary(record)
        return response.put("schema", SCHEMA).put("backend", "none")
            .put("selected", record != null).toString().toByteArray(Charsets.UTF_8)
    }

    // An analysis hint or method name can never opt an arbitrary game into practice.
    @Suppress("DEPRECATION")
    private fun practiceSupported(context: Context, record: DeveloperProfile): Boolean {
        val pkg = record.source.packageName
        if (pkg != "dev.modkit.fixture" || record.source.versionCode != 1L) return false
        return runCatching {
            val service = context.packageManager.getServiceInfo(
                android.content.ComponentName(pkg, "$pkg.IsolatedGameService"),
                android.content.pm.PackageManager.GET_META_DATA)
            service.exported && service.enabled &&
                service.permission == "io.github.ffenuss.modkit.spacecompanion.permission.PRACTICE" &&
                (service.flags and android.content.pm.ServiceInfo.FLAG_ISOLATED_PROCESS) != 0 &&
                service.metaData?.getString("dev.modkit.fixture.PRESET") == "owned_movement_shield_v1"
        }.getOrDefault(false)
    }

    @Synchronized fun catalog(context: Context): ByteArray {
        val profiles = JSONArray()
        shared(context).forEach { record ->
            val item = summary(record)
            if (practiceSupported(context, record)) item.put("practicePreset", "owned_movement_shield_v1")
            profiles.put(item)
        }
        return JSONObject().put("schema", "modkit.space.catalog.v2")
            .put("focusId", prefs(context).getString(FOCUS, ""))
            .put("backend", "none").put("profiles", profiles).toString().toByteArray(Charsets.UTF_8)
    }
}
