package io.github.ffenuss.modkit.space

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

internal data class Source(val packageName: String, val versionCode: Long)
internal data class Identity(val source: Source, val sha256: String) {
    fun matches(pkg: String, version: Long, hash: String) =
        source == Source(pkg, version) && sha256 == hash
}

/** The saved variant is data only. Re-read the installed identity on every approval. */
internal object OwnedSession {
    data class Prepared(val profile: Identity, val choice: DisplayContract, val setting: Any)

    private fun digest(file: File, cancelled: AtomicBoolean): String {
        val expected = file.length()
        check(expected in 1L..16_777_216L) { "Недопустимый размер APK" }
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32768)
            var total = 0L
            while (true) {
                if (cancelled.get()) throw CancellationException()
                val count = input.read(buf)
                if (count < 0) break
                total += count
                check(total <= expected)
                md.update(buf, 0, count)
            }
            check(total == expected)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    fun prepare(context: Context, choice: DisplayContract, previous: Prepared? = null,
                signal: AtomicBoolean = AtomicBoolean()): Prepared {
        check(ManagedProfile.current(context)) { "Откройте ModKit в рабочем профиле" }
        val pm = context.packageManager
        val pkg = choice.pkg
        val info = pm.getPackageInfo(pkg, 0)
        check(pm.checkSignatures(pkg, context.packageName) == PackageManager.SIGNATURE_MATCH) {
            "Подписи тестовых сборок не совпадают"
        }
        val version = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        check(version == 1L || (choice == DisplayContract.READER && version in 2L..4L)) {
            "Не поддерживается версия приложения"
        }
        val app = requireNotNull(info.applicationInfo)
        check(app.enabled && app.splitSourceDirs.isNullOrEmpty()) { "Требуется одиночный APK" }
        val endpoint = try {
            pm.getActivityInfo(ComponentName(pkg, choice.endpoint), PackageManager.GET_META_DATA)
        } catch (_: PackageManager.NameNotFoundException) {
            error("Приложение не объявило настройки")
        }
        val permission = pm.getPermissionInfo(DisplayContract.PERMISSION, 0)
        check(permission.packageName == context.packageName &&
            permission.protectionLevel == android.content.pm.PermissionInfo.PROTECTION_SIGNATURE &&
            endpoint.exported && endpoint.enabled && endpoint.permission == DisplayContract.PERMISSION &&
            pm.checkPermission(DisplayContract.PERMISSION, context.packageName) == PackageManager.PERMISSION_GRANTED) {
            "Нет защищённого интерфейса"
        }
        val declaration = endpoint.metaData?.getString(DisplayContract.META) ?: error("Приложение не объявило настройки")
        val settings = runCatching { DisplayContract.parse(pkg, version, declaration) }
            .getOrElse { error("Описание настроек не поддерживается") }
        val pins = context.assets.open("owned-work.sha256").bufferedReader().use { it.readLines() }
        check(pins.size == 5 && pins.all { it.matches(Regex("[a-f0-9]{64}")) })
        val file = File(app.sourceDir)
        val hash = digest(file, signal)
        check(hash == pins[if (choice == DisplayContract.READER) version.toInt() else 0]) {
            "Приложение отличается от проверенной сборки"
        }
        val archive = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath, 0))
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        check(archive.packageName == pkg && code == version)
        val latest = pm.getPackageInfo(pkg, 0)
        check(latest.lastUpdateTime == info.lastUpdateTime && latest.applicationInfo?.sourceDir == app.sourceDir)
        val result = Prepared(Identity(Source(pkg, version), hash), choice, settings)
        check(previous == null || previous == result) { "Профиль изменился. Повторите проверку." }
        return result
    }

    fun intent(context: Context, prepared: Prepared, selected: DisplayContract.ReaderSettings?): Intent {
        check(ManagedProfile.current(context))
        val (profile, choice, setting) = prepared
        val target = Intent().setClassName(choice.pkg, choice.endpoint)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("profile", choice.identity(profile.sha256, profile.source.versionCode))
        return when (choice) {
            DisplayContract.GAME -> target.putExtra("textSp", setting as Int)
            DisplayContract.READER -> target.putExtra("theme", requireNotNull(selected).theme)
                .putExtra("textSp", selected.textSp)
        }
    }
}
