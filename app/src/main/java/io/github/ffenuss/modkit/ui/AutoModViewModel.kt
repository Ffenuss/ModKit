package io.github.ffenuss.modkit.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import io.github.ffenuss.modkit.analysis.*
import io.github.ffenuss.modkit.build.BuildArtifactExporter
import io.github.ffenuss.modkit.domain.EngineProgress
import io.github.ffenuss.modkit.patch.*
import io.github.ffenuss.modkit.runtime.*
import io.github.ffenuss.modkit.data.InstalledAppRepository
import io.github.ffenuss.modkit.space.OriginalInstalledPackageLauncher
import io.github.ffenuss.modkit.space.DeveloperSource
import io.github.ffenuss.modkit.space.DeveloperProfile
import io.github.ffenuss.modkit.space.DeveloperProfiles
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AutoModUiState(
    val busy: Boolean = true,
    val operation: String = "Подготовка анализа",
    val progress: EngineProgress? = null,
    val recipes: List<AutoModRecipe> = emptyList(),
    val selected: Set<String> = emptySet(),
    val error: String? = null,
    val notice: String? = null,
    val methodsExamined: Int = 0,
    val built: AutoModBuildRecord? = null,
    val showingResult: Boolean = false,
    val needsInstallPermission: Boolean = false,
    val installSession: Int? = null,
)

/** Operation lifetime belongs to the Activity ViewModel, not a scrolling/recomposed card. */
class AutoModViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(AutoModUiState())
    val state = mutable.asStateFlow()
    private var signal = AtomicCancellationSignal()
    private var job: Job? = null
    private var key: String? = null
    private lateinit var target: AnalysisTargetDescriptor
    private lateinit var analysis: FastAnalysisResult
    private var preparation: PatchPreparationPlan? = null
    private val sink = ProgressSink { update -> mutable.update { it.copy(progress = update) } }

    fun initialize(target: AnalysisTargetDescriptor, result: FastAnalysisResult) {
        // The same bytes can be opened as an installed original or an imported
        // file. Only the latter may retain build and installer actions.
        if (key == result.index.artifactSha256 && this.target == target) return
        signal.cancel()
        job?.cancel()
        this.target = target
        analysis = result
        preparation = null
        key = result.index.artifactSha256
        mutable.value = AutoModUiState()
        discover()
    }

    fun discover() = operate("Проверяем доступные изменения") {
        val installedTarget = target as? AnalysisTargetDescriptor.InstalledPackage
        // Never restore a previously repacked APK as the result of an
        // installed-original analysis. The original has a different signer.
        val restored = if (installedTarget == null) withContext(Dispatchers.IO) {
            AutoModBuildRecord.load(context, analysis.index.artifactSha256)
        } else null
        val installedGame = installedTarget?.let { installed ->
            withContext(Dispatchers.IO) {
                InstalledAppRepository(context).find(installed.packageName)?.takeIf { it.isGame }
            }
        }
        val hasGameCategory = installedGame != null
        var imported: DeveloperSource? = null
        val dex = DexAutoModCoordinator.scan(context, target, analysis, signal, sink) { file ->
            imported = runCatching { DeveloperProfiles.inspect(context, file) }.getOrNull()
        }
        val native = if (analysis.il2cppFastDump != null || analysis.il2cppBinaryBinding != null) {
            val prepared = AutoModPreparationCoordinator.prepare(context, target, analysis, signal, sink)
            analysis = prepared.analysisResult
            preparation = prepared.plan
            withContext(Dispatchers.IO) {
                NativeRecipeCatalog.create(analysis, prepared.plan, File(context.filesDir, "analysis-results"), signal)
            }
        } else {
            preparation = PatchPreparationPlan(analysis.index.artifactSha256, false,
                System.currentTimeMillis(), emptyList(), emptyList())
            emptyList()
        }
        val preferences = context.getSharedPreferences("automod-selection", 0)
        val found = (DexRecipeCatalog.create(dex) + native).map { recipe ->
            preferences.getString(analysis.index.artifactSha256 + ":value:" + recipe.id, null)
                ?.let(recipe::withScalarValue) ?: recipe
        }
        // MT Manager and other APK editors may contain getHealth() but
        // have no verified player-health mechanic. Even games only get
        // read-only candidate hints in the preserve-original mode.
        val recipes = if (installedTarget == null) found else
            InstalledOriginalRecipePolicy.researchOnly(found, hasGameCategory)
        val profileMessage = if (installedTarget == null || installedGame != null) {
            val source = installedGame?.let {
                DeveloperSource(it.packageName, it.versionCode, it.versionName.orEmpty().take(120))
            } ?: imported
            if (source == null) "Для профиля нужен отдельный APK с читаемым манифестом."
            else withContext(Dispatchers.IO) {
                try {
                    if (signal.isCancelled()) throw AnalysisCancelledException()
                    if (installedTarget != null) {
                        val fresh = TargetShaVerifier.verify(context, installedTarget,
                            analysis.index.artifactSha256, signal, sink)
                        check(fresh.matches && fresh.sources.size == analysis.index.sources.size) {
                            "Игра изменилась во время анализа. Запустите проверку заново."
                        }
                    }
                    val profile = DeveloperProfile.create(source, analysis.index, dex.methodsExamined, recipes,
                        dex.warnings.isNotEmpty() || analysis.engineWarnings.isNotEmpty())
                    if (signal.isCancelled()) throw AnalysisCancelledException()
                    DeveloperProfiles.save(context, profile)
                    "Профиль анализа в Space · ${source.packageName} · кандидатов: ${profile.candidates}. Моды не активированы."
                } catch (cancelled: AnalysisCancelledException) {
                    throw cancelled
                } catch (failure: Exception) {
                    "Профиль не сохранён. " + (failure.message ?: "Проверьте свободное место.")
                }
            }
        } else null
        val saved = if (installedTarget == null)
            preferences.getStringSet(analysis.index.artifactSha256, emptySet()).orEmpty()
        else emptySet()
        mutable.update { it.copy(recipes = recipes, methodsExamined = dex.methodsExamined,
            selected = saved.intersect(recipes.filter { r -> r.selectable }.map { r -> r.id }.toSet()),
            built = restored, showingResult = restored != null,
            notice = if (installedTarget != null) {
                if (hasGameCategory)
                    "Исходная игра не меняется. " + profileMessage.orEmpty()
                else
                    "Android не подтверждает категорию «игра». Совпадения getHealth/health в утилитах не доказывают игровое здоровье и не выдаются как моды."
            } else listOfNotNull(profileMessage, (dex.warnings + analysis.engineWarnings).firstOrNull()).joinToString(" ")) }
    }

    fun toggle(id: String) {
        if (state.value.busy || state.value.recipes.none { it.id == id && it.selectable }) return
        mutable.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }
        context.getSharedPreferences("automod-selection", 0).edit()
            .putStringSet(analysis.index.artifactSha256, state.value.selected).apply()
    }

    fun setScalarValue(id: String, value: String) {
        if (state.value.busy) return
        mutable.update { it.copy(recipes = it.recipes.map { r -> if (r.id == id) r.withScalarValue(value) else r }) }
        context.getSharedPreferences("automod-selection", 0).edit()
            .putString(analysis.index.artifactSha256 + ":value:" + id, value).apply()
    }

    fun build() = operate("Создаём мод") {
        check(target !is AnalysisTargetDescriptor.InstalledPackage) {
            "Для установленной игры сборка и переподпись APK отключены. Используйте «Запустить оригинал»."
        }
        val selected = state.value.recipes.filter { it.id in state.value.selected }
        val built = AutoModBuildCoordinator.build(context, target, analysis, requireNotNull(preparation), selected, signal, sink) {
            mutable.update { current -> current.copy(recipes = current.recipes.map {
                if (it.id in current.selected) it.copy(verification = it.verification.copy(staticVerified = true)) else it
            }) }
        }
        val plan = withContext(Dispatchers.IO) { RepackedRuntimeInstallPlanner.plan(built, signal) }
        require(plan.ready) { plan.blockers.joinToString("; ") }
        val record = AutoModBuildRecord(plan, built.builtAtEpochMs,
            selected.map { it.title + " · " + it.targetLabel }, built.reportFile.absolutePath)
        withContext(Dispatchers.IO) { record.save(context) }
        mutable.update { current -> current.copy(built = record, showingResult = true, installSession = null, notice = null,
            recipes = current.recipes.map { recipe ->
                if (recipe.id in current.selected) recipe.copy(verification = recipe.verification.copy(apkBuilt = true)) else recipe
            }) }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val saved = withContext(Dispatchers.IO) { BuildArtifactExporter.saveApkFilesToDownloads(context, plan, record.builtAt) }
                mutable.update { it.copy(notice = "APK сохранены: ${saved.destinationDirectory}") }
            } catch (failure: Exception) {
                mutable.update { it.copy(notice = "Сборка сохранена в ModKit. Экспорт в Загрузки не выполнен: ${failure.message}") }
            }
        }
    }

    fun install() = operate("Готовим установку") {
        check(target !is AnalysisTargetDescriptor.InstalledPackage) {
            "Установка переподписанной версии поверх оригинала запрещена. Удалять игру не нужно."
        }
        mutable.update { it.copy(needsInstallPermission = false) }
        val record = requireNotNull(state.value.built)
        val readiness = withContext(Dispatchers.IO) { AndroidRepackedRuntimeInstaller.inspectReadiness(context, record.plan) }
        when (readiness.state) {
            RepackedRuntimeInstallReadinessState.UNKNOWN_SOURCES_PERMISSION_REQUIRED ->
                mutable.update { it.copy(needsInstallPermission = true, notice = "Разрешите установку из ModKit. После возврата установка продолжится.") }
            RepackedRuntimeInstallReadinessState.INSTALLED_SIGNATURE_CONFLICT ->
                mutable.update { it.copy(error = "Не удаляйте оригинальную игру. Android отклонил переподписанный APK, " +
                    "потому что он имеет другую подпись. Вернитесь к анализу установленного приложения " +
                    "и используйте «Запустить оригинальное приложение». Изменение сторонней игры " +
                    "без root или настоящей виртуализации здесь пока не реализовано.") }
            else -> {
                val submitted = withContext(Dispatchers.IO) {
                    AndroidRepackedRuntimeInstaller.submit(context, record.plan, signal) { copied, total, name ->
                        mutable.update { it.copy(operation = "Передаём APK Android · ${copied / 1048576} / ${total / 1048576} МБ", notice = name) }
                    }
                }
                mutable.update { it.copy(installSession = submitted.sessionId, notice = "Комплект APK передан Android. Ожидаем подтверждение.") }
            }
        }
    }

    /** Launch the verified *original*, not a ModKit-signed replacement. */
    fun launchOriginal() = operate("Проверяем оригинальную игру") {
        val installed = target as? AnalysisTargetDescriptor.InstalledPackage
            ?: error("Для этого файла нет установленного оригинала.")
        OriginalInstalledPackageLauncher.launch(
            context,
            installed.packageName,
            analysis.index.artifactSha256,
            signal,
        )
        mutable.update { it.copy(
            notice = "Оригинальное приложение запущено без удаления, установки или изменения APK. Это не виртуальный Space и не активированный мод.",
        ) }
    }

    fun permissionReturned() {
        if (context.packageManager.canRequestPackageInstalls()) install()
        else mutable.update { it.copy(needsInstallPermission = false, notice = "Разрешение не выдано. Можно повторить установку.") }
    }
    fun permissionLaunched() { mutable.update { it.copy(needsInstallPermission = false) } }

    fun save(tree: Uri? = null) = operate("Сохраняем APK") {
        val record = requireNotNull(state.value.built)
        val saved = withContext(Dispatchers.IO) {
            if (tree != null) BuildArtifactExporter.writeApkFilesToTree(context, record.plan, record.builtAt, tree)
            else if (Build.VERSION.SDK_INT >= 29) {
                BuildArtifactExporter.saveApkFilesToDownloads(context, record.plan, record.builtAt)
            } else error("Для Android 8/9 выберите папку сохранения.")
        }
        mutable.update { it.copy(notice = "Сохранено APK: ${saved.files.size} · ${saved.destinationDirectory}") }
    }

    fun exportDiagnostics() = operate("Подготавливаем диагностику") {
        val recipes = state.value.recipes
        val report = withContext(Dispatchers.IO) {
            PatchLabDiagnosticReportWriter.write(File(context.filesDir, "expert-lab-export"), target.label,
                analysis, preparation, recipes,
                File(context.filesDir, "analysis-results"), signal)
        }
        PatchLabDiagnosticReportExporter.share(context, report)
        mutable.update { it.copy(notice = "Отчёт содержит доступные рецепты и точные причины блокировки.") }
    }

    fun recordObservation(observation: String) = operate("Сохраняем результат проверки") {
        val record = requireNotNull(state.value.built).copy(userObservation = observation)
        withContext(Dispatchers.IO) { record.save(context) }
        // A user report stays a user report; it never sets runtimeConfirmed=true.
        mutable.update { it.copy(built = record, notice = "Ваш результат проверки сохранён.") }
    }

    fun chooseAgain() { if (!state.value.busy) mutable.update { it.copy(showingResult = false) } }
    fun showPreviousResult() { if (state.value.built != null) mutable.update { it.copy(showingResult = true) } }
    fun cancel() { signal.cancel(); mutable.update { it.copy(operation = "Отмена…") } }
    fun showError(message: String) { mutable.update { it.copy(error = message) } }

    private fun operate(label: String, block: suspend () -> Unit) {
        if (job?.isActive == true) return
        signal = AtomicCancellationSignal()
        val operationSignal = signal
        job = scope.launch {
            mutable.update { it.copy(busy = true, operation = label, error = null, progress = null) }
            try { block() }
            catch (_: AnalysisCancelledException) { mutable.update { it.copy(notice = "Операция отменена. Предыдущая сборка сохранена.") } }
            catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { mutable.update { it.copy(error = failure.message ?: failure.javaClass.simpleName) } }
            finally {
                if (operationSignal === signal) mutable.update { it.copy(busy = false, progress = null) }
            }
        }
    }
    override fun onCleared() { signal.cancel(); scope.cancel() }
}
