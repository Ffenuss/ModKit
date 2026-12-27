package io.github.ffenuss.modkit.space

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import io.github.ffenuss.modkit.BuildConfig
import io.github.ffenuss.modkit.analysis.AtomicCancellationSignal
import io.github.ffenuss.modkit.analysis.FastArtifactIndexer
import io.github.ffenuss.modkit.analysis.ProgressSink
import java.io.File

/** Only the pair built alongside this debug APK is eligible. Never accept external pins. */
internal object OwnedSession {
    private const val BASE = "dev.modkit.fixture"
    private const val SESSION = "$BASE.session"

    private const val CONFIG = "dev.modkit.fixture.ProfileGame\$Configured"
    private const val DISPLAY = "v1.large-text"
    private const val PERMISSION = "io.github.ffenuss.modkit.test.permission.OWNED_DISPLAY"

    fun managedBuild(context: Context) =
        BuildConfig.DEBUG && context.assets.list("")?.contains("owned-work.sha256") == true

    @Suppress("DEPRECATION")
    fun prepare(context: Context, previous: DeveloperProfile? = null): DeveloperProfile {
        check(BuildConfig.DEBUG)
        val managed = managedBuild(context)
        if (managed) check(context.getSystemService(android.os.UserManager::class.java)?.isManagedProfile == true) {
            "Откройте ModKit в рабочем профиле"
        }
        val asset = if (managed) "owned-work.sha256" else "owned-pair.sha256"
        val pins = context.assets.open(asset).bufferedReader().use { it.readLines() }
        check(pins.size == (if (managed) 1 else 2) && pins.all { it.matches(Regex("[a-f0-9]{64}")) })
        val pm = context.packageManager
        val pair = (if (managed) listOf(BASE) else listOf(BASE, SESSION)).map { name ->
            try {
                pm.getPackageInfo(name, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                error("Не установлена тестовая сборка $name")
            }
        }
        check(pm.checkSignatures(BASE, if (managed) context.packageName else SESSION) == PackageManager.SIGNATURE_MATCH) {
            "Подписи тестовых сборок не совпадают"
        }
        val apps = pair.map { info ->
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            check(code == 1L) { "Не поддерживается версия ${info.packageName}" }
            requireNotNull(info.applicationInfo).also {
                check(it.splitSourceDirs.isNullOrEmpty()) { "Требуется одиночный APK" }
            }
        }
        if (!managed) check(apps.first().uid != apps.last().uid) { "Нет отдельного UID" }
        val results = apps.mapIndexed { i, app ->
            val file = File(app.sourceDir)
            check(file.length() in 1L..16_777_216L) { "Недопустимый размер APK" }
            FastArtifactIndexer.index(listOf(file), AtomicCancellationSignal(), ProgressSink { }).also {
                check(it.index.artifactSha256 == pins[i]) { "APK ${app.packageName} отличается от проверенной сборки" }
            }
        }
        if (managed) {
            val endpoint = pm.getActivityInfo(android.content.ComponentName(BASE, CONFIG), PackageManager.GET_META_DATA)
            check(endpoint.exported && endpoint.enabled && endpoint.permission == PERMISSION &&
                endpoint.metaData?.getString("dev.modkit.fixture.DISPLAY") == DISPLAY) {
                "Игра не объявила поддержку крупного текста v1"
            }
        }
        val source = requireNotNull(DeveloperProfiles.inspect(context, File(apps.first().sourceDir)))
        check(source.packageName == BASE && source.versionCode == 1L)
        val digest = results.first().index.artifactSha256
        val saved = DeveloperProfiles.read(context, digest)
        if (previous != null) {
            check(previous == saved && previous.matches(BASE, 1L, digest) && previous.apkCount == 1) {
                "Профиль изменился. Повторите проверку."
            }
            return previous
        }
        if (saved != null && saved.matches(BASE, 1L, digest) && saved.apkCount == 1) return saved
        val profile = DeveloperProfile.create(source, results.first().index, 0, emptyList(), true)
        DeveloperProfiles.save(context, profile)
        check(DeveloperProfiles.read(context, digest) == profile) { "Не удалось сохранить профиль" }
        return profile
    }

    fun intent(context: Context, profile: DeveloperProfile): Intent {
        check(BuildConfig.DEBUG && profile.source.packageName == BASE && profile.source.versionCode == 1L)
        val target = if (managedBuild(context)) {
            Intent().setClassName(BASE, CONFIG).putExtra("display", DISPLAY)
        } else Intent().setClassName(SESSION, "$BASE.SessionGame")
        return target
            .putExtra("profile", "v1.$BASE.1.${profile.sha256}")
    }
}
