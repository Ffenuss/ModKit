package io.github.ffenuss.modkit.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ffenuss.modkit.space.DisplayContract
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("DEPRECATION")
private fun installed(context: Context): List<String> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .filter { it.enabled && it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != context.packageName }
        .map { it.packageName }.distinct().sortedBy { pkg ->
            (if (DisplayContract.values().any { it.pkg == pkg }) "0" else "1") + pkg
        }
}

@Composable
internal fun LocalCatalog(refresh: Int, select: (String) -> Unit) {
    val context = LocalContext.current
    var unavailable by remember(refresh) { mutableStateOf(false) }
    val apps by produceState<List<String>?>(null, refresh) {
        value = null
        val result = withContext(Dispatchers.IO) { runCatching { installed(context) } }
        unavailable = result.isFailure
        if (unavailable) BetaError.CATALOG.record(context)
        value = result.getOrDefault(emptyList())
    }
    Text("Приложения текущего профиля", style = MaterialTheme.typography.titleMedium)
    if (apps == null) LinearProgressIndicator()
    if (unavailable) Text("Каталог недоступен. Проверьте доступ и нажмите «Обновить статус».")
    else if (apps?.isEmpty() == true) Text("Нет доступных приложений с ярлыком")
    var query by remember { mutableStateOf("") }
    if (apps.orEmpty().size > 8) OutlinedTextField(query, { query = it }, label = { Text("Поиск по пакету") })
    apps.orEmpty().filter { it.contains(query, true) }.take(40).forEach { pkg ->
        OutlinedButton(onClick = { select(pkg) }) {
            Text(when (pkg) {
                DisplayContract.GAME.pkg -> "Проверить тестовую игру"
                DisplayContract.READER.pkg -> "Проверить читалку"
                else -> pkg
            })
        }
    }
    if (apps.orEmpty().count { it.contains(query, true) } > 40) Text("Показаны первые 40. Уточните поиск.")
}

private data class Facts(val version: Long, val engine: String, val signature: String)

@Suppress("DEPRECATION")
private fun facts(context: Context, pkg: String): Facts {
    val pm = context.packageManager
    val modern = Build.VERSION.SDK_INT >= 28
    val info = pm.getPackageInfo(pkg, if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
    val signatures = if (modern) info.signingInfo?.apkContentsSigners else info.signatures
    val signer = signatures.orEmpty().joinToString("\n") { signature ->
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
    }
    val app = requireNotNull(info.applicationInfo)
    val unity = runCatching {
        val files = listOf(app.sourceDir) + app.splitSourceDirs.orEmpty().take(12)
        files.any { path -> ZipFile(path).use { it.getEntry("assets/bin/Data/globalgamemanagers") != null } } &&
            files.any { path -> ZipFile(path).use { zip ->
                Build.SUPPORTED_ABIS.any { zip.getEntry("lib/$it/libunity.so") != null }
            } }
    }.getOrDefault(false)
    return Facts(if (modern) info.longVersionCode else info.versionCode.toLong(),
        if (unity) "признаки Unity" else "движок не определён", signer.ifEmpty { "недоступна" })
}

@Composable
internal fun CatalogCard(pkg: String, work: Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val info by produceState<Facts?>(null, pkg, retry) {
        failed = false
        value = withContext(Dispatchers.IO) { runCatching { facts(context, pkg) }.getOrNull() }
        failed = value == null
        if (failed) BetaError.PACKAGE.record(context)
    }
    BackHandler { back() }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton(onClick = back) { Text("Назад") }
                Text(pkg)
            }
            val current = info
            if (current == null) {
                Text(if (failed) "APK недоступен. Обновите каталог." else "Анализ APK…")
                if (failed) TextButton(onClick = { retry++ }) { Text("Повторить анализ") }
                return@Column
            }
            Text("Версия ${current.version} · ${current.engine}")
            TextButton(onClick = { details = !details }) {
                Text("Подпись SHA-256 · " + current.signature.take(12))
            }
            if (details) Text(current.signature)
            val choice = DisplayContract.values().singleOrNull { it.pkg == pkg }
            if (work && choice != null) {
                OwnedSessionPanel(choice) {}
            } else {
                Text(if (choice == null) "Профиль несовместим · только обычный запуск"
                    else "Профиля нет · настройка доступна в рабочем профиле")
                if (failed) Text("Приложение изменилось или недоступно")
                OutlinedButton(onClick = {
                    scope.launch {
                        failed = runCatching {
                        check(withContext(Dispatchers.IO) { facts(context, pkg) } == current)
                        val intent = requireNotNull(context.packageManager.getLaunchIntentForPackage(pkg))
                        check(intent.component?.packageName == pkg)
                        context.startActivity(intent)
                        }.isFailure
                        if (failed) BetaError.LAUNCH.record(context)
                    }
                }) { Text("Обычный запуск") }
            }
        }
    }
}
