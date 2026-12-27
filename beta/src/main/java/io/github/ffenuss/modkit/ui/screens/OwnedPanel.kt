package io.github.ffenuss.modkit.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.ffenuss.modkit.space.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

@Composable
internal fun OwnedSessionPanel(choice: DisplayContract, onSaved: (Identity) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf<OwnedSession.Prepared?>(null) }
    var message by remember { mutableStateOf("Проверяем совместимость…") }
    var signal by remember { mutableStateOf<AtomicBoolean?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { signal?.set(true) } }

    fun verify(previous: OwnedSession.Prepared?, label: String? = null, record: String? = null) {
        if (signal != null) return
        val token = AtomicBoolean()
        signal = token
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    try {
                        OwnedSession.prepare(context, choice, previous, token)
                    } catch (failure: IllegalStateException) {
                        ensureActive()
                        if (choice == DisplayContract.READER && !token.get()) ReaderVariants.expire(context)
                        throw failure
                    }
                }
                ready = result
                val profile = result.profile
                val version = profile.source.versionCode
                message = if (choice == DisplayContract.READER) "Проверка пройдена. Выберите тему и размер, затем сохраните пример."
                    else "Проверка пройдена. Сохраните пример, затем запустите игру."
                onSaved(profile)
                if (previous != null) {
                    val selected = withContext(Dispatchers.IO) {
                        val name = requireNotNull(label)
                        val raw = requireNotNull(record)
                        if (choice == DisplayContract.READER) ReaderVariants.read(context, profile.sha256, version, name, raw)
                        else {
                            check(GameVariants.list(context)[name] == raw && raw == Variant.game(name, profile.sha256, version))
                            null
                        }
                    }
                    ensureActive()
                    context.startActivity(OwnedSession.intent(context, result, selected))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token.get()) return@launch
                (if (previous == null) BetaError.ANALYSIS else BetaError.APPLY).record(context)
                ready = null
                message = "Профиль несовместим · " + ((e as? IllegalStateException)?.message
                    ?: "Проверьте установку и повторите анализ.")
            } finally {
                if (signal === token) signal = null
            }
        }
    }
    LaunchedEffect(Unit) { verify(null) }
    val busy = signal != null
    if (busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = {
            signal?.set(true)
            job?.cancel()
            signal = null
            ready = null
            message = "Проверка отменена. Запуск не выполнен."
        }) { Text("Отменить проверку") }
    }
    Text(message)
    val current = ready
    if (current == null) Button(onClick = { verify(null) }, enabled = !busy) { Text("Повторить проверку") }
    else when (choice) {
        DisplayContract.READER -> ReaderEditor(current, busy) { name, raw -> verify(current, name, raw) }
        DisplayContract.GAME -> GameEditor(current, busy) { name, raw -> verify(current, name, raw) }
    }
}
