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
import kotlinx.coroutines.*

@Composable
internal fun DeveloperProfilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf<List<DeveloperProfile>?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val signal = remember { AtomicCancellationSignal() }
    DisposableEffect(Unit) { onDispose { signal.cancel() } }
    BackHandler { onBack() }
    LaunchedEffect(Unit) {
        profiles = withContext(Dispatchers.IO) { DeveloperProfiles.recent(context) }
    }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick = onBack) { Text("Назад") }
                Text("Профили анализа", style = MaterialTheme.typography.headlineSmall)
                Text("Последние 50 локальных профилей. Кандидаты требуют проверки в игре. Запуск доступен только для совпадающего установленного APK без активации модов.",
                    style = MaterialTheme.typography.bodyMedium)
                if (profiles == null) CircularProgressIndicator()
                else if (profiles?.isEmpty() == true) {
                    Text("Чтобы создать первый профиль, откройте APK в разделе разработчика и дождитесь завершения анализа.")
                }
            }
            items(profiles.orEmpty(), key = { it.sha256 }) { profile ->
                val source = profile.source
                val open = selected == profile.sha256
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(source.packageName, style = MaterialTheme.typography.titleMedium)
                        Text("Версия ${source.versionName.ifBlank { "без имени" }} · код ${source.versionCode} · ${profile.sha256.take(12)}")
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
                                        check(current.apkFiles.size == 1) { "Для комплекта split APK требуется отдельный профиль." }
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
