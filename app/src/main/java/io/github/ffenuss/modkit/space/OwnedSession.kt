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

    fun managedBuild(context: Context) =
        BuildConfig.DEBUG && context.assets.list("")?.contains("owned-work.sha256") == true

    data class Prepared(val profile: DeveloperProfile, val choice: DisplayContract?, val setting: Any?)

    @Suppress("DEPRECATION")
    fun prepare(context: Context, choice: DisplayContract?, previous: Prepared? = null,
                signal: AtomicCancellationSignal = AtomicCancellationSignal()): Prepared {
        check(BuildConfig.DEBUG)
        val managed = managedBuild(context)
        check(managed == (choice != null))
        val pkg = choice?.pkg ?: BASE
        if (managed) check(context.getSystemService(android.os.UserManager::class.java)?.isManagedProfile == true) {
            "Откройте ModKit в рабочем профиле"
        }
        val asset = if (managed) "owned-work.sha256" else "owned-pair.sha256"
        val pins = context.assets.open(asset).bufferedReader().use { it.readLines() }
        check(pins.size == (if (managed) 5 else 2) && pins.all { it.matches(Regex("[a-f0-9]{64}")) })
        val pm = context.packageManager
        val pair = (if (managed) listOf(pkg) else listOf(BASE, SESSION)).map { name ->
            try {
                pm.getPackageInfo(name, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                error("Не установлена тестовая сборка $name")
            }
        }
        check(pm.checkSignatures(pkg, if (managed) context.packageName else SESSION) == PackageManager.SIGNATURE_MATCH) {
            "Подписи тестовых сборок не совпадают"
        }
        fun codeOf(info: android.content.pm.PackageInfo) =
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        val version = codeOf(pair.first())
        val apps = pair.map { info ->
            val code = codeOf(info)
            check(code == 1L || (choice == DisplayContract.READER && code in 2L..4L)) { "Не поддерживается версия ${info.packageName}" }
            requireNotNull(info.applicationInfo).also {
                check(it.splitSourceDirs.isNullOrEmpty()) { "Требуется одиночный APK" }
            }
        }
        if (!managed) check(apps.first().uid != apps.last().uid) { "Нет отдельного UID" }
        val setting = if (choice != null) {
            val endpoint = try {
                pm.getActivityInfo(android.content.ComponentName(pkg, choice.endpoint), PackageManager.GET_META_DATA)
            } catch (_: PackageManager.NameNotFoundException) {
                error("Нет контракта настройки")
            }
            check(endpoint.exported && endpoint.enabled && endpoint.permission == DisplayContract.PERMISSION &&
                pm.checkPermission(DisplayContract.PERMISSION, context.packageName) == PackageManager.PERMISSION_GRANTED) {
                "Нет защищённого интерфейса"
            }
            val declaration = endpoint.metaData?.getString(DisplayContract.META) ?: error("Нет контракта настройки")
            runCatching { DisplayContract.parse(pkg, version, declaration) }
                .getOrElse { error("Недопустимый контракт настройки") }
        } else null
        val results = apps.mapIndexed { i, app ->
            val file = File(app.sourceDir)
            check(file.length() in 1L..16_777_216L) { "Недопустимый размер APK" }
            FastArtifactIndexer.index(listOf(file), signal, ProgressSink { }).also {
                check(it.index.artifactSha256 == pins[if (choice == DisplayContract.READER) version.toInt() else i]) { "APK ${app.packageName} отличается от проверенной сборки" }
            }
        }
        val source = requireNotNull(DeveloperProfiles.inspect(context, File(apps.first().sourceDir)))
        check(source.packageName == pkg && source.versionCode == version)
        val digest = results.first().index.artifactSha256
        val saved = DeveloperProfiles.read(context, digest)
        if (previous != null) {
            check(previous.choice == choice && previous.setting == setting && previous.profile == saved &&
                previous.profile.matches(pkg, version, digest) && previous.profile.apkCount == 1) {
                "Профиль изменился. Повторите проверку."
            }
            return previous
        }
        if (saved != null && saved.matches(pkg, version, digest) && saved.apkCount == 1) return Prepared(saved, choice, setting)
        val profile = DeveloperProfile.create(source, results.first().index, 0, emptyList(), true)
        if (signal.isCancelled()) throw java.util.concurrent.CancellationException()
        DeveloperProfiles.save(context, profile)
        check(DeveloperProfiles.read(context, digest) == profile) { "Не удалось сохранить профиль" }
        return Prepared(profile, choice, setting)
    }

    fun intent(context: Context, prepared: Prepared, selected: DisplayContract.ReaderSettings? = null): Intent {
        val (profile, choice, setting) = prepared
        check(BuildConfig.DEBUG && managedBuild(context) == (choice != null))
        check(profile.source.packageName == (choice?.pkg ?: BASE))
        if (choice == null) return Intent().setClassName(SESSION, "$BASE.SessionGame")
            .putExtra("profile", "v1.$BASE.1.${profile.sha256}")
        val target = Intent().setClassName(choice.pkg, choice.endpoint)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("profile", choice.identity(profile.sha256, profile.source.versionCode))
        if (choice == DisplayContract.READER) {
            check(setting is DisplayContract.ReaderSettings)
            val reader = requireNotNull(selected)
            return target.putExtra("theme", reader.theme).putExtra("textSp", reader.textSp)
        }
        when (val value = setting) {
            is Int -> target.putExtra(choice.key, value)
            is String -> target.putExtra(choice.key, value)
            else -> error("Недопустимый тип")
        }
        return target
    }
}
