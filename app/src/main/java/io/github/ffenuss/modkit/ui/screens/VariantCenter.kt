package io.github.ffenuss.modkit.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ffenuss.modkit.space.DisplayContract
import io.github.ffenuss.modkit.space.OwnedSession
import io.github.ffenuss.modkit.space.Variant
import kotlinx.coroutines.*

internal data class VariantRow(val app: DisplayContract, val name: String, val raw: String,
                               val value: Variant?, val status: String)
internal val LocalVariant = compositionLocalOf<VariantRow?> { null }

@Composable
internal fun VariantCenter(work: Boolean, back: () -> Unit, select: (VariantRow) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<VariantRow?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val rows by produceState<List<VariantRow>?>(null, refresh) {
        value = null
        value = withContext(Dispatchers.IO) {
            DisplayContract.values().flatMap { app ->
                val records = variants(app).list(context)
                val current = if (work && records.isNotEmpty()) runCatching {
                    OwnedSession.prepare(context, app).profile
                }.getOrNull() else null
                records.map { (name, raw) ->
                    val item = runCatching { Variant.parse(app, name, raw) }.getOrNull()
                    val status = when {
                        item == null -> "Повреждён"
                        current == null -> "Неприменим"
                        item.expired || !current.matches(app.pkg, item.version, item.hash) -> "Устарел"
                        else -> "Готов"
                    }
                    VariantRow(app, name, raw, item, status)
                }
            }
        }
    }
    BackHandler { back() }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            TextButton(onClick = back) { Text("К каталогу") }
            Text(if (work) "Варианты · рабочий профиль" else "Варианты · текущий профиль")
            TextButton(onClick = { refresh++ }, enabled = !busy && rows != null) { Text("Проверить снова") }
            if (rows == null) Text("Проверка приложений…")
            else if (rows.isNullOrEmpty()) Text("Нет вариантов. Выберите приложение в каталоге рабочего профиля.")
            if (error.isNotEmpty()) Text(error)
            for (row in rows.orEmpty()) {
                HorizontalDivider()
                Text("${if (row.app == DisplayContract.GAME) "Testgame" else "Reader"} · ${row.name} · ${row.status}")
                row.value?.let { Text("Версия ${it.version}") }
                if (row.value != null && work) TextButton(onClick = { select(row) }) {
                    Text(if (row.status == "Готов") "Просмотр и запуск" else "Повторить анализ и пересоздать")
                }
                Row {
                    if (row.value != null) TextButton(enabled = !busy, onClick = {
                        target = ""; deleting = false; editing = row
                    }) { Text("Переименовать") }
                    TextButton(enabled = !busy, onClick = { deleting = true; editing = row }) {
                        Text("Удалить ${row.name}")
                    }
                }
            }
        }
    }
    editing?.let { row ->
        val duplicate = rows.orEmpty().any { it.app == row.app && it.name == target }
        val valid = deleting || (!duplicate && runCatching { requireNotNull(row.value).renamed(target) }.isSuccess)
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text(if (deleting) "Удалить только вариант?" else "Переименовать вариант?") },
            text = {
                Column {
                    Text("${if (row.app == DisplayContract.GAME) "Testgame" else "Reader"} · ${row.name}. Игра или читалка и их данные сохранятся.")
                    if (!deleting) {
                        OutlinedTextField(target, { if (it.length <= 32) target = it }, singleLine = true,
                            label = { Text("Новое имя") })
                        if (!valid) Text(if (duplicate) "Имя занято" else "До 32 букв, цифр, пробелов, дефисов и подчёркиваний")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val destination = if (deleting) null else target
                editing = null
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { variants(row.app).change(context, row.name, row.raw, destination) }
                        error = ""
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { BetaError.STORAGE.record(context); error = "Не удалось изменить запись. Проверьте имя и состояние варианта." }
                    finally { busy = false; refresh++ }
                }
            }) { Text(if (deleting) "Подтвердить удаление" else "Подтвердить имя") } })
    }
}

@Composable
internal fun GameEditor(prepared: OwnedSession.Prepared, busy: Boolean, launch: (String?, String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val requested = LocalVariant.current
    val hash = prepared.profile.sha256
    val version = prepared.profile.source.versionCode
    var name by remember(hash) { mutableStateOf(requested?.name ?: "Игра 1") }
    var records by remember(hash) { mutableStateOf<Map<String,String>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(hash) { records = withContext(Dispatchers.IO) { GameVariants.list(context) } }
    val all = records ?: return
    val raw = runCatching { Variant.game(name, hash, version) }.getOrNull()
    val saved = raw != null && all[name] == raw
    val enabled = !busy && !saving
    Text("Предпросмотр · крупная строка здоровья")
    Text("Здоровье · 100", fontSize = 28.sp, lineHeight = 34.sp)
    var confirm by remember { mutableStateOf(false) }
    if (confirm && saved) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Применить и открыть игру?") },
        text = { Text("«$name» увеличит строку здоровья только в рабочей игре.") },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } },
        confirmButton = { TextButton(onClick = { confirm = false; launch(name, raw) }) { Text("Подтвердить запуск") } })
    OutlinedTextField(name, { if (it.length <= 32) name = it }, enabled = enabled, singleLine = true,
        label = { Text("Имя варианта") })
    if (name in all && !saved) Text("Имя занято другой записью. Для новой копии измените имя.")
    if (error.isNotEmpty()) Text(error)
    if (!saved) Button(enabled = enabled && raw != null && name !in all && all.size < 8, onClick = {
        val label = name
        saving = true
        scope.launch {
            try {
                records = withContext(Dispatchers.IO) {
                    OwnedSession.prepare(context, DisplayContract.GAME, prepared)
                    GameVariants.save(context, label, requireNotNull(raw), null)
                    GameVariants.list(context)
                }
                error = ""
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { BetaError.STORAGE.record(context); error = "Не удалось сохранить. Повторите анализ." }
            finally { saving = false }
        }
    }) { Text("Сохранить пример") }
    Row {
        VariantTransfer(prepared, enabled, name, raw.takeIf { saved }, { saving = it }) { updated, label, _ ->
            records = updated
            name = label
        }
    }
    Button(enabled = enabled && saved, onClick = { confirm = true }) { Text("Применить и открыть игру") }
    for ((label, record) in all) {
        if (runCatching { Variant.game(label, hash, version) == record }.getOrDefault(false))
            TextButton(enabled = enabled, onClick = { name = label }) { Text("Загрузить $label") }
    }
}
