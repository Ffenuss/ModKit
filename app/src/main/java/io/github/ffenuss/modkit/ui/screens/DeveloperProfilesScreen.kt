package io.github.ffenuss.modkit.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ffenuss.modkit.analysis.AtomicCancellationSignal
import io.github.ffenuss.modkit.data.InstalledAppRepository
import io.github.ffenuss.modkit.space.DeveloperProfile
import io.github.ffenuss.modkit.space.DeveloperProfiles
import io.github.ffenuss.modkit.space.OriginalInstalledPackageLauncher
import io.github.ffenuss.modkit.space.PracticeOptions
import io.github.ffenuss.modkit.space.SpaceAnalysisSelection
import io.github.ffenuss.modkit.space.SpaceTrustedHost
import kotlinx.coroutines.*
import io.github.ffenuss.modkit.space.OwnedSession
import io.github.ffenuss.modkit.space.DisplayContract
import io.github.ffenuss.modkit.BuildConfig

@Composable
internal fun DeveloperProfilesScreen(initialHash: String? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf<List<DeveloperProfile>?>(null) }
    var selected by rememberSaveable { mutableStateOf(initialHash) }
    var shared by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sharedOnly by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var shareError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val signal = remember { AtomicCancellationSignal() }
    DisposableEffect(Unit) { onDispose { signal.cancel() } }
    BackHandler { onBack() }
    LaunchedEffect(Unit) {
        val (catalog, local) = withContext(Dispatchers.IO) {
            val catalog = SpaceAnalysisSelection.shared(context)
            val pinned = initialHash?.let { DeveloperProfiles.read(context, it) }
            catalog to (listOfNotNull(pinned) + catalog + DeveloperProfiles.recent(context)).distinctBy { it.sha256 }
        }
        shared = catalog.map { it.sha256 }.toSet()
        profiles = local
    }
    fun revoke(digest: String?) {
        busy = true
        shareError = null
        scope.launch {
            try {
                shared = withContext(Dispatchers.IO) {
                    if (digest == null) SpaceAnalysisSelection.clear(context)
                    else SpaceAnalysisSelection.revoke(context, digest)
                    SpaceAnalysisSelection.shared(context).map { it.sha256 }.toSet()
                }
                if (shared.isEmpty()) sharedOnly = false
                status = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                shareError = failure.message ?: "Не удалось отозвать профиль."
            } finally { busy = false }
        }
    }
    if (confirmClear) {
        AlertDialog(onDismissRequest = { confirmClear = false },
            title = { Text("Отозвать все профили?") },
            text = { Text("Companion потеряет доступ к сводкам. Локальные профили останутся в ModKit.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; revoke(null) }) { Text("Отозвать все") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } })
    }
    val visible = remember(profiles, shared, sharedOnly, search) {
        val term = if (profiles.orEmpty().size > 3) search.trim() else ""
        profiles.orEmpty().filter { item ->
            (!sharedOnly || shared.isEmpty() || item.sha256 in shared) &&
                (term.isEmpty() || item.source.packageName.contains(term, true) ||
                    item.source.versionName.contains(term, true) ||
                    item.source.versionCode.toString().contains(term) || item.engines.any { it.contains(term, true) })
        }
    }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick = onBack) { Text("Назад") }
                Text("Профили анализа", style = MaterialTheme.typography.headlineSmall)
                if (BuildConfig.DEBUG && remember { context.assets.list("")?.contains("owned-pair.sha256") == true }) {
                    OwnedSessionPanel(null) { profile ->
                        profiles = (listOf(profile) + profiles.orEmpty()).distinctBy { it.sha256 }
                    }
                }
                if (shared.isNotEmpty()) {
                    Text("В Space Companion · ${shared.size} из 32")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { sharedOnly = !sharedOnly }) {
                            Text(if (sharedOnly) "Все профили" else "Только переданные")
                        }
                        TextButton(onClick = { confirmClear = true }, enabled = !busy) {
                            Text("Отозвать все")
                        }
                    }
                }
                if (profiles.orEmpty().size > 3) {
                    OutlinedTextField(value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Пакет, версия или движок") })
                }
                shareError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Профили анализа содержат сведения об игре. Запуск оригинала не активирует модификации.",
                    style = MaterialTheme.typography.bodyMedium)
                if (profiles == null) CircularProgressIndicator()
                else if (profiles?.isEmpty() == true) {
                    Text("Чтобы создать первый профиль, откройте APK в разделе разработчика и дождитесь завершения анализа.")
                }
            }
            if (!profiles.isNullOrEmpty() && visible.isEmpty()) item { Text("Совпадений нет") }
            items(visible, key = { it.sha256 }) { profile ->
                val source = profile.source
                val open = selected == profile.sha256
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(source.packageName, style = MaterialTheme.typography.titleMedium)
                        Text("Версия ${source.versionName.ifBlank { "без имени" }} · код ${source.versionCode} · ${profile.sha256.take(12)}")
                        Text("Файлов APK: ${profile.apkCount} · " + if (profile.sha256 in shared) "выбран для Companion" else "локальный")
                        Text("Методов DEX: ${profile.methods} · кандидатов: ${profile.candidates}")
                        if (profile.partial) Text("Есть ограничения анализа", color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = {
                            selected = if (open) null else profile.sha256
                            status = null
                        }, enabled = !busy) { Text(if (open) "Свернуть" else "Подробнее") }
                        if (open) {
                            Text(profile.engines.joinToString("\n").ifBlank { "Движок не определён" })
                            if (profile.abis.isNotEmpty()) Text("ABI · " + profile.abis.joinToString())
                            Text("SHA-256 · " + profile.sha256, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                busy = true
                                status = null
                                scope.launch {
                                    try {
                                        val current = withContext(Dispatchers.IO) {
                                            val saved = DeveloperProfiles.read(context, profile.sha256)
                                            check(saved == profile) { "Профиль обновился. Откройте список заново." }
                                            InstalledAppRepository(context).find(source.packageName)
                                        } ?: error("Игра не установлена. Профиль сохранён отдельно.")
                                        check(current.packageName == source.packageName && current.versionCode == source.versionCode) { "Другая версия игры. Повторите анализ APK." }
                                        check(current.apkFiles.size == profile.apkCount) { "Состав APK изменился. Повторите анализ установленной игры." }
                                        // This checks the actual installed bytes and launcher before starting Android.
                                        OriginalInstalledPackageLauncher.launch(context, current.packageName, profile.sha256, signal)
                                        status = "Запущен оригинал без модификаций."
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        status = failure.message ?: "Не удалось проверить APK."
                                    } finally { busy = false }
                                }
                            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "Сверяем APK…" else "Проверить и запустить оригинал")
                            }
                            var initial by remember(profile.sha256) { mutableStateOf<Int?>(null) }
                            var optionsLoaded by remember(profile.sha256) { mutableStateOf(false) }
                            LaunchedEffect(profile.sha256) {
                                initial = withContext(Dispatchers.IO) {
                                    SpaceAnalysisSelection.editableStart(context, profile)
                                }
                                optionsLoaded = true
                            }
                            initial?.let { mask ->
                                Text("В начале тренировки", style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Checkbox(checked = (mask and PracticeOptions.STEP) != 0,
                                        onCheckedChange = { initial = mask xor PracticeOptions.STEP }, enabled = !busy)
                                    val spec = requireNotNull(PracticeOptions.spec(profile))
                                    Text(spec.primaryLabel())
                                    if (spec.hasShield()) {
                                        Spacer(Modifier.width(16.dp))
                                        Checkbox(checked = (mask and PracticeOptions.SHIELD) != 0,
                                            onCheckedChange = { initial = mask xor PracticeOptions.SHIELD }, enabled = !busy)
                                        Text("Щит")
                                    }
                                }
                                Text("Настройки сохранятся при передаче этого комплекта APK. На обычный запуск они не влияют.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = {
                                busy = true
                                status = null
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            SpaceAnalysisSelection.select(context, profile, signal, initial)
                                        }
                                        shared = withContext(Dispatchers.IO) {
                                            SpaceAnalysisSelection.shared(context).map { it.sha256 }.toSet()
                                        }
                                        check(SpaceTrustedHost.companionInstalled(context))
                                        SpaceTrustedHost.open(context)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        status = failure.message ?: "Не удалось открыть Companion."
                                    } finally { busy = false }
                                }
                            }, enabled = !busy && optionsLoaded, modifier = Modifier.fillMaxWidth()) {
                                Text(when {
                                    profile.sha256 !in shared -> "Передать в Space Companion"
                                    initial != null -> "Сохранить и открыть в Companion"
                                    else -> "Открыть в Companion"
                                })
                            }
                            if (profile.sha256 in shared) {
                                OutlinedButton(onClick = { revoke(profile.sha256) }, enabled = !busy,
                                    modifier = Modifier.fillMaxWidth()) { Text("Отозвать профиль") }
                            }
                            Text("В Companion сохраняется один профиль на игру. Передача другой версии заменит только её профиль.",
                                style = MaterialTheme.typography.bodySmall)
                            status?.let { Text(it) }
                            if (profile.hints.isEmpty()) Text("Кандидатов для проверки пока нет.")
                            else {
                                Text("Примеры кандидатов · до 24", style = MaterialTheme.typography.titleSmall)
                                profile.hints.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OwnedSessionPanel(choice: DisplayContract?, onSaved: (DeveloperProfile) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf<OwnedSession.Prepared?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Проверяем совместимость…") }
    var signal by remember { mutableStateOf<AtomicCancellationSignal?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { signal?.cancel() } }
    fun verify(previous: OwnedSession.Prepared?, variant: String? = null, expected: String? = null) {
        if (busy) return
        busy = true
        val token = AtomicCancellationSignal()
        signal = token
        job = scope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    try {
                        OwnedSession.prepare(context, choice, previous, token)
                    } catch (failure: IllegalStateException) {
                        ensureActive()
                        if (choice == DisplayContract.READER && !token.isCancelled()) ReaderVariants.expire(context)
                        throw failure
                    }
                }
                ready = profile
                message = if (choice == DisplayContract.READER) "Читалка · APK ${profile.profile.source.versionCode} · профиль v2" else if (choice != null) "${choice.pkg} · v1 · ${choice.key} = ${profile.setting}"
                    else "Совместимо · профиль v1 · отдельное хранилище"
                onSaved(profile.profile)
                if (previous != null) {
                    ensureActive()
                    val selection = if (choice == DisplayContract.READER) withContext(Dispatchers.IO) {
                        ReaderVariants.read(context, profile.profile.sha256, profile.profile.source.versionCode, requireNotNull(variant), requireNotNull(expected))
                    } else null
                    if (choice == DisplayContract.GAME && variant != null) {
                        withContext(Dispatchers.IO) {
                            check(GameVariants.list(context)[variant] == expected &&
                                expected == io.github.ffenuss.modkit.space.Variant.game(variant, profile.profile.sha256, profile.profile.source.versionCode))
                        }
                    }
                    ensureActive()
                    context.startActivity(OwnedSession.intent(context, profile, selection))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (token.isCancelled()) return@launch
                (if (previous == null) BetaError.ANALYSIS else BetaError.APPLY).record(context)
                ready = null
                message = (if (choice == DisplayContract.READER) "Сохранённые варианты недоступны. Повторите анализ и подтвердите новые настройки. " else "Запуск недоступен. ") + ((failure as? IllegalStateException)?.message
                    ?: "Проверьте установку тестовой пары.")
            } finally {
                if (signal === token) busy = false
            }
        }
    }
    LaunchedEffect(Unit) { verify(null) }
    if (busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = {
            signal?.cancel()
            job?.cancel()
            busy = false
            ready = null
            message = "Проверка отменена. Запуск не выполнен."
        }) { Text("Отменить проверку") }
    }
    Text(when {
        choice == null -> message
        ready != null -> "Профиль готов · $message"
        busy || signal?.isCancelled() == true -> message
        else -> "Профиль несовместим · $message"
    })
    val current = ready
    if (current != null && choice == DisplayContract.READER) {
        ReaderEditor(current, busy) { name, record -> verify(current, name, record) }
        return
    }
    if (current != null && choice == DisplayContract.GAME) {
        GameEditor(current, busy) { label, raw -> verify(current, label, raw) }
        return
    }
    Button(onClick = { verify(ready) }, enabled = !busy) {
        Text(if (ready == null) "Повторить проверку" else "Запустить тестовую сессию")
    }
}
