package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.domain.model.SecurityRiskLevel
import com.example.domain.model.WorkflowStage
import com.example.termux.TermuxDiagnostics
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    activeProject: ProjectEntity?,
    projectCount: Int,
    historyCount: Int,
    termuxDiagnostics: TermuxDiagnostics,
    workflowStage: WorkflowStage?,
    isRunning: Boolean,
    isAnalyzing: Boolean,
    onNavigateUpload: () -> Unit,
    onNavigateProjects: () -> Unit,
    onNavigateAnalyzer: () -> Unit,
    onNavigateTerminal: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateSettings: () -> Unit,
    onRunActiveProject: () -> Unit,
    onRequestTermuxPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            GradientBannerBox {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI AUTO FILE RUNNER",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Zero-typing ZIP & script runner for Termux",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        StatusPill(
                            label = if (termuxDiagnostics.isReady) "Termux Ready" else "Setup Termux",
                            color = if (termuxDiagnostics.isReady) NeonGreen else AmberWarn,
                            icon = if (termuxDiagnostics.isReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                            modifier = Modifier
                                .clickable { onNavigateSettings() }
                                .testTag("termux_status_pill")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniMetricChip(
                            label = "Projects",
                            value = projectCount.toString(),
                            accent = ElectricBlue,
                            modifier = Modifier.weight(1f)
                        )
                        MiniMetricChip(
                            label = "Executions",
                            value = historyCount.toString(),
                            accent = NeonPurple,
                            modifier = Modifier.weight(1f)
                        )
                        MiniMetricChip(
                            label = "Engine",
                            value = "Gemini AI",
                            accent = NeonGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (!termuxDiagnostics.isReady) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (!termuxDiagnostics.isInstalled) {
                                "Termux Not Detected"
                            } else {
                                "Termux RUN_COMMAND Permission Needed"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberWarn
                        )
                        Text(
                            text = if (!termuxDiagnostics.isInstalled) {
                                "Install Termux (F-Droid build) and enable allow-external-apps=true so this app can execute projects automatically."
                            } else {
                                "Grant RUN_COMMAND permission and configure ~/.termux/termux.properties in one step."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (termuxDiagnostics.isInstalled && !termuxDiagnostics.hasRunCommandPermission) {
                                OutlinedButton(
                                    onClick = onRequestTermuxPermission,
                                    modifier = Modifier.testTag("grant_termux_perm_btn")
                                ) {
                                    Text("Grant Permission", color = NeonGreen)
                                }
                            }
                            OutlinedButton(
                                onClick = onNavigateSettings,
                                modifier = Modifier.testTag("open_termux_guide_btn")
                            ) {
                                Text("Setup Guide", color = ElectricBlue)
                            }
                        }
                    }
                }
            }
        }

        item {
            if (activeProject != null) {
                ActiveProjectHeroCard(
                    project = activeProject,
                    isRunning = isRunning,
                    isAnalyzing = isAnalyzing,
                    onRun = onRunActiveProject,
                    onOpenAnalyzer = onNavigateAnalyzer,
                    onOpenTerminal = onNavigateTerminal
                )
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No Project Uploaded Yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Upload a ZIP archive (like UNLIMITED GLORY BOT.zip), Python script, or project folder. AI will inspect, secure-scan, and prepare Termux commands automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        NeonRunButton(
                            text = "UPLOAD PROJECT TO START",
                            onClick = onNavigateUpload,
                            testTag = "empty_upload_cta"
                        )
                    }
                }
            }
        }

        if (workflowStage != null) {
            item {
                WorkflowStepperCard(currentStage = workflowStage)
            }
        }

        item {
            Text(
                text = "WORKSPACE MODULES",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardTile(
                        title = "UPLOAD PROJECT",
                        subtitle = "ZIP, .py, .sh, folders",
                        icon = Icons.Default.CloudUpload,
                        accent = ElectricBlue,
                        onClick = onNavigateUpload,
                        testTag = "dash_upload_btn",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = "MY PROJECTS",
                        subtitle = "$projectCount saved locally",
                        icon = Icons.Default.FolderCopy,
                        accent = NeonPurple,
                        onClick = onNavigateProjects,
                        testTag = "dash_projects_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardTile(
                        title = "AI ANALYZER",
                        subtitle = "Deps & security scan",
                        icon = Icons.Default.AutoAwesome,
                        accent = NeonGreen,
                        onClick = onNavigateAnalyzer,
                        testTag = "dash_analyzer_btn",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = "TERMINAL",
                        subtitle = "Live logs & AI fixer",
                        icon = Icons.Default.Terminal,
                        accent = ElectricBlue,
                        onClick = onNavigateTerminal,
                        testTag = "dash_terminal_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardTile(
                        title = "EXECUTION HISTORY",
                        subtitle = "$historyCount recorded runs",
                        icon = Icons.Default.History,
                        accent = AmberWarn,
                        onClick = onNavigateHistory,
                        testTag = "dash_history_btn",
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = "SETTINGS",
                        subtitle = "Termux & safety rules",
                        icon = Icons.Default.Settings,
                        accent = NeonPurple,
                        onClick = onNavigateSettings,
                        testTag = "dash_settings_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveProjectHeroCard(
    project: ProjectEntity,
    isRunning: Boolean,
    isAnalyzing: Boolean,
    onRun: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    val risk = runCatching { SecurityRiskLevel.valueOf(project.securityRiskLevel) }
        .getOrDefault(SecurityRiskLevel.SAFE)

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ACTIVE PROJECT",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SecurityRiskPill(riskLevel = risk)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(label = project.projectType, color = NeonPurple)
                if (project.mainFile.isNotBlank()) {
                    StatusPill(label = project.mainFile, color = ElectricBlue)
                }
                StatusPill(
                    label = project.lastExecutionStatus,
                    color = when (project.lastExecutionStatus) {
                        "SUCCESS" -> NeonGreen
                        "FAILED" -> CrimsonError
                        "RUNNING" -> ElectricBlue
                        else -> TextSecondary
                    }
                )
            }

            if (project.aiSummary.isNotBlank()) {
                Text(
                    text = project.aiSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            NeonRunButton(
                text = if (isAnalyzing) "AI ANALYZING PROJECT..." else "RUN PROJECT",
                onClick = onRun,
                enabled = !isAnalyzing && !isRunning && project.runCommand.isNotBlank(),
                isRunning = isRunning
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenAnalyzer,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Inspect Plan", color = ElectricBlue)
                }
                OutlinedButton(
                    onClick = onOpenTerminal,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Open Terminal", color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun MiniMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = SurfaceElevated.copy(alpha = 0.75f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SurfaceBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(106.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(26.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
