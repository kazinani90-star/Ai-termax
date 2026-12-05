package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.domain.model.AiErrorFix
import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalLineKind
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BgMidnight
import com.example.ui.theme.CrimsonDark
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TerminalScreen(
    activeProject: ProjectEntity?,
    terminalLines: List<TerminalLine>,
    commandHistory: List<String>,
    isRunning: Boolean,
    isDiagnosingError: Boolean,
    latestErrorFix: AiErrorFix?,
    errorDiagnosisMessage: String?,
    onStopProcess: () -> Unit,
    onRestartProcess: () -> Unit,
    onClearTerminal: () -> Unit,
    onDiagnoseError: () -> Unit,
    onApproveErrorFix: (AiErrorFix) -> Unit,
    buildExportLogText: () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    val saveLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(buildExportLogText().toByteArray())
                }
                feedbackBanner = "Terminal log exported."
            }.onFailure {
                feedbackBanner = "Failed to export log: ${it.localizedMessage}"
            }
        }
    }

    LaunchedEffect(terminalLines.size) {
        if (terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(terminalLines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("LIVE TERMUX TERMINAL", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(
                    text = activeProject?.let { "${it.name} (${it.termuxTargetDir})" } ?: "No active project",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlue
                )
            }
            if (isRunning) {
                StatusPill(label = "RUNNING", color = NeonGreen)
            }
        }

        // Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onStopProcess,
                enabled = activeProject != null,
                modifier = Modifier.testTag("terminal_stop_btn")
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", color = CrimsonError)
            }
            OutlinedButton(
                onClick = onRestartProcess,
                enabled = activeProject != null && activeProject.runCommand.isNotBlank(),
                modifier = Modifier.testTag("terminal_restart_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Restart", color = ElectricBlue)
            }
            OutlinedButton(
                onClick = onDiagnoseError,
                enabled = !isDiagnosingError && terminalLines.isNotEmpty(),
                modifier = Modifier.testTag("terminal_ai_fix_btn")
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("AI Fix Error", color = NeonPurple)
            }
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Termux Output", buildExportLogText()))
                    feedbackBanner = "Copied terminal output to clipboard."
                },
                modifier = Modifier.testTag("terminal_copy_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy")
            }
            OutlinedButton(
                onClick = {
                    val fileName = "${activeProject?.slug ?: "runner"}_log_${System.currentTimeMillis() / 1000}.log"
                    saveLogLauncher.launch(fileName)
                },
                modifier = Modifier.testTag("terminal_download_btn")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Log")
            }
            OutlinedButton(
                onClick = onClearTerminal,
                modifier = Modifier.testTag("terminal_clear_btn")
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear")
            }
        }

        if (feedbackBanner != null) {
            StatusPill(label = feedbackBanner!!, color = NeonGreen)
        }

        if (commandHistory.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                commandHistory.take(6).forEach { cmd ->
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SurfaceBorder)
                    ) {
                        Text(
                            text = cmd.take(42),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Terminal Output Box
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            color = TerminalBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SurfaceBorder)
        ) {
            if (terminalLines.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Terminal cleared. Run a project to stream Termux output.",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(terminalLines, key = { it.id }) { line ->
                        val lineColor = when (line.kind) {
                            TerminalLineKind.SUCCESS -> NeonGreen
                            TerminalLineKind.ERROR -> CrimsonError
                            TerminalLineKind.WARNING -> AmberWarn
                            TerminalLineKind.COMMAND -> ElectricBlue
                            TerminalLineKind.STDOUT -> TextPrimary
                            TerminalLineKind.INFO -> TextSecondary
                        }
                        Text(
                            text = "[${line.timestamp}] ${line.text}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            color = lineColor
                        )
                    }
                }
            }
        }

        if (isDiagnosingError) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, NeonPurple),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = NeonPurple, strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("AI Error Fixer analyzing traceback & dependencies...", color = TextPrimary)
                }
            }
        }

        if (errorDiagnosisMessage != null) {
            StatusPill(label = errorDiagnosisMessage, color = CrimsonError)
        }

        if (latestErrorFix != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CrimsonDark.copy(alpha = 0.65f)),
                border = BorderStroke(1.dp, NeonPurple),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AI ERROR FIXER • ${latestErrorFix.errorType}",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonPurple
                        )
                        if (latestErrorFix.missingPackage.isNotBlank()) {
                            StatusPill(label = latestErrorFix.missingPackage, color = AmberWarn)
                        }
                    }
                    Text(
                        text = latestErrorFix.rootCause,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    if (latestErrorFix.fixCommands.isNotEmpty()) {
                        Surface(
                            color = TerminalBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SurfaceBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                latestErrorFix.fixCommands.forEach { cmd ->
                                    Text(
                                        text = "$ $cmd",
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonGreen
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = latestErrorFix.safetyNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { onApproveErrorFix(latestErrorFix) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("approve_ai_fix_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonGreen,
                            contentColor = BgMidnight
                        )
                    ) {
                        Text("Approve Fix & Retry Project", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
