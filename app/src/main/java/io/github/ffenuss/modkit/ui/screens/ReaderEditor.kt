package io.github.ffenuss.modkit.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ffenuss.modkit.space.DisplayContract.ReaderSettings
import io.github.ffenuss.modkit.space.OwnedSession
import kotlinx.coroutines.*

internal object ReaderVariants {
    private fun store(context: Context) = context.getSharedPreferences("owned-reader-v2", Context.MODE_PRIVATE)
    fun list(context: Context) = store(context).all.mapValues { it.value as? String ?: "" }.toSortedMap()

    @Synchronized fun save(context: Context, name: String, record: String, previous: String?) {
        val all = list(context)
        check(all[name] == previous && (previous != null || all.size < 8))
        check(store(context).edit().putString(name, record).commit())
    }

    @Synchronized fun expire(context: Context) {
        val edit = store(context).edit()
        for ((name, raw) in list(context)) {
            if (!raw.startsWith("stale|")) edit.putString(name, "stale|$raw")
        }
        check(edit.commit())
    }

    fun read(context: Context, hash: String, version: Long, name: String, expected: String): ReaderSettings {
        check(list(context)[name] == expected) { "Вариант изменился" }
        return ReaderSettings.decode(name, hash, expected, version)
    }
}

@Composable
internal fun ReaderEditor(prepared: OwnedSession.Prepared, busy: Boolean, apply: (String, String) -> Unit) {
    val context = LocalContext.current
    val hash = prepared.profile.sha256
    val version = prepared.profile.source.versionCode
    val scope = rememberCoroutineScope()
    val defaults = prepared.setting as ReaderSettings
    var draft by remember(hash) { mutableStateOf(defaults) }
    var records by remember(hash) { mutableStateOf<Map<String, String>?>(null) }
    var name by remember(hash) { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(hash) {
        val all = withContext(Dispatchers.IO) { ReaderVariants.list(context) }
        records = all
        name = (1..8).map { "Вариант $it" }.firstOrNull { it !in all }.orEmpty()
    }
    val all = records ?: return
    val stale = all.count { (label, raw) ->
        runCatching { ReaderSettings.decode(label, hash, raw, version) }.isFailure
    }
    if (stale > 0) Text("Устаревшие варианты: $stale. Проверьте новые настройки и сохраните под новым именем или замените старый вариант.")
    val enabled = !busy && !saving
    val record = runCatching { draft.encode(name, hash, version) }.getOrNull()
    val saved = record != null && all[name] == record
    val night = draft.theme == "night"
    val theme = if (night) "Ночь" else "Сепия"
    val paper = if (night) Color(0xff101826) else Color(0xffefdab1)
    val ink = if (night) Color(0xffe0eaff) else Color(0xff202020)
    Text("Пример текста", Modifier.fillMaxWidth().background(paper).padding(10.dp),
        color = ink, fontSize = draft.textSp.sp, lineHeight = (draft.textSp + 4).sp)
    for (field in defaults.controls()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (field) {
                ReaderSettings.Field.THEME -> for (value in ReaderSettings.THEMES) {
                    FilterChip(selected = draft.theme == value, enabled = enabled,
                        onClick = { draft = ReaderSettings.of(value, draft.textSp) },
                        label = { Text(if (value == "night") "Ночь" else "Сепия") })
                }
                ReaderSettings.Field.TEXT_SP -> for (size in ReaderSettings.SIZES) {
                    FilterChip(selected = draft.textSp == size, enabled = enabled,
                        onClick = { draft = ReaderSettings.of(draft.theme, size) }, label = { Text("$size sp") })
                }
                else -> error("Неизвестное поле")
            }
        }
    }
    OutlinedTextField(value = name, onValueChange = { if (it.length <= 32) name = it },
        label = { Text("Имя варианта") }, enabled = enabled, singleLine = true)
    if (record == null) Text("Введите имя из букв, цифр, пробелов, дефиса и подчёркивания.")
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    if (saved) {
        Button(enabled = enabled, onClick = { confirm = true }) { Text("Применить вариант") }
    } else {
        Button(enabled = enabled && record != null && (name in all || all.size < 8), onClick = {
            val value = requireNotNull(record)
            saving = true
            scope.launch {
                try {
                    records = withContext(Dispatchers.IO) {
                        ReaderVariants.save(context, name, value, all[name])
                        ReaderVariants.list(context)
                    }
                    error = ""
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = "Не удалось сохранить. Откройте профиль заново."
                } finally { saving = false }
            }
        }) { Text(if (name in all) "Заменить вариант" else "Сохранить вариант") }
    }
    if (all.isNotEmpty()) {
        Text("Сохранено ${all.size} из 8")
        for ((label, raw) in all) {
            val restored = runCatching { ReaderSettings.decode(label, hash, raw, version) }.getOrNull()
            TextButton(enabled = enabled, onClick = {
                name = label
                draft = restored ?: defaults
            }) { Text(if (restored == null) "$label · устарел или повреждён, пересоздать" else "Загрузить $label") }
        }
        TextButton(enabled = enabled && all.size < 8, onClick = {
            name = (1..8).map { "Вариант $it" }.first { it !in all }
            draft = defaults
        }) { Text("Новый вариант") }
    }
    if (confirm && saved) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Применить в рабочей читалке?") },
        text = { Text("$name · $theme · ${draft.textSp} sp") },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } },
        confirmButton = { TextButton(onClick = {
            confirm = false
            apply(name, requireNotNull(record))
        }) { Text("Подтвердить запуск") } })
}
