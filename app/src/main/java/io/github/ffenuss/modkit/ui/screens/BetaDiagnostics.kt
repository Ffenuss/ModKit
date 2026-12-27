package io.github.ffenuss.modkit.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import io.github.ffenuss.modkit.BuildConfig

/** Closed vocabulary only. Never persist exception text, file names or installed packages. */
internal enum class BetaError {
    CATALOG, PACKAGE, ANALYSIS, APPLY, DOCUMENT, FORMAT, PICKER, STORAGE, SWITCH, LAUNCH;

    fun record(context: Context) {
        context.getSharedPreferences("beta-status", Context.MODE_PRIVATE).edit().putString("last", name).apply()
    }
}

private fun summary(context: Context): String {
    val profile = runCatching {
        val users = requireNotNull(context.getSystemService(UserManager::class.java))
        when {
            io.github.ffenuss.modkit.space.ManagedProfile.current(context) -> "текущий рабочий"
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS) -> "не поддерживается"
            users.userProfiles.none { it != Process.myUserHandle() } -> "рабочий не виден"
            Build.VERSION.SDK_INT >= 35 && users.userProfiles.any { context.getSystemService(android.content.pm.CrossProfileApps::class.java)?.isManagedProfile(it) == true } -> "рабочий найден"
            else -> "виден другой профиль, тип не подтверждён"
        }
    }.getOrDefault("статус недоступен")
    val last = context.getSharedPreferences("beta-status", Context.MODE_PRIVATE).getString("last", null)
    val code = BetaError.values().firstOrNull { it.name == last }?.name ?: "нет"
    val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
    return listOf("ModKit ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
        "ABI · ${Build.SUPPORTED_ABIS.joinToString()}",
        "Поддержка рабочих профилей · " + if (supported) "есть" else "нет",
        "Профиль · $profile", "Последняя ошибка · $code",
        "Только на этом устройстве. Отправки нет.").joinToString("\n")
}

@Composable
internal fun DiagnosticsButton() {
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    TextButton(onClick = { report = summary(context) }) { Text("Диагностика") }
    report?.let {
        AlertDialog(onDismissRequest = { report = null }, title = { Text("Локальная диагностика") },
            text = { Text(it) }, confirmButton = {
                TextButton(onClick = { report = null }) { Text("Закрыть") }
            })
    }
}
