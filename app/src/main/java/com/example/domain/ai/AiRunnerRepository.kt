package com.example.domain.ai

import android.util.Log
import com.example.domain.files.LocalScanResult
import com.example.domain.model.AiErrorFix
import com.example.domain.model.ProjectAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiRunnerRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiRunnerRepository {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "projectType" to Schema.string(description = "Primary runtime/language such as Python, Node.js, Shell, Java, or Mixed"),
            "summary" to Schema.string(description = "Clear beginner-friendly explanation of what the project does and how it executes"),
            "mainExecutionFile" to Schema.string(description = "Relative path of the primary entry file to run"),
            "detectedLibraries" to Schema.array(items = Schema.string(), description = "Libraries or packages found in manifests and imports"),
            "missingDependencies" to Schema.array(items = Schema.string(), description = "Packages likely missing in a fresh Termux environment"),
            "setupCommands" to Schema.array(items = Schema.string(), description = "Ordered Termux setup commands without destructive operations"),
            "runCommand" to Schema.string(description = "Exact command to launch the project from its root directory"),
            "executionPlanSteps" to Schema.array(items = Schema.string(), description = "Step-by-step plain-language execution plan"),
            "securityNotes" to Schema.string(description = "Security assessment of commands, scripts, or credentials")
        )
    )

    private val errorFixSchema = Schema.obj(
        properties = mapOf(
            "errorType" to Schema.string(description = "Classified error category such as ModuleNotFoundError, ImportError, SyntaxError, PermissionError, FileNotFoundError"),
            "rootCause" to Schema.string(description = "Beginner-friendly explanation of why the command failed"),
            "missingPackage" to Schema.string(description = "Exact Termux or pip/npm package name to install if applicable, or empty string"),
            "fixCommands" to Schema.array(items = Schema.string(), description = "Safe Termux commands to fix the issue before retrying"),
            "retryCommand" to Schema.string(description = "Command to re-run the project after applying the fix"),
            "safetyNote" to Schema.string(description = "Explanation of what the fix modifies and why it is safe")
        )
    )

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun errorFixConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = errorFixSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPromptText = """
        You are an expert Android Termux automation engineer and code security analyst helping a beginner run software projects on Android inside Termux without typing commands manually.
        Rules:
        - Inspect ONLY the provided project files, manifests, imports, and outputs. Never invent files that do not exist.
        - Do not assume Python unless files show Python; support Python, Node.js, Shell, Java, and mixed projects.
        - For Termux Python projects, prefer `pkg update -y`, `pkg install python -y`, and `python -m pip install ...`.
        - Recognize common Python import-to-pip mappings (e.g., `Crypto` -> `pycryptodome`, `cv2` -> `opencv-python`, `PIL` -> `pillow`, `yaml` -> `pyyaml`, `bs4` -> `beautifulsoup4`, `telebot` -> `pyTelegramBotAPI`, `google.protobuf` -> `protobuf`, `jwt` -> `PyJWT`).
        - Never generate destructive commands (`rm -rf /`, `mkfs`, `dd`, `curl | bash`, `su -c`).
        - Keep explanations concise and beginner-friendly.
    """.trimIndent()

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemPromptText) }
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemPromptText) }
        )
    }

    private val primaryErrorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = errorFixConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemPromptText) }
        )
    }

    private val fallbackErrorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = errorFixConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemPromptText) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeProject(scan: LocalScanResult): ProjectAnalysis {
        val prompt = buildString {
            appendLine("Analyze this uploaded project and produce a safe Termux execution plan.")
            appendLine("Project Name: ${scan.projectName}")
            appendLine("File Count: ${scan.fileCount}, Total Bytes: ${scan.totalSizeBytes}")
            appendLine()
            appendLine("=== FILE TREE ===")
            appendLine(scan.fileTreeSummary.ifBlank { "(empty)" })
            appendLine()
            appendLine("=== ENTRY CANDIDATES ===")
            appendLine(scan.entryFileCandidates.joinToString(", ").ifBlank { "none detected" })
            appendLine()
            appendLine("=== DETECTED NON-STDLIB IMPORTS ===")
            appendLine(scan.detectedImports.joinToString(", ").ifBlank { "none" })
            appendLine()
            if (scan.keyManifestContents.isNotEmpty()) {
                appendLine("=== MANIFESTS & SETUP SCRIPTS ===")
                scan.keyManifestContents.forEach { (path, content) ->
                    appendLine("--- $path ---")
                    appendLine(content)
                }
            }
            if (scan.sampleCodeSnippets.isNotEmpty()) {
                appendLine("=== ENTRY FILE PREVIEWS ===")
                scan.sampleCodeSnippets.forEach { (path, content) ->
                    appendLine("--- $path ---")
                    appendLine(content)
                }
            }
        }

        val jsonText = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty analysis response.")
        }

        val obj = JSONObject(jsonText)
        return ProjectAnalysis(
            projectType = obj.optString("projectType", "Unknown"),
            summary = obj.optString("summary", "Project scanned."),
            mainExecutionFile = obj.optString("mainExecutionFile", scan.entryFileCandidates.firstOrNull().orEmpty()),
            detectedLibraries = jsonArrayToList(obj.optJSONArray("detectedLibraries")),
            missingDependencies = jsonArrayToList(obj.optJSONArray("missingDependencies")),
            setupCommands = jsonArrayToList(obj.optJSONArray("setupCommands")),
            runCommand = obj.optString("runCommand", ""),
            executionPlanSteps = jsonArrayToList(obj.optJSONArray("executionPlanSteps")),
            securityNotes = obj.optString("securityNotes", "Review setup commands before running.")
        )
    }

    suspend fun diagnoseAndFixError(
        projectName: String,
        projectType: String,
        failedCommand: String,
        exitCode: Int?,
        errorOutput: String,
        fileTreeSummary: String,
        manifestContext: String
    ): AiErrorFix {
        val prompt = buildString {
            appendLine("Diagnose this Termux execution failure and generate a safe, minimal fix.")
            appendLine("Project: $projectName ($projectType)")
            appendLine("Failed Command: $failedCommand")
            appendLine("Exit Code: ${exitCode ?: "unknown"}")
            appendLine()
            appendLine("=== ERROR / TERMINAL OUTPUT ===")
            appendLine(errorOutput.takeLast(5000))
            appendLine()
            appendLine("=== PROJECT FILES ===")
            appendLine(fileTreeSummary.take(2000))
            if (manifestContext.isNotBlank()) {
                appendLine()
                appendLine("=== MANIFEST CONTEXT ===")
                appendLine(manifestContext.take(2000))
            }
        }

        val jsonText = runWithFallback(primaryErrorModel, fallbackErrorModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty error diagnosis.")
        }

        val obj = JSONObject(jsonText)
        return AiErrorFix(
            errorType = obj.optString("errorType", "ExecutionError"),
            rootCause = obj.optString("rootCause", "Command exited with an error."),
            missingPackage = obj.optString("missingPackage", ""),
            fixCommands = jsonArrayToList(obj.optJSONArray("fixCommands")),
            retryCommand = obj.optString("retryCommand", failedCommand),
            safetyNote = obj.optString("safetyNote", "Review the fix command before approving.")
        )
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { idx ->
            array.optString(idx).takeIf { it.isNotBlank() }
        }
    }
}
