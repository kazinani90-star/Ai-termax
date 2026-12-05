package com.example.domain.model

enum class SecurityRiskLevel {
    SAFE,
    CAUTION,
    HIGH_RISK
}

data class SecurityFinding(
    val filePath: String,
    val lineNumber: Int,
    val severity: SecurityRiskLevel,
    val ruleTitle: String,
    val matchedSnippet: String,
    val recommendation: String
)

data class SecurityReport(
    val riskLevel: SecurityRiskLevel = SecurityRiskLevel.SAFE,
    val scannedFilesCount: Int = 0,
    val findings: List<SecurityFinding> = emptyList(),
    val summary: String = "No suspicious patterns detected."
)

data class ProjectFileNode(
    val relativePath: String,
    val sizeBytes: Long,
    val extension: String,
    val isDirectory: Boolean = false
)

data class ProjectAnalysis(
    val projectType: String,
    val summary: String,
    val mainExecutionFile: String,
    val detectedLibraries: List<String>,
    val missingDependencies: List<String>,
    val setupCommands: List<String>,
    val runCommand: String,
    val executionPlanSteps: List<String>,
    val securityNotes: String
)

data class AiErrorFix(
    val errorType: String,
    val rootCause: String,
    val missingPackage: String,
    val fixCommands: List<String>,
    val retryCommand: String,
    val safetyNote: String
)

enum class TerminalLineKind {
    INFO,
    COMMAND,
    STDOUT,
    SUCCESS,
    WARNING,
    ERROR
}

data class TerminalLine(
    val id: Long,
    val timestamp: String,
    val text: String,
    val kind: TerminalLineKind
)

data class UploadProgress(
    val stage: String,
    val progressFraction: Float,
    val bytesProcessed: Long,
    val totalBytes: Long,
    val currentFile: String,
    val filesExtracted: Int
)

enum class WorkflowStage {
    UPLOAD_FILE,
    EXTRACT_FILE,
    ANALYZE_PROJECT,
    GENERATE_COMMANDS,
    CHECK_DEPENDENCIES,
    USER_APPROVAL,
    EXECUTE_TERMUX,
    LIVE_OUTPUT,
    COMPLETED,
    ERROR_DIAGNOSIS
}
