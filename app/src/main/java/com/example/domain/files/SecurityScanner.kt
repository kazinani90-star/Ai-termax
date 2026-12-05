package com.example.domain.files

import com.example.domain.model.SecurityFinding
import com.example.domain.model.SecurityReport
import com.example.domain.model.SecurityRiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SecurityScanner {

    private data class SecurityRule(
        val title: String,
        val severity: SecurityRiskLevel,
        val regex: Regex,
        val recommendation: String
    )

    private val rules = listOf(
        SecurityRule(
            title = "Destructive Root or Storage Wipe",
            severity = SecurityRiskLevel.HIGH_RISK,
            regex = Regex("""\brm\s+(-[a-zA-Z]*r[a-zA-Z]*f|-[a-zA-Z]*f[a-zA-Z]*r)\s+(/(\s|$)|/\*|\~|/sdcard|/storage/emulated/0)"""),
            recommendation = "Do not execute commands that wipe root, home, or Android shared storage."
        ),
        SecurityRule(
            title = "Disk Format or Raw Block Overwrite",
            severity = SecurityRiskLevel.HIGH_RISK,
            regex = Regex("""\b(mkfs\.[a-z0-9]+|dd\s+if=.*of=/dev/|shred\s+)"""),
            recommendation = "Blocked disk/device-level write operation."
        ),
        SecurityRule(
            title = "Fork Bomb / Resource Exhaustion",
            severity = SecurityRiskLevel.HIGH_RISK,
            regex = Regex(""":\(\)\s*\{\s*:\s*\|\s*:\s*&\s*\}\s*;\s*:"""),
            recommendation = "Remove fork-bomb construct immediately."
        ),
        SecurityRule(
            title = "Remote Script Pipe Execution",
            severity = SecurityRiskLevel.HIGH_RISK,
            regex = Regex("""(curl|wget)\s+[^\n|]*\|\s*(ba)?sh\b"""),
            recommendation = "Never pipe remote URLs directly into sh/bash without inspecting the downloaded script."
        ),
        SecurityRule(
            title = "Privilege Escalation / System Partition Modification",
            severity = SecurityRiskLevel.HIGH_RISK,
            regex = Regex("""\b(su\s+-c|setenforce\s+0|mount\s+-o\s+remount,rw\s+/system)\b"""),
            recommendation = "App blocks root/SELinux/system partition tampering commands."
        ),
        SecurityRule(
            title = "Private App Data Access Attempt",
            severity = SecurityRiskLevel.CAUTION,
            regex = Regex("""/data/data/(?!com\.termux)"""),
            recommendation = "Inspect why this script references other Android app data directories."
        ),
        SecurityRule(
            title = "Dynamic Shell Execution (eval / os.system / subprocess shell=True)",
            severity = SecurityRiskLevel.CAUTION,
            regex = Regex("""(os\.system\(|subprocess\.\w+\([^)]*shell\s*=\s*True|\beval\s*\()"""),
            recommendation = "Review dynamically constructed shell calls before approving execution."
        ),
        SecurityRule(
            title = "Potential Hardcoded API Key or Token",
            severity = SecurityRiskLevel.CAUTION,
            regex = Regex("""(AIza[0-9A-Za-z_-]{30,}|sk-[0-9A-Za-z]{20,}|ghp_[0-9A-Za-z]{20,})"""),
            recommendation = "Move sensitive tokens to environment variables rather than hardcoding them in source files."
        )
    )

    private val scannableExtensions = setOf(
        "py", "sh", "bash", "zsh", "js", "ts", "mjs", "cjs",
        "java", "kt", "rb", "pl", "php", "bat", "cmd", "ps1", "makefile"
    )

    suspend fun scanDirectory(rootDir: File): SecurityReport = withContext(Dispatchers.IO) {
        if (!rootDir.exists()) {
            return@withContext SecurityReport(
                riskLevel = SecurityRiskLevel.CAUTION,
                scannedFilesCount = 0,
                summary = "Project directory not found on disk."
            )
        }

        val findings = mutableListOf<SecurityFinding>()
        var scannedCount = 0

        rootDir.walkTopDown()
            .filter { it.isFile && it.length() <= 1_500_000L }
            .forEach { file ->
                val ext = file.extension.lowercase()
                val nameLower = file.name.lowercase()
                if (ext in scannableExtensions || nameLower == "makefile" || nameLower == "dockerfile") {
                    scannedCount++
                    val relPath = file.relativeTo(rootDir).path.replace("\\", "/")
                    runCatching {
                        file.useLines { lines ->
                            var lineNo = 0
                            for (line in lines) {
                                lineNo++
                                if (line.length > 2000) continue
                                for (rule in rules) {
                                    if (rule.regex.containsMatchIn(line)) {
                                        findings.add(
                                            SecurityFinding(
                                                filePath = relPath,
                                                lineNumber = lineNo,
                                                severity = rule.severity,
                                                ruleTitle = rule.title,
                                                matchedSnippet = line.trim().take(120),
                                                recommendation = rule.recommendation
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

        val overallRisk = when {
            findings.any { it.severity == SecurityRiskLevel.HIGH_RISK } -> SecurityRiskLevel.HIGH_RISK
            findings.isNotEmpty() -> SecurityRiskLevel.CAUTION
            else -> SecurityRiskLevel.SAFE
        }

        val summary = when (overallRisk) {
            SecurityRiskLevel.SAFE -> "Scanned $scannedCount executable/source files. No dangerous shell or system commands detected."
            SecurityRiskLevel.CAUTION -> "Scanned $scannedCount files. Found ${findings.size} caution item(s) requiring user review."
            SecurityRiskLevel.HIGH_RISK -> "HIGH RISK: Detected ${findings.count { it.severity == SecurityRiskLevel.HIGH_RISK }} dangerous pattern(s) across $scannedCount files. Execution blocked until reviewed."
        }

        SecurityReport(
            riskLevel = overallRisk,
            scannedFilesCount = scannedCount,
            findings = findings.take(40),
            summary = summary
        )
    }

    fun inspectCommandBeforeRun(command: String): SecurityFinding? {
        for (rule in rules) {
            if (rule.severity == SecurityRiskLevel.HIGH_RISK && rule.regex.containsMatchIn(command)) {
                return SecurityFinding(
                    filePath = "<generated_command>",
                    lineNumber = 1,
                    severity = rule.severity,
                    ruleTitle = rule.title,
                    matchedSnippet = command.take(120),
                    recommendation = rule.recommendation
                )
            }
        }
        return null
    }
}
