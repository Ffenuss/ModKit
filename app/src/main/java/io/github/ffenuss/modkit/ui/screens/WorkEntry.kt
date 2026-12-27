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
private const val MANUAL = "Откройте ModKit со значком портфеля на вкладке «Работа», если это разрешено."
private const val LOCKED = "Профиль заблокирован или остановлен. Разблокируйте его в Android и повторите проверку."

private fun inspect(context: Context): Route {
    try {
        val users = context.getSystemService(UserManager::class.java) ?: return Route(MANUAL)
        if (!users.isUserUnlocked) return Route(LOCKED)
        if (io.github.ffenuss.modkit.space.ManagedProfile.current(context)) return Route(
            "Рабочий профиль. ModKit проверит только выбранное тестовое приложение и сохранит профиль анализа здесь. Запуск потребует отдельного нажатия.",
            local = true
        )
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS))
            return Route("Устройство не поддерживает рабочие профили.")
        if (Build.VERSION.SDK_INT < 28) return Route("Автоматический переход требует Android 9. $MANUAL")
        val others = users.userProfiles.filter { it != Process.myUserHandle() }
        if (others.isEmpty()) return Route("Нет видимого рабочего профиля. Для создания требуется приложение управления (DPC) и системное согласие. ModKit профили не создаёт.")
        val cross = context.getSystemService(CrossProfileApps::class.java) ?: return Route(MANUAL)
        val eligible = cross.targetUserProfiles.filter {
            it in others && (Build.VERSION.SDK_INT < 35 || cross.isManagedProfile(it))
        }
        val candidate = eligible.singleOrNull() ?: others.singleOrNull()
            ?: return Route("Нельзя однозначно выбрать профиль. $MANUAL")
        if (users.isQuietModeEnabled(candidate)) return Route("Профиль приостановлен. Включите рабочие приложения в Android.")
        if (!users.isUserUnlocked(candidate)) return Route(LOCKED)
        if (candidate !in eligible) return Route("Рабочая копия ModKit недоступна. Проверьте установку и разрешение администратора. $MANUAL")
        val label = cross.getProfileSwitchingLabel(candidate)
        return Route("ModKit открыт вне рабочего профиля. Доступен переход «$label». Тип профиля будет проверен при открытии.", candidate)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Каталог", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                DiagnosticsButton()
            }
            Text(route.message)
            if (route.target != null) Button(onClick = { pending = route }) { Text("Открыть другой профиль") }
            if (notice.isNotEmpty()) Text(notice)
            Row {
            OutlinedButton(onClick = { route = inspect(context); refresh++; notice = "" }) { Text("Обновить статус") }
            TextButton(onClick = { route = inspect(context); center = true }) { Text("Мои варианты") }
            }
            Text("Исходный APK не меняется. Для несовместимых приложений профиль не создаётся.",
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
            title = { Text("Открыть ModKit в другом профиле?") },
            text = { Text("Продолжайте только с разрешения владельца профиля. Личные файлы и настройки не передаются.") },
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
