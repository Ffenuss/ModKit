package io.github.ffenuss.modkit.ui.screens

import android.content.Context
import io.github.ffenuss.modkit.space.DisplayContract
import io.github.ffenuss.modkit.space.Variant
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
import io.github.ffenuss.modkit.space.ReaderReview
import kotlinx.coroutines.*

internal val ReaderVariants = Variants(DisplayContract.READER)
internal val GameVariants = Variants(DisplayContract.GAME)
internal fun variants(app: DisplayContract) = if (app == DisplayContract.READER) ReaderVariants else GameVariants

internal class Variants(private val app: DisplayContract) {
    @Synchronized fun change(context: Context, source: String, expected: String, target: String?) {
        val all = list(context)
        check(all[source] == expected)
        val edit = store(context).edit().remove(source)
        if (target != null) {
            check(target !in all)
            edit.putString(target, Variant.parse(app, source, expected).renamed(target))
        }
        check(edit.commit())
    }

    private fun store(context: Context) = context.getSharedPreferences(if (app == DisplayContract.READER) "owned-reader-v2" else "owned-game-v1", Context.MODE_PRIVATE)
    fun list(context: Context) = store(context).all.mapValues { it.value as? String ?: "" }.toSortedMap()

    @Synchronized fun save(context: Context, name: String, record: String, previous: String?) {
        val all = list(context)
        Variant.parse(app, name, record)
        check(all[name] == previous && (previous != null || all.size < 8))
        check(store(context).edit().putString(name, record).commit())
    }

    @Synchronized fun copyReviewed(context: Context, source: String, raw: String, name: String, record: String) {
        check(list(context)[source] == raw && source != name) { "Исходная запись изменилась" }
        save(context, name, record, null)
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

private data class ReviewDialog(val source: String, val raw: String, val destination: String,
                                val review: ReaderReview)

@Composable
internal fun ReaderEditor(prepared: OwnedSession.Prepared, busy: Boolean, apply: (String, String) -> Unit) {
    val context = LocalContext.current
    val hash = prepared.profile.sha256
    val version = prepared.profile.source.versionCode
    val scope = rememberCoroutineScope()
    val requested = LocalVariant.current
    val defaults = prepared.setting as ReaderSettings
    var draft by remember(hash) { mutableStateOf(defaults) }
    var records by remember(hash) { mutableStateOf<Map<String, String>?>(null) }
    var name by remember(hash) { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var pending by remember(hash) { mutableStateOf<ReviewDialog?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(hash) {
        val all = withContext(Dispatchers.IO) { ReaderVariants.list(context) }
        records = all
        if (requested != null && all[requested.name] == requested.raw) {
            val restored = runCatching { ReaderSettings.decode(requested.name, hash, requested.raw, version) }.getOrNull()
            if (restored != null) {
                draft = restored
                name = requested.name
                return@LaunchedEffect
            }
        }
        name = (1..8).map { "Вариант $it" }.firstOrNull { it !in all }.orEmpty()
    }
    val all = records ?: return
    val stale = all.filter { (label, raw) ->
        runCatching { ReaderSettings.decode(label, hash, raw, version) }.isFailure
    }
    if (stale.isNotEmpty()) {
        Text("Устаревшие варианты: ${stale.size}. Сравните настройки перед созданием копии.")
        if (all.size >= 8) Text("Нет места для копии. Исходные варианты сохранены.")
    }
    fun review(label: String, raw: String) {
        val destination = (1..8).map { "Вариант $it" }.firstOrNull { it !in all } ?: return
        saving = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val pins = context.assets.open("owned-work.sha256").bufferedReader().use { it.readLines() }
                    ReaderReview.inspect(label, raw, pins, version, hash)
                }
                error = ""
                pending = ReviewDialog(label, raw, destination, result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = (failure as? IllegalArgumentException)?.message ?: "Не удалось проверить запись"
            } finally { saving = false }
        }
    }
    val enabled = !busy && !saving
    val record = runCatching { draft.encode(name, hash, version) }.getOrNull()
    val saved = record != null && all[name] == record
    val night = draft.theme == "night"
    val theme = if (night) "Ночь" else "Сепия"
    val paper = if (night) Color(0xff101826) else Color(0xffefdab1)
    val ink = if (night) Color(0xffe0eaff) else Color(0xff202020)
    Text("На берегу тихо шумит лес.", Modifier.fillMaxWidth().background(paper).padding(10.dp),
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
                        onClick = { draft = ReaderSettings.of(draft.theme, size) }, label = { Text(if (size == 24) "Обычный" else "Крупный") })
                }
                else -> error("Неизвестное поле")
            }
        }
    }
    OutlinedTextField(value = name, onValueChange = { if (it.length <= 32) name = it },
        label = { Text("Имя варианта") }, enabled = enabled, singleLine = true)
    if (record == null) Text("Введите имя из букв, цифр, пробелов, дефиса и подчёркивания.")
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    if (name in stale) Text("Для копии выберите другое имя. Устаревшую запись нельзя заменить.")
    Row {
        if (saved) {
            Button(contentPadding = PaddingValues(8.dp), enabled = enabled, onClick = { confirm = true }) { Text("Применить вариант") }
        } else {
            Button(enabled = enabled && record != null && name !in stale && (name in all || all.size < 8), onClick = {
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
        VariantTransfer(prepared, enabled, name, record.takeIf { saved }, { saving = it }) { updated, label, file ->
            records = updated
            name = label
            draft = requireNotNull(file.reader)
            error = ""
        }
    }
    if (all.isNotEmpty()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(enabled = enabled && all.size < 8, onClick = {
                name = (1..8).map { "Вариант $it" }.first { it !in all }
                draft = defaults
            }) { Text("Новый вариант") }
            Text("Сохранено ${all.size} из 8", style = MaterialTheme.typography.bodySmall)
        }
        for ((label, raw) in all) {
            val restored = runCatching { ReaderSettings.decode(label, hash, raw, version) }.getOrNull()
            if (restored == null) {
                TextButton(enabled = enabled && all.size < 8, onClick = { review(label, raw) }) {
                    Text("Сравнить $label")
                }
            } else TextButton(enabled = enabled, onClick = {
                name = label
                draft = restored
            }) { Text("Загрузить $label") }
        }
    }
    pending?.let { dialog ->
        val old = dialog.review.settings
        val compatible = dialog.review.changes.values.all {
            it == ReaderReview.Status.KEEP || it == ReaderReview.Status.DOMAIN_CHANGED
        }
        fun describe(value: ReaderSettings) =
            (if (value.theme == "night") "Ночь" else "Сепия") + " · ${value.textSp} sp"
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text("Сравнение настроек") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${dialog.source} · версия ${dialog.review.sourceVersion} · ${describe(old)}")
                    Text("Версия $version по умолчанию · ${describe(defaults)}")
                    for ((field, status) in dialog.review.changes) {
                        val key = if (field == ReaderSettings.Field.THEME) "Тема" else "Размер текста"
                        val reason = when (status) {
                            ReaderReview.Status.KEEP -> "можно сохранить"
                            ReaderReview.Status.DOMAIN_CHANGED -> "список изменился, выбор допустим"
                            ReaderReview.Status.RESELECT -> "нужно выбрать другое значение"
                            ReaderReview.Status.ADDED -> "новое поле, нужен выбор"
                            ReaderReview.Status.REMOVED -> "поле удалено"
                            else -> "значение повреждено"
                        }
                        Text("$key — $reason")
                    }
                    Text(if (compatible) "Копия «${dialog.destination}» · ${describe(old)}. Исходник останется. Запуск отдельно."
                        else "Перенос заблокирован. Создайте вариант вручную.")
                }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Отмена") } },
            confirmButton = {
                if (compatible) TextButton(onClick = {
                    pending = null
                    saving = true
                    scope.launch {
                        try {
                            records = withContext(Dispatchers.IO) {
                                OwnedSession.prepare(context, prepared.choice, prepared)
                                ReaderVariants.copyReviewed(context, dialog.source, dialog.raw,
                                    dialog.destination, old.encode(dialog.destination, hash, version))
                                ReaderVariants.list(context)
                            }
                            name = dialog.destination
                            draft = old
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            error = "Копия не создана. Повторите анализ и сравнение."
                        } finally { saving = false }
                    }
                }) { Text("Создать копию") }
            })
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
