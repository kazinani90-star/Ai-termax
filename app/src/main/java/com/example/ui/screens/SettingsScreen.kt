package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.RunnerSettings
import com.example.termux.TermuxCommandRunner
import com.example.termux.TermuxDiagnostics
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BgMidnight
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: RunnerSettings,
    termuxDiagnostics: TermuxDiagnostics,
    onRefreshTermux: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
    onOpenTermux: () -> Unit,
    onDownloadTermux: () -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onBackgroundExecChange: (Boolean) -> Unit,
    onAutoAnalyzeChange: (Boolean) -> Unit,
    onStrictSecurityChange: (Boolean) -> Unit,
    onAutoStageChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copiedFeedback by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("SETTINGS & TERMUX SETUP", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text("Configure Termux RUN_COMMAND integration, execution limits, and security guardrails.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, if (termuxDiagnostics.isReady) NeonGreen.copy(alpha = 0.5f) else AmberWarn),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TERMUX DIAGNOSTICS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        OutlinedButton(onClick = onRefreshTermux) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Re-check")
                        }
                    }

                    DiagnosticRow(
                        label = "Termux Installed (${termuxDiagnostics.versionName ?: "not found"})",
                        ok = termuxDiagnostics.isInstalled
                    )
                    DiagnosticRow(
                        label = "com.termux.permission.RUN_COMMAND",
                        ok = termuxDiagnostics.hasRunCommandPermission
                    )
                    DiagnosticRow(
                        label = "RunCommandService Resolvable",
                        ok = termuxDiagnostics.isServiceResolvable
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!termuxDiagnostics.isInstalled) {
                            Button(
                                onClick = onDownloadTermux,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = BgMidnight),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Get Termux (F-Droid)")
                            }
                        } else {
                            if (!termuxDiagnostics.hasRunCommandPermission) {
                                Button(
                                    onClick = onRequestTermuxPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = BgMidnight),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_grant_perm_btn")
                                ) {
                                    Text("Grant Permission")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenTermux,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Termux", color = ElectricBlue)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("BEGINNER TERMUX ONE-TIME SETUP", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
                    Text(
                        text = "Termux requires external app execution to be enabled once. Tap Copy below, open Termux, paste & press Enter:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Surface(
                        color = TerminalBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceBorder)
                    ) {
                        Text(
                            text = TermuxCommandRunner.TERMUX_SETUP_ONE_LINER,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGreen,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Termux Setup", TermuxCommandRunner.TERMUX_SETUP_ONE_LINER))
                                copiedFeedback = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = BgMidnight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedFeedback) "Copied!" else "Copy Setup Command")
                        }
                        OutlinedButton(onClick = onOpenTermux) {
                            Text("Launch Termux", color = TextPrimary)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("EXECUTION & SECURITY CONTROLS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                    SettingToggleRow(
                        title = "Background Output Capture",
                        subtitle = "Stream stdout/stderr and exit code into this app's Terminal screen (off = open live Termux window).",
                        checked = settings.backgroundExecution,
                        onCheckedChange = onBackgroundExecChange
                    )

                    SettingToggleRow(
                        title = "Auto-Analyze on Upload",
                        subtitle = "Automatically inspect uploaded ZIPs and folders with Gemini AI right after extraction.",
                        checked = settings.autoAnalyzeOnUpload,
                        onCheckedChange = onAutoAnalyzeChange
                    )

                    SettingToggleRow(
                        title = "Strict Security Scanner Gate",
                        subtitle = "Inspect scripts for destructive shell commands, fork bombs, and system tampering before running.",
                        checked = settings.strictSecurityGuard,
                        onCheckedChange = onStrictSecurityChange
                    )

                    SettingToggleRow(
                        title = "Stage Files into ~/ai_runner/",
                        subtitle = "Copy mirrored project files into Termux's native Linux home so chmod, pip, and symlinks work cleanly.",
                        checked = settings.autoStageInTermux,
                        onCheckedChange = onAutoStageChange
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Command Timeout Limit", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                            Text("${settings.timeoutSeconds}s", style = MaterialTheme.typography.labelLarge, color = NeonGreen)
                        }
                        Slider(
                            value = settings.timeoutSeconds.toFloat(),
                            onValueChange = { onTimeoutChange(it.toInt()) },
                            valueRange = 30f..600f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) NeonGreen else CrimsonError,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (ok) TextPrimary else AmberWarn
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
