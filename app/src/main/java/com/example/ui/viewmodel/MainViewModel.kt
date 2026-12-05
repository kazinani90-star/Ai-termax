package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectRepository
import com.example.data.local.RunnerSettings
import com.example.data.local.SettingsDataStore
import com.example.domain.ai.AiRunnerRepository
import com.example.domain.files.ProjectFileManager
import com.example.domain.files.ProjectScanner
import com.example.domain.files.SecurityScanner
import com.example.domain.model.AiErrorFix
import com.example.domain.model.SecurityReport
import com.example.domain.model.SecurityRiskLevel
import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalLineKind
import com.example.domain.model.UploadProgress
import com.example.domain.model.WorkflowStage
import com.example.termux.TermuxCommandRunner
import com.example.termux.TermuxDiagnostics
import com.example.termux.TermuxDispatchResult
import com.example.termux.TermuxExecutionBus
import com.example.termux.TermuxResultEvent
import com.example.termux.TermuxStatusChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "MainViewModel"

data class PendingExecutionApproval(
    val project: ProjectEntity,
    val title: String,
    val commands: List<String>,
    val securityReport: SecurityReport,
    val isFixAndRetry: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val db = AppDatabase.getInstance(context)
    private val repository = ProjectRepository(db.projectDao(), db.executionHistoryDao())
    private val settingsStore = SettingsDataStore(context)
    private val fileManager = ProjectFileManager(context)
    private val projectScanner = ProjectScanner()
    private val securityScanner = SecurityScanner()
    private val aiRepository = AiRunnerRepository()
    private val termuxRunner = TermuxCommandRunner(context)

    private val lineIdGen = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val projects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<ExecutionHistoryEntity>> = repository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<RunnerSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RunnerSettings())

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProject: StateFlow<ProjectEntity?> = combine(projects, _activeProjectId) { list, id ->
        if (id != null) list.find { it.id == id } ?: list.firstOrNull()
        else list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _termuxDiagnostics = MutableStateFlow(TermuxStatusChecker.check(context))
    val termuxDiagnostics: StateFlow<TermuxDiagnostics> = _termuxDiagnostics.asStateFlow()

    private val _uploadProgress = MutableStateFlow<UploadProgress?>(null)
    val uploadProgress: StateFlow<UploadProgress?> = _uploadProgress.asStateFlow()

    private val _workflowStage = MutableStateFlow<WorkflowStage?>(null)
    val workflowStage: StateFlow<WorkflowStage?> = _workflowStage.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _analysisError = MutableStateFlow<String?>(null)
    val analysisError: StateFlow<String?> = _analysisError.asStateFlow()

    private val _terminalLines = MutableStateFlow<List<TerminalLine>>(
        listOf(
            TerminalLine(
                id = 0L,
                timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                text = "AI Auto File Runner ready. Upload a ZIP, script, or folder to begin.",
                kind = TerminalLineKind.INFO
            )
        )
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _commandHistory = MutableStateFlow<List<String>>(emptyList())
    val commandHistory: StateFlow<List<String>> = _commandHistory.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingExecutionApproval?>(null)
    val pendingApproval: StateFlow<PendingExecutionApproval?> = _pendingApproval.asStateFlow()

    private val _isDiagnosingError = MutableStateFlow(false)
    val isDiagnosingError: StateFlow<Boolean> = _isDiagnosingError.asStateFlow()

    private val _latestErrorFix = MutableStateFlow<AiErrorFix?>(null)
    val latestErrorFix: StateFlow<AiErrorFix?> = _latestErrorFix.asStateFlow()

    private val _errorDiagnosisMessage = MutableStateFlow<String?>(null)
    val errorDiagnosisMessage: StateFlow<String?> = _errorDiagnosisMessage.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private var lastFailedCommand: String = ""
    private var lastFailedOutput: String = ""
    private var lastFailedExitCode: Int? = null
    private var lastFailedHistoryId: Long? = null

    init {
        viewModelScope.launch {
            TermuxExecutionBus.results.collect { event ->
                handleTermuxResult(event)
            }
        }
    }

    fun refreshTermuxStatus() {
        _termuxDiagnostics.value = TermuxStatusChecker.check(context)
    }

    fun selectProject(projectId: String) {
        _activeProjectId.value = projectId
        _analysisError.value = null
        _latestErrorFix.value = null
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun importFiles(uris: List<Uri>, onImported: () -> Unit = {}) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _analysisError.value = null
            _workflowStage.value = WorkflowStage.UPLOAD_FILE
            appendTerminal("Starting file import (${uris.size} item(s))...", TerminalLineKind.INFO)
            try {
                val result = fileManager.importFiles(uris) { prog ->
                    _uploadProgress.value = prog
                    _workflowStage.value = WorkflowStage.EXTRACT_FILE
                }
                finalizeImportedProject(result)
                onImported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "File import failed", e)
                _uploadProgress.value = null
                _bannerMessage.value = "Upload failed: ${e.localizedMessage ?: "Unknown error"}"
                appendTerminal("Upload error: ${e.localizedMessage ?: e.javaClass.simpleName}", TerminalLineKind.ERROR)
            }
        }
    }

    fun importFolder(treeUri: Uri, onImported: () -> Unit = {}) {
        viewModelScope.launch {
            _analysisError.value = null
            _workflowStage.value = WorkflowStage.UPLOAD_FILE
            appendTerminal("Importing selected project folder...", TerminalLineKind.INFO)
            try {
                val result = fileManager.importFolderTree(treeUri) { prog ->
                    _uploadProgress.value = prog
                    _workflowStage.value = WorkflowStage.EXTRACT_FILE
                }
                finalizeImportedProject(result)
                onImported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Folder import failed", e)
                _uploadProgress.value = null
                _bannerMessage.value = "Folder import failed: ${e.localizedMessage ?: "Unknown error"}"
                appendTerminal("Folder import error: ${e.localizedMessage ?: e.javaClass.simpleName}", TerminalLineKind.ERROR)
            }
        }
    }

    private suspend fun finalizeImportedProject(result: com.example.domain.files.ImportedProjectResult) {
        _uploadProgress.value = null
        val rootDir = File(result.localPath)
        val secReport = securityScanner.scanDirectory(rootDir)

        val now = System.currentTimeMillis()
        val initialEntity = ProjectEntity(
            id = result.projectId,
            name = result.projectName,
            slug = result.slug,
            localPath = result.localPath,
            sharedMirrorPath = result.sharedMirrorPath,
            termuxTargetDir = result.termuxTargetDir,
            sizeBytes = result.totalSizeBytes,
            fileCount = result.fileNodes.count { !it.isDirectory },
            sourceKind = result.sourceKind,
            projectType = "Scanning...",
            mainFile = "",
            installStatus = if (secReport.riskLevel == SecurityRiskLevel.HIGH_RISK) "SECURITY_WARNING" else "NOT_ANALYZED",
            lastExecutionStatus = "NEVER_RUN",
            lastExitCode = null,
            setupCommandsJson = "[]",
            runCommand = "",
            detectedDependenciesJson = "[]",
            missingDependenciesJson = "[]",
            securityRiskLevel = secReport.riskLevel.name,
            securityReportJson = ProjectRepository.securityReportToJson(secReport),
            aiSummary = "",
            executionPlanJson = "[]",
            fileTreeJson = ProjectRepository.fileTreeToJson(result.fileNodes),
            createdAt = now,
            updatedAt = now
        )
        repository.saveProject(initialEntity)
        _activeProjectId.value = initialEntity.id

        appendTerminal(
            "Extracted '${result.projectName}' (${initialEntity.fileCount} files). Security scan: ${secReport.riskLevel.name}.",
            when (secReport.riskLevel) {
                SecurityRiskLevel.SAFE -> TerminalLineKind.SUCCESS
                SecurityRiskLevel.CAUTION -> TerminalLineKind.WARNING
                SecurityRiskLevel.HIGH_RISK -> TerminalLineKind.ERROR
            }
        )

        if (settings.value.autoAnalyzeOnUpload) {
            analyzeProject(initialEntity.id)
        }
    }

    fun analyzeProject(projectId: String) {
        viewModelScope.launch {
            val project = repository.getProject(projectId) ?: return@launch
            _activeProjectId.value = projectId
            _isAnalyzing.value = true
            _analysisError.value = null
            _workflowStage.value = WorkflowStage.ANALYZE_PROJECT
            appendTerminal("AI Analyzer scanning '${project.name}'...", TerminalLineKind.INFO)

            try {
                val rootDir = File(project.localPath)
                val fileNodes = ProjectRepository.jsonToFileTree(project.fileTreeJson)
                val scanResult = projectScanner.scanProject(project.name, rootDir, fileNodes)
                val secReport = securityScanner.scanDirectory(rootDir)

                _workflowStage.value = WorkflowStage.GENERATE_COMMANDS
                val analysis = aiRepository.analyzeProject(scanResult)

                _workflowStage.value = WorkflowStage.CHECK_DEPENDENCIES
                val updated = project.copy(
                    projectType = analysis.projectType,
                    mainFile = analysis.mainExecutionFile,
                    installStatus = when {
                        secReport.riskLevel == SecurityRiskLevel.HIGH_RISK -> "SECURITY_WARNING"
                        analysis.setupCommands.isNotEmpty() -> "DEPS_PENDING"
                        else -> "READY"
                    },
                    setupCommandsJson = ProjectRepository.stringListToJson(analysis.setupCommands),
                    runCommand = analysis.runCommand,
                    detectedDependenciesJson = ProjectRepository.stringListToJson(analysis.detectedLibraries),
                    missingDependenciesJson = ProjectRepository.stringListToJson(analysis.missingDependencies),
                    securityRiskLevel = secReport.riskLevel.name,
                    securityReportJson = ProjectRepository.securityReportToJson(secReport),
                    aiSummary = analysis.summary,
                    executionPlanJson = ProjectRepository.stringListToJson(analysis.executionPlanSteps),
                    updatedAt = System.currentTimeMillis()
                )
                repository.saveProject(updated)
                appendTerminal(
                    "AI detected ${analysis.projectType} project. Main file: ${analysis.mainExecutionFile}. Run: ${analysis.runCommand}",
                    TerminalLineKind.SUCCESS
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                val msg = e.localizedMessage ?: "AI analysis failed."
                _analysisError.value = msg
                appendTerminal("AI Analyzer error: $msg", TerminalLineKind.ERROR)
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    fun updateProjectCommands(projectId: String, setupCommands: List<String>, runCommand: String) {
        viewModelScope.launch {
            val project = repository.getProject(projectId) ?: return@launch
            val updated = project.copy(
                setupCommandsJson = ProjectRepository.stringListToJson(setupCommands.filter { it.isNotBlank() }),
                runCommand = runCommand.trim(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveProject(updated)
            _bannerMessage.value = "Saved project command configuration."
        }
    }

    fun requestRunProject(project: ProjectEntity, includeSetup: Boolean = true) {
        _activeProjectId.value = project.id
        _latestErrorFix.value = null
        _errorDiagnosisMessage.value = null
        refreshTermuxStatus()

        val setupCmds = if (includeSetup) ProjectRepository.jsonToStringList(project.setupCommandsJson) else emptyList()
        val runCmd = project.runCommand.trim()
        val commands = (setupCmds + listOfNotNull(runCmd.takeIf { it.isNotBlank() }))

        if (commands.isEmpty()) {
            _bannerMessage.value = "No execution command configured yet. Run AI Project Analyzer first."
            return
        }

        val secReport = ProjectRepository.jsonToSecurityReport(project.securityReportJson)
        val blockedFinding = commands.firstNotNullOfOrNull { securityScanner.inspectCommandBeforeRun(it) }
        if (blockedFinding != null) {
            appendTerminal("SECURITY BLOCKED: ${blockedFinding.ruleTitle} -> ${blockedFinding.matchedSnippet}", TerminalLineKind.ERROR)
            _bannerMessage.value = "Blocked unsafe command: ${blockedFinding.ruleTitle}"
            return
        }

        if (settings.value.strictSecurityGuard && secReport.riskLevel == SecurityRiskLevel.HIGH_RISK) {
            appendTerminal("Execution gated: High-risk patterns found in project files. Review security report first.", TerminalLineKind.WARNING)
        }

        _workflowStage.value = WorkflowStage.USER_APPROVAL
        _pendingApproval.value = PendingExecutionApproval(
            project = project,
            title = if (includeSetup && setupCmds.isNotEmpty()) "Approve Setup & Execution" else "Approve Project Execution",
            commands = commands,
            securityReport = secReport,
            isFixAndRetry = false
        )
    }

    fun dismissApproval() {
        _pendingApproval.value = null
    }

    fun confirmAndExecuteApproval() {
        val approval = _pendingApproval.value ?: return
        _pendingApproval.value = null
        executeCommandsInTermux(
            project = approval.project,
            commands = approval.commands,
            isFixAndRetry = approval.isFixAndRetry
        )
    }

    private fun executeCommandsInTermux(
        project: ProjectEntity,
        commands: List<String>,
        isFixAndRetry: Boolean
    ) {
        viewModelScope.launch {
            refreshTermuxStatus()
            val currentSettings = settings.value
            val joinedCommand = commands.joinToString(" && ")
            _commandHistory.value = (listOf(joinedCommand) + _commandHistory.value).distinct().take(15)

            _workflowStage.value = WorkflowStage.EXECUTE_TERMUX
            _isRunning.value = true
            _latestErrorFix.value = null
            _errorDiagnosisMessage.value = null

            val startedAt = System.currentTimeMillis()
            val historyId = repository.insertExecution(
                ExecutionHistoryEntity(
                    projectId = project.id,
                    projectName = project.name,
                    commandExecuted = joinedCommand,
                    mode = if (currentSettings.backgroundExecution) "BACKGROUND" else "INTERACTIVE_TERMUX",
                    status = "RUNNING",
                    exitCode = null,
                    stdoutText = "",
                    stderrText = "",
                    aiDiagnosisJson = null,
                    startedAt = startedAt,
                    finishedAt = null
                )
            )
            lastFailedHistoryId = historyId

            repository.saveProject(
                project.copy(
                    lastExecutionStatus = "RUNNING",
                    updatedAt = startedAt
                )
            )

            appendTerminal("$ cd ${project.termuxTargetDir}", TerminalLineKind.COMMAND)
            commands.forEach { cmd ->
                appendTerminal("$ $cmd", TerminalLineKind.COMMAND)
            }

            val bashScript = termuxRunner.buildProjectCommandScript(
                project = project,
                commands = commands,
                timeoutSeconds = currentSettings.timeoutSeconds,
                autoStageFromShared = currentSettings.autoStageInTermux
            )

            when (val dispatch = termuxRunner.dispatchCommand(
                executionId = historyId,
                projectId = project.id,
                bashScript = bashScript,
                backgroundMode = currentSettings.backgroundExecution
            )) {
                is TermuxDispatchResult.Dispatched -> {
                    _workflowStage.value = WorkflowStage.LIVE_OUTPUT
                    if (currentSettings.backgroundExecution) {
                        appendTerminal(
                            "Dispatched to Termux RunCommandService (timeout ${currentSettings.timeoutSeconds}s). Waiting for output...",
                            TerminalLineKind.INFO
                        )
                    } else {
                        appendTerminal(
                            "Opened live Termux session for '${project.name}'. Output will appear in Termux and report back on exit.",
                            TerminalLineKind.INFO
                        )
                    }
                    if (isFixAndRetry) {
                        appendTerminal("Applying approved fix before retry...", TerminalLineKind.WARNING)
                    }
                }

                is TermuxDispatchResult.Failed -> {
                    _isRunning.value = false
                    _workflowStage.value = WorkflowStage.ERROR_DIAGNOSIS
                    appendTerminal(dispatch.reason, TerminalLineKind.ERROR)
                    val entry = repository.getExecution(historyId)
                    if (entry != null) {
                        repository.updateExecution(
                            entry.copy(
                                status = "FAILED",
                                exitCode = -1,
                                stderrText = dispatch.reason,
                                finishedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    repository.saveProject(
                        project.copy(
                            lastExecutionStatus = "FAILED",
                            lastExitCode = -1,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    _bannerMessage.value = dispatch.reason
                }
            }
        }
    }

    private suspend fun handleTermuxResult(event: TermuxResultEvent) {
        _isRunning.value = false
        val now = System.currentTimeMillis()
        val combinedErr = buildString {
            if (event.errorMessage.isNotBlank()) appendLine(event.errorMessage)
            if (event.stderr.isNotBlank()) append(event.stderr)
        }.trim()

        if (event.stdout.isNotBlank()) {
            event.stdout.lines().forEach { line ->
                if (line.isNotBlank()) appendTerminal(line, TerminalLineKind.STDOUT)
            }
        }
        if (combinedErr.isNotBlank()) {
            combinedErr.lines().forEach { line ->
                if (line.isNotBlank()) appendTerminal(line, TerminalLineKind.ERROR)
            }
        }

        val succeeded = event.exitCode == 0 && event.errorCode == 0
        if (succeeded) {
            _workflowStage.value = WorkflowStage.COMPLETED
            appendTerminal("Process finished with exit code 0.", TerminalLineKind.SUCCESS)
        } else {
            _workflowStage.value = WorkflowStage.ERROR_DIAGNOSIS
            appendTerminal(
                "Process failed (exitCode=${event.exitCode}, err=${event.errorCode}). Tap 'AI FIX ERROR' to diagnose.",
                TerminalLineKind.ERROR
            )
        }

        val entry = if (event.executionId > 0) repository.getExecution(event.executionId) else null
        if (entry != null) {
            repository.updateExecution(
                entry.copy(
                    status = if (succeeded) "SUCCESS" else "FAILED",
                    exitCode = event.exitCode,
                    stdoutText = event.stdout,
                    stderrText = combinedErr,
                    finishedAt = now
                )
            )
        }

        val project = repository.getProject(event.projectId)
        if (project != null) {
            repository.saveProject(
                project.copy(
                    installStatus = if (succeeded) "DEPS_INSTALLED" else project.installStatus,
                    lastExecutionStatus = if (succeeded) "SUCCESS" else "FAILED",
                    lastExitCode = event.exitCode,
                    updatedAt = now
                )
            )
        }

        if (!succeeded) {
            lastFailedCommand = entry?.commandExecuted ?: project?.runCommand.orEmpty()
            lastFailedOutput = buildString {
                if (combinedErr.isNotBlank()) appendLine(combinedErr)
                if (event.stdout.isNotBlank()) appendLine(event.stdout.takeLast(1500))
            }.trim().ifBlank { "Exit code ${event.exitCode}" }
            lastFailedExitCode = event.exitCode
            lastFailedHistoryId = event.executionId
            diagnoseError(
                project = project,
                failedCommand = lastFailedCommand,
                exitCode = lastFailedExitCode,
                errorOutput = lastFailedOutput
            )
        }
    }

    fun diagnoseLatestTerminalError() {
        viewModelScope.launch {
            val project = activeProject.value
            val output = lastFailedOutput.ifBlank {
                _terminalLines.value.takeLast(30).joinToString("\n") { it.text }
            }
            val cmd = lastFailedCommand.ifBlank { project?.runCommand.orEmpty() }
            diagnoseError(project, cmd, lastFailedExitCode, output)
        }
    }

    fun diagnoseHistoryEntry(entry: ExecutionHistoryEntity) {
        viewModelScope.launch {
            val project = repository.getProject(entry.projectId)
            val combined = buildString {
                if (entry.stderrText.isNotBlank()) appendLine(entry.stderrText)
                if (entry.stdoutText.isNotBlank()) appendLine(entry.stdoutText.takeLast(1500))
            }.trim().ifBlank { "Exit code ${entry.exitCode}" }
            lastFailedHistoryId = entry.id
            diagnoseError(project, entry.commandExecuted, entry.exitCode, combined)
        }
    }

    private fun diagnoseError(
        project: ProjectEntity?,
        failedCommand: String,
        exitCode: Int?,
        errorOutput: String
    ) {
        viewModelScope.launch {
            _isDiagnosingError.value = true
            _errorDiagnosisMessage.value = null
            appendTerminal("AI Error Fixer inspecting failure output...", TerminalLineKind.INFO)
            try {
                val fileTree = project?.let {
                    ProjectRepository.jsonToFileTree(it.fileTreeJson)
                        .take(50)
                        .joinToString("\n") { n -> n.relativePath }
                }.orEmpty()
                val manifestContext = project?.let {
                    "Main: ${it.mainFile}, Setup: ${it.setupCommandsJson}"
                }.orEmpty()

                val fix = aiRepository.diagnoseAndFixError(
                    projectName = project?.name ?: "Project",
                    projectType = project?.projectType ?: "Unknown",
                    failedCommand = failedCommand,
                    exitCode = exitCode,
                    errorOutput = errorOutput,
                    fileTreeSummary = fileTree,
                    manifestContext = manifestContext
                )
                _latestErrorFix.value = fix
                appendTerminal(
                    "AI Diagnosis [${fix.errorType}]: ${fix.rootCause}",
                    TerminalLineKind.WARNING
                )
                if (fix.fixCommands.isNotEmpty()) {
                    appendTerminal("Suggested fix: ${fix.fixCommands.joinToString(" && ")}", TerminalLineKind.INFO)
                }

                lastFailedHistoryId?.let { histId ->
                    repository.getExecution(histId)?.let { entry ->
                        val fixJson = JSONObject().apply {
                            put("errorType", fix.errorType)
                            put("rootCause", fix.rootCause)
                            put("missingPackage", fix.missingPackage)
                            put("fixCommands", ProjectRepository.stringListToJson(fix.fixCommands))
                        }.toString()
                        repository.updateExecution(entry.copy(aiDiagnosisJson = fixJson))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI error diagnosis failed", e)
                val msg = e.localizedMessage ?: "Unable to diagnose error."
                _errorDiagnosisMessage.value = msg
                appendTerminal("AI Error Fixer failed: $msg", TerminalLineKind.ERROR)
            } finally {
                _isDiagnosingError.value = false
            }
        }
    }

    fun approveErrorFixAndRetry(fix: AiErrorFix) {
        val project = activeProject.value ?: return
        val combinedCommands = (fix.fixCommands + listOfNotNull(fix.retryCommand.takeIf { it.isNotBlank() }))
            .distinct()
        val blocked = combinedCommands.firstNotNullOfOrNull { securityScanner.inspectCommandBeforeRun(it) }
        if (blocked != null) {
            appendTerminal("Blocked unsafe fix command: ${blocked.ruleTitle}", TerminalLineKind.ERROR)
            return
        }
        val secReport = ProjectRepository.jsonToSecurityReport(project.securityReportJson)
        _pendingApproval.value = PendingExecutionApproval(
            project = project,
            title = "Approve AI Fix & Retry (${fix.errorType})",
            commands = combinedCommands,
            securityReport = secReport,
            isFixAndRetry = true
        )
    }

    fun stopActiveProject(project: ProjectEntity? = activeProject.value) {
        val target = project ?: return
        viewModelScope.launch {
            _isRunning.value = false
            when (val res = termuxRunner.stopProjectProcess(target)) {
                is TermuxDispatchResult.Dispatched -> {
                    appendTerminal("Stop signal sent to '${target.name}'.", TerminalLineKind.WARNING)
                    repository.saveProject(
                        target.copy(
                            lastExecutionStatus = "STOPPED",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                is TermuxDispatchResult.Failed -> {
                    appendTerminal("Stop failed: ${res.reason}", TerminalLineKind.ERROR)
                }
            }
        }
    }

    fun restartActiveProject() {
        val target = activeProject.value ?: return
        viewModelScope.launch {
            termuxRunner.stopProjectProcess(target)
            requestRunProject(target, includeSetup = false)
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            fileManager.deleteLocalProjectFiles(project.localPath)
            repository.deleteProject(project.id)
            if (_activeProjectId.value == project.id) {
                _activeProjectId.value = null
            }
            appendTerminal("Deleted local project '${project.name}'.", TerminalLineKind.INFO)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun clearTerminal() {
        _terminalLines.value = emptyList()
    }

    fun buildExportLogText(): String {
        return _terminalLines.value.joinToString("\n") { "[${it.timestamp}] [${it.kind}] ${it.text}" }
    }

    fun openTermuxApp() {
        if (!termuxRunner.openTermuxApp()) {
            termuxRunner.openTermuxDownloadPage()
        }
    }

    fun openTermuxDownloadPage() {
        termuxRunner.openTermuxDownloadPage()
    }

    fun setTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { settingsStore.setTimeoutSeconds(seconds) }
    }

    fun setBackgroundExecution(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBackgroundExecution(enabled) }
    }

    fun setAutoAnalyzeOnUpload(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoAnalyzeOnUpload(enabled) }
    }

    fun setStrictSecurityGuard(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setStrictSecurityGuard(enabled) }
    }

    fun setAutoStageInTermux(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoStageInTermux(enabled) }
    }

    private fun appendTerminal(text: String, kind: TerminalLineKind) {
        val ts = timeFormat.format(Date())
        val line = TerminalLine(
            id = lineIdGen.getAndIncrement(),
            timestamp = ts,
            text = text,
            kind = kind
        )
        _terminalLines.value = (_terminalLines.value + line).takeLast(500)
    }
}
