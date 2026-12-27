package io.github.ffenuss.modkit.space

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import io.github.ffenuss.modkit.analysis.ArtifactIndex
import io.github.ffenuss.modkit.analysis.ArtifactIdentity
import io.github.ffenuss.modkit.patch.AutoModRecipe
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Read-only single APK or installed set analysis. No installer plan, commands or executable bytes. */
data class DeveloperSource(val packageName: String, val versionCode: Long, val versionName: String)

data class DeveloperProfile(
    val source: DeveloperSource,
    val sha256: String,
    val engines: List<String>,
    val abis: List<String>,
    val methods: Int,
    val candidates: Int,
    val hints: List<String>,
    val partial: Boolean,
    val apkCount: Int = 1,
) {
    init {
        require(source.packageName.matches(Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")))
        require(source.versionCode >= 0 && sha256.matches(Regex("[a-f0-9]{64}")))
        require(apkCount > 0)
        require(methods >= 0 && candidates >= hints.size)
    }

    /** This identifies the source only. It never grants permission to run a modification. */
    fun matches(packageName: String, versionCode: Long, digest: String): Boolean =
        source.packageName == packageName && source.versionCode == versionCode && sha256 == digest

    companion object {
        fun create(source: DeveloperSource, index: ArtifactIndex, methods: Int,
                   recipes: List<AutoModRecipe>, incomplete: Boolean): DeveloperProfile {
            require(index.sources.map { it.displayName }.distinct().size == index.sources.size)
            require(ArtifactIdentity.combine(index.sources) == index.artifactSha256)
            return DeveloperProfile(source, index.artifactSha256,
                index.runtimeProfiles.take(32).map { "${it.title} (${it.status})" },
                index.detectedAbis.sorted().take(32), methods, recipes.size,
                recipes.asSequence().map {
                    val status = if (it.selectable) "требует проверки" else "недоступно"
                    "${it.category} · ${it.targetLabel.take(96)} · $status"
                }.distinct().take(24).toList(),
                incomplete || index.truncated || index.warnings.isNotEmpty(), index.sources.size)
        }
    }
}

object DeveloperProfiles {
    private const val SCHEMA = "modkit.analysis.v1"
    private const val MAX_BYTES = 128 * 1024
    private fun directory(context: Context) = File(context.noBackupFilesDir, "analysis-profiles")

    @Suppress("DEPRECATION")
    fun inspect(context: Context, apk: File): DeveloperSource? {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return null
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return DeveloperSource(info.packageName, code, info.versionName.orEmpty().take(120))
    }

    @Synchronized fun save(context: Context, profile: DeveloperProfile) {
        val dir = directory(context)
        check(dir.isDirectory || dir.mkdirs())
        val bytes = JSONObject().apply {
            put("schema", SCHEMA)
            put("package", profile.source.packageName)
            put("versionCode", profile.source.versionCode)
            put("versionName", profile.source.versionName)
            put("sha256", profile.sha256)
            put("engines", JSONArray(profile.engines))
            put("abis", JSONArray(profile.abis))
            put("apkCount", profile.apkCount)
            put("methods", profile.methods)
            put("candidates", profile.candidates)
            put("hints", JSONArray(profile.hints))
            put("partial", profile.partial)
        }.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        val file = AtomicFile(File(dir, profile.sha256 + ".json"))
        val output = file.startWrite()
        try {
            output.write(bytes)
            file.finishWrite(output)
        } catch (failure: Throwable) {
            file.failWrite(output)
            throw failure
        }
    }

    @Synchronized fun read(context: Context, hash: String): DeveloperProfile? {
        if (!hash.matches(Regex("[0-9a-f]{64}"))) return null
        val file = File(directory(context), "$hash.json")
        if (file.length() !in 1L..MAX_BYTES.toLong()) return null
        return runCatching {
            val obj = JSONObject(String(AtomicFile(file).readFully(), Charsets.UTF_8))
            require(obj.getString("schema") == SCHEMA && obj.getString("sha256") == hash)
            fun list(key: String, max: Int): List<String> {
                val array = obj.getJSONArray(key)
                require(array.length() <= max)
                return List(array.length()) { array.getString(it).take(256) }
            }
            DeveloperProfile(DeveloperSource(obj.getString("package"), obj.getLong("versionCode"),
                obj.getString("versionName").take(120)), hash, list("engines", 32), list("abis", 32),
                obj.getInt("methods"), obj.getInt("candidates"), list("hints", 24), obj.getBoolean("partial"),
                if (obj.has("apkCount")) obj.getInt("apkCount") else 1)
        }.getOrNull()
    }

    @Synchronized fun recent(context: Context): List<DeveloperProfile> =
        directory(context).listFiles().orEmpty().filter { it.extension == "json" }
            .sortedByDescending { it.lastModified() }.asSequence()
            .mapNotNull { read(context, it.nameWithoutExtension) }.take(50).toList()
}
