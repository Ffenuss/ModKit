package io.github.ffenuss.modkit.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ffenuss.modkit.MainActivity

private data class Route(val message: String, val target: UserHandle? = null, val local: Boolean = false)
private const val MANUAL = "Можно посмотреть пример здесь. Открывайте копию с портфелем только в разрешённом тестовом профиле."
private const val LOCKED = "Профиль заблокирован или остановлен. Разблокируйте его в Android и повторите проверку."

private fun inspect(context: Context): Route {
    try {
        val users = context.getSystemService(UserManager::class.java) ?: return Route(MANUAL)
        if (!users.isUserUnlocked) return Route(LOCKED)
        if (io.github.ffenuss.modkit.space.ManagedProfile.current(context)) return Route(
            "Рабочий профиль подтверждён. Выберите приложение, проверьте пример и подтвердите запуск. Личная копия останется прежней.",
            local = true
        )
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS))
            return Route("Устройство не поддерживает рабочие профили.")
        if (Build.VERSION.SDK_INT < 28) return Route("Автоматический переход требует Android 9. $MANUAL")
        val others = users.userProfiles.filter { it != Process.myUserHandle() }
        io.github.ffenuss.modkit.space.ProfileChoice.previewReason(others.size)?.let { return Route(it) }
        val cross = context.getSystemService(CrossProfileApps::class.java) ?: return Route(MANUAL)
        val eligible = cross.targetUserProfiles.filter {
            it in others && (Build.VERSION.SDK_INT < 35 || cross.isManagedProfile(it))
        }
        val candidate = eligible.singleOrNull() ?: others.singleOrNull()
            ?: return Route("Тип другого профиля не подтверждён. $MANUAL")
        if (users.isQuietModeEnabled(candidate)) return Route("Профиль приостановлен. Включите рабочие приложения в Android.")
        if (!users.isUserUnlocked(candidate)) return Route(LOCKED)
        if (candidate !in eligible) return Route("Рабочая копия ModKit недоступна. Android не предложил переход. Установку и разрешения в другом профиле проверить нельзя. $MANUAL")
        return Route("Здесь доступен только пример. Android предлагает другую копию ModKit. Её профиль проверим после перехода.", candidate)
    } catch (_: RuntimeException) {
        return Route("Android не разрешил проверить профиль. $MANUAL")
    }
}

@Composable
internal fun WorkEntry(onExit: () -> Unit) {
    val context = LocalContext.current
    var route by remember { mutableStateOf(inspect(context)) }
    var pending by remember { mutableStateOf<Route?>(null) }
    var center by rememberSaveable { mutableStateOf(false) }
    var requested by remember { mutableStateOf<VariantRow?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf("") }
    selected?.let { pkg ->
        CompositionLocalProvider(LocalVariant provides requested) {
            CatalogCard(pkg, route.local) { selected = null; requested = null; refresh++ }
        }
        return
    }
    if (center) {
        VariantCenter(route.local, { center = false }) { row ->
            requested = row
            selected = row.app.pkg
        }
        return
    }
    fun cancel() {
        pending = null
        notice = "Переход отменён"
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("С чего начать", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                DiagnosticsButton()
            }
            Text(route.message)
            if (route.target != null) Button(onClick = { pending = route }) { Text("Открыть другой профиль") }
            if (notice.isNotEmpty()) Text(notice)
            Row {
                OutlinedButton(onClick = { route = inspect(context); refresh++; notice = "" }) { Text("Обновить статус") }
                TextButton(onClick = { route = inspect(context); center = true }) { Text("Мои варианты") }
            }
            Text("Меняется только вид тестового приложения при запуске. Файл и личные данные не изменяются.",
                style = MaterialTheme.typography.bodySmall)
            LocalCatalog(refresh) { pkg ->
                route = inspect(context)
                selected = pkg
            }
            TextButton(onClick = onExit) { Text(if (io.github.ffenuss.modkit.BuildConfig.FIXTURE_BETA) "Закрыть ModKit" else "К главному экрану") }
        }
    }
    pending?.let { choice ->
        AlertDialog(onDismissRequest = { cancel() },
            title = { Text("Открыть другую копию ModKit?") },
            text = { Text("Только для выделенного профиля с разрешением владельца. Если профиль чужой или его назначение неизвестно, нажмите «Отмена».") },
            dismissButton = { TextButton(onClick = { cancel() }) { Text("Отмена") } },
            confirmButton = { TextButton(onClick = {
                pending = null
                route = inspect(context)
                val target = choice.target
                if (target != null && route.target == target && Build.VERSION.SDK_INT >= 28) {
                    try {
                        requireNotNull(context.getSystemService(CrossProfileApps::class.java))
                            .startMainActivity(ComponentName(context, MainActivity::class.java), target)
                        notice = ""
                    } catch (_: RuntimeException) {
                        BetaError.SWITCH.record(context)
                        notice = "Переход недоступен. $MANUAL"
                    }
                } else notice = "Состояние профиля изменилось"
            }) { Text("Продолжить") } })
    }
}
