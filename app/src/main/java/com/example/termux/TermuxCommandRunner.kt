package com.example.termux

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.data.local.ProjectEntity

sealed class TermuxDispatchResult {
    data class Dispatched(val scriptPreview: String) : TermuxDispatchResult()
    data class Failed(val reason: String, val needsExternalAppsFlag: Boolean = false) : TermuxDispatchResult()
}

class TermuxCommandRunner(private val context: Context) {

    companion object {
        private const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
        private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
        private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

        private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val TERMUX_HOME = "/data/data/com.termux/files/home"

        const val TERMUX_SETUP_ONE_LINER =
            "mkdir -p ~/.termux && grep -qxF 'allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings && termux-setup-storage"
    }

    fun buildProjectCommandScript(
        project: ProjectEntity,
        commands: List<String>,
        timeoutSeconds: Int,
        autoStageFromShared: Boolean
    ): String {
        val slug = project.slug.ifBlank { "project" }
        val homeTarget = "\$HOME/ai_runner/$slug"
        val pidFile = "\$HOME/.ai_runner_${slug}.pid"
        val sharedSrc = project.sharedMirrorPath

        val sb = StringBuilder()
        sb.appendLine("set -o pipefail")
        sb.appendLine("mkdir -p \"$homeTarget\"")

        if (autoStageFromShared && sharedSrc.isNotBlank()) {
            sb.appendLine("if [ -d \"$sharedSrc\" ]; then")
            sb.appendLine("  cp -rf \"$sharedSrc/.\" \"$homeTarget/\" 2>/dev/null || true")
            sb.appendLine("fi")
        }

        sb.appendLine("cd \"$homeTarget\" || exit 1")
        sb.appendLine("echo \$\$ > \"$pidFile\"")
        sb.appendLine("trap 'rm -f \"$pidFile\"' EXIT")
        sb.appendLine("chmod +x *.sh 2>/dev/null || true")

        commands.filter { it.isNotBlank() }.forEachIndexed { idx, cmd ->
            val isLast = idx == commands.lastIndex
            if (isLast && timeoutSeconds > 0) {
                sb.appendLine("if command -v timeout >/dev/null 2>&1; then")
                sb.appendLine("  timeout ${timeoutSeconds}s bash -c ${shellSingleQuote(cmd)}")
                sb.appendLine("else")
                sb.appendLine("  $cmd")
                sb.appendLine("fi")
            } else {
                sb.appendLine(cmd)
                sb.appendLine("STEP_EXIT=\$?; if [ \$STEP_EXIT -ne 0 ]; then exit \$STEP_EXIT; fi")
            }
        }
        return sb.toString().trim()
    }

    fun dispatchCommand(
        executionId: Long,
        projectId: String,
        bashScript: String,
        backgroundMode: Boolean
    ): TermuxDispatchResult {
        val diag = TermuxStatusChecker.check(context)
        if (!diag.isInstalled) {
            return TermuxDispatchResult.Failed(
                "Termux is not installed on this device. Install Termux (F-Droid / GitHub build) first."
            )
        }
        if (!diag.hasRunCommandPermission) {
            return TermuxDispatchResult.Failed(
                "Missing com.termux.permission.RUN_COMMAND permission. Grant it in Settings or when prompted."
            )
        }

        val callbackIntent = Intent(context, TermuxResultReceiver::class.java).apply {
            putExtra(TermuxResultReceiver.EXTRA_EXECUTION_ID, executionId)
            putExtra(TermuxResultReceiver.EXTRA_PROJECT_ID, projectId)
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            (executionId and 0x7FFFFFFFL).toInt(),
            callbackIntent,
            flags
        )

        val intent = Intent(TERMUX_ACTION_RUN_COMMAND).apply {
            component = ComponentName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE)
            putExtra(EXTRA_PATH, TERMUX_BASH)
            putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", bashScript))
            putExtra(EXTRA_WORKDIR, TERMUX_HOME)
            putExtra(EXTRA_BACKGROUND, backgroundMode)
            putExtra(EXTRA_SESSION_ACTION, if (backgroundMode) "3" else "0")
            putExtra(EXTRA_PENDING_INTENT, pendingIntent)
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            TermuxDispatchResult.Dispatched(bashScript)
        } catch (se: SecurityException) {
            TermuxDispatchResult.Failed(
                "Termux blocked external execution (${se.message}). Make sure 'allow-external-apps=true' is set in ~/.termux/termux.properties and RUN_COMMAND permission is granted.",
                needsExternalAppsFlag = true
            )
        } catch (e: Exception) {
            TermuxDispatchResult.Failed(
                "Could not start Termux RunCommandService: ${e.localizedMessage ?: e.javaClass.simpleName}",
                needsExternalAppsFlag = true
            )
        }
    }

    fun stopProjectProcess(project: ProjectEntity): TermuxDispatchResult {
        val slug = project.slug.ifBlank { "project" }
        val d = "$"
        val stopScript = buildString {
            appendLine("PID_FILE=\"${d}HOME/.ai_runner_${slug}.pid\"")
            appendLine("if [ -f \"${d}PID_FILE\" ]; then")
            appendLine("  TARGET_PID=${d}(cat \"${d}PID_FILE\")")
            appendLine("  pkill -TERM -P \"${d}TARGET_PID\" 2>/dev/null || true")
            appendLine("  kill -TERM \"${d}TARGET_PID\" 2>/dev/null || true")
            appendLine("  rm -f \"${d}PID_FILE\"")
            appendLine("  echo \"Stopped process PID ${d}TARGET_PID for $slug.\"")
            appendLine("else")
            appendLine("  pkill -TERM -f \"ai_runner/$slug\" 2>/dev/null || true")
            appendLine("  echo \"Sent stop signal to $slug processes.\"")
            appendLine("fi")
        }.trim()
        return dispatchCommand(
            executionId = System.currentTimeMillis(),
            projectId = project.id,
            bashScript = stopScript,
            backgroundMode = true
        )
    }

    fun openTermuxApp(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } else {
            false
        }
    }

    fun openTermuxDownloadPage() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://f-droid.org/packages/com.termux/")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun shellSingleQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"
}
