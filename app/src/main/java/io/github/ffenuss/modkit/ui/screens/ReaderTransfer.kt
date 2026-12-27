package io.github.ffenuss.modkit.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import io.github.ffenuss.modkit.space.DisplayContract
import io.github.ffenuss.modkit.space.OwnedSession
import io.github.ffenuss.modkit.space.Variant
import java.security.MessageDigest
import kotlinx.coroutines.*

@Suppress("DEPRECATION")
private fun certificate(context: Context, prepared: OwnedSession.Prepared): String {
    val reader = requireNotNull(prepared.choice)
    OwnedSession.prepare(context, reader, prepared)
    val modern = Build.VERSION.SDK_INT >= 28
    val pkg = context.packageManager.getPackageInfo(reader.pkg,
        if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
    val signer = requireNotNull((if (modern) pkg.signingInfo?.apkContentsSigners else pkg.signatures)?.singleOrNull())
    return MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
}

private data class Preview(val file: Variant, val cert: String, val destination: String)

@Composable
internal fun VariantTransfer(prepared: OwnedSession.Prepared, enabled: Boolean, name: String, saved: String?,
                            lock: (Boolean) -> Unit, reload: (Map<String,String>, String, Variant) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = requireNotNull(prepared.choice)
    val store = variants(app)
    val hash = prepared.profile.sha256
    val version = prepared.profile.source.versionCode
    var preview by remember(hash) { mutableStateOf<Preview?>(null) }
    var notice by remember { mutableStateOf("") }
    var outgoing by remember { mutableStateOf<Pair<String,String>?>(null) }

    fun task(block: suspend () -> Unit) {
        lock(true)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                BetaError.DOCUMENT.record(context)
                notice = "Операция отклонена. Проверьте доступ к документу и совместимость APK."
            } finally { lock(false) }
        }
    }
    fun document(uri: Uri): Uri {
        require(uri.scheme == "content" && android.provider.DocumentsContract.isDocumentUri(context, uri))
        return uri
    }
    val create = rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri ->
        val selection = outgoing
        outgoing = null
        if (uri == null || selection == null) { lock(false); return@rememberLauncherForActivityResult }
        task {
            withContext(Dispatchers.IO) {
                val (label, raw) = selection
                check(store.list(context)[label] == raw)
                val settings = Variant.parse(app, label, raw)
                val data = settings.export(certificate(context, prepared), hash, version)
                requireNotNull(context.contentResolver.openOutputStream(document(uri), "wt")).use { it.write(data) }
            }
            notice = "Экспорт завершён"
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri == null) { lock(false); return@rememberLauncherForActivityResult }
        task {
            val result = withContext(Dispatchers.IO) {
                val cert = certificate(context, prepared)
                requireNotNull(context.contentResolver.openInputStream(document(uri))).use {
                    runCatching { Variant.read(app, it, cert, hash, version) }
                } to cert
            }
            val file = result.first.getOrElse {
                BetaError.FORMAT.record(context)
                notice = (it as? IllegalArgumentException)?.message ?: "Не удалось прочитать файл"
                return@task
            }
            val all = withContext(Dispatchers.IO) { store.list(context) }
            if (all.size >= 8) { notice = "Нет свободного места для варианта"; return@task }
            val dest = if (file.name !in all) file.name else (1..8).map { "Вариант $it" }.first { it !in all }
            preview = Preview(file, result.second, dest)
        }
    }
    fun pick(action: () -> Unit) {
        lock(true)
        try { action() } catch (_: Exception) {
            lock(false)
            outgoing = null
            BetaError.PICKER.record(context)
            notice = "Системный выбор файла недоступен"
        }
    }
    TextButton(contentPadding = PaddingValues(2.dp), enabled = enabled, onClick = { pick { open.launch(arrayOf("text/plain")) } }) { Text("Импорт") }
    if (saved != null) TextButton(contentPadding = PaddingValues(2.dp), enabled = enabled, onClick = {
        outgoing = name to saved
        pick { create.launch(if (app == DisplayContract.READER) "ModKitReader.txt" else "ModKitGame.txt") }
    }) { Text("Экспорт") }
    preview?.let { p ->
        val description = p.file.reader?.let { "${if (it.theme == "night") "Ночь" else "Сепия"} · ${it.textSp} sp" } ?: "28 sp"
        val suffix = if (p.destination == p.file.name) "" else " Имя занято. Создать копию «${p.destination}»."
        AlertDialog(onDismissRequest = { preview = null }, title = { Text("Импорт · ${if (app == DisplayContract.GAME) "Testgame" else "Reader"} · версия $version") },
            text = { Text("«${p.file.name}» · $description.$suffix Без запуска.") },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Отмена") } },
            confirmButton = { TextButton(onClick = {
                preview = null
                task {
                    val all = withContext(Dispatchers.IO) {
                        check(certificate(context, prepared) == p.cert)
                        store.save(context, p.destination, p.file.renamed(p.destination), null)
                        store.list(context)
                    }
                    reload(all, p.destination, p.file)
                }
            }) { Text("Сохранить копию") } })
    }
    if (notice.isNotEmpty()) AlertDialog(onDismissRequest = { notice = "" }, text = { Text(notice) },
        confirmButton = { TextButton(onClick = { notice = "" }) { Text("Закрыть") } })
}
