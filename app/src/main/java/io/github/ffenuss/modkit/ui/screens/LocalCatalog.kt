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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    if (apps == null) LinearProgressIndicator()
    if (unavailable) Text("Список недоступен. Нажмите «Обновить статус».")
    var more by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    BackHandler(enabled = more) { more = false }
    if (!more) for (item in DisplayContract.values()) {
        val game = item == DisplayContract.GAME
        val title = if (game) "Testgame · Игра" else "Reader · Читалка"
        val found = item.pkg in apps.orEmpty()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(if (game) "Увеличить строку здоровья" else "Выбрать тему и размер текста")
                if (found) Button(onClick = { select(item.pkg) },
                    modifier = Modifier.semantics { contentDescription = "Проверить приложение · $title" }) {
                    Text("Проверить приложение")
                } else if (apps != null && !unavailable) {
                    Text("В этом профиле приложение не видно. Нужна копия из того же комплекта.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    TextButton(onClick = { more = !more }) { Text(if (more) "Вернуться к примерам" else "Другие приложения") }
    if (!more) return
    Text("Только сведения и обычный запуск. Настройки не создаются.")
    val other = apps.orEmpty().filter { pkg -> DisplayContract.values().none { it.pkg == pkg } }
    if (other.size > 8) OutlinedTextField(query, { query = it }, label = { Text("Поиск по имени") })
    val names by produceState<List<Pair<String,String>>>(emptyList(), other) {
        value = withContext(Dispatchers.IO) {
            other.mapNotNull { pkg ->
                runCatching {
                    val pm = context.packageManager
                    pkg to pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().take(64)
                }.getOrNull()
            }
        }
    }
    val matches = names.filter { it.second.contains(query, true) }
    if (matches.isEmpty()) Text("Нет других доступных приложений. Обновите список или измените поиск.")
    for ((pkg, label) in matches.take(40)) {
        OutlinedButton(onClick = { select(pkg) }) { Text(label) }
    }
    if (matches.size > 40) Text("Показаны первые 40. Уточните поиск.")
}

@Composable
private fun PersonalExample(game: Boolean) {
    var large by remember { mutableStateOf(true) }
    var sepia by remember { mutableStateOf(true) }
    Text("Только пример в ModKit", style = MaterialTheme.typography.titleLarge)
    Text("Рабочее окружение здесь не подтверждено. Сохранение и применение отключены. Настройки приложения не изменятся.")
    if (!game) Row {
        FilterChip(!sepia, { sepia = false }, { Text("Ночь") })
        FilterChip(sepia, { sepia = true }, { Text("Сепия") })
    }
    Row {
        FilterChip(!large, { large = false }, { Text("Обычный") })
        FilterChip(large, { large = true }, { Text("Крупный") })
    }
    val size = if (game) { if (large) 28 else 19 } else if (large) 30 else 24
    val dark = !game && !sepia
    Surface(color = if (dark) Color(0xff101826) else Color(0xffefdab1),
        contentColor = if (dark) Color.White else Color(0xff202020), modifier = Modifier.fillMaxWidth()) {
        Text(if (game) "Здоровье · 100" else "На берегу тихо шумит лес.", Modifier.padding(16.dp),
            fontSize = size.sp, lineHeight = (size + 6).sp)
    }
    Text("Для запуска с настройками нужна разрешённая рабочая копия ModKit и этого приложения. Можно закончить на этом шаге.")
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
            val choice = DisplayContract.values().singleOrNull { it.pkg == pkg }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                TextButton(onClick = back) { Text("Назад") }
                Text(when(choice) { DisplayContract.GAME -> "Testgame · Игра"; DisplayContract.READER -> "Reader · Читалка"; null -> "О приложении" })
            }
            val current = info
            if (current == null) {
                Text(if (failed) "APK недоступен. Обновите каталог." else "Анализ APK…")
                if (failed) TextButton(onClick = { retry++ }) { Text("Повторить анализ") }
                return@Column
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Версия ${current.version}", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { details = !details }) { Text("Технические сведения") }
            }
            if (details) Text("$pkg · ${current.engine}\nПодпись SHA-256 · ${current.signature}")
            if (work && choice != null) {
                OwnedSessionPanel(choice) {}
            } else if (choice != null) {
                PersonalExample(choice == DisplayContract.GAME)
            } else {
                Text("Профиль несовместим · только обычный запуск")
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
