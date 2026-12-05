package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectRepository
import com.example.domain.model.SecurityRiskLevel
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
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyzerScreen(
    project: ProjectEntity?,
    isAnalyzing: Boolean,
    analysisError: String?,
    onReanalyze: (String) -> Unit,
    onSaveCommands: (String, List<String>, String) -> Unit,
    onRunWithSetup: (ProjectEntity) -> Unit,
    onRunDirect: (ProjectEntity) -> Unit,
    onNavigateUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (project == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = ElectricBlue,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("No Active Project", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                "Upload a project ZIP, script, or folder to inspect its structure, libraries, security risks, and AI execution plan.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onNavigateUpload,
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = BgMidnight)
            ) {
                Text("Upload Project")
            }
        }
        return
    }

    val detectedDeps = remember(project.detectedDependenciesJson) {
        ProjectRepository.jsonToStringList(project.detectedDependenciesJson)
    }
    val missingDeps = remember(project.missingDependenciesJson) {
        ProjectRepository.jsonToStringList(project.missingDependenciesJson)
    }
    val setupCommands = remember(project.setupCommandsJson) {
        ProjectRepository.jsonToStringList(project.setupCommandsJson)
    }
    val planSteps = remember(project.executionPlanJson) {
        ProjectRepository.jsonToStringList(project.executionPlanJson)
    }
    val securityReport = remember(project.securityReportJson) {
        ProjectRepository.jsonToSecurityReport(project.securityReportJson)
    }

    var editableSetup by remember(project.id, project.setupCommandsJson) {
        mutableStateOf(setupCommands.joinToString("\n"))
    }
    var editableRunCmd by remember(project.id, project.runCommand) {
        mutableStateOf(project.runCommand)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI PROJECT ANALYZER", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(project.name, style = MaterialTheme.typography.bodyMedium, color = ElectricBlue)
                }
                OutlinedButton(
                    onClick = { onReanalyze(project.id) },
                    enabled = !isAnalyzing,
                    modifier = Modifier.testTag("reanalyze_button")
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isAnalyzing) "Scanning..." else "Re-Analyze")
                }
            }
        }

        if (analysisError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonDark),
                    border = BorderStroke(1.dp, CrimsonError),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("AI Analysis Error", style = MaterialTheme.typography.titleMedium, color = CrimsonError)
                        Spacer(Modifier.height(4.dp))
                        Text(analysisError, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(label = project.projectType, color = ElectricBlue)
                        if (project.mainFile.isNotBlank()) {
                            StatusPill(label = "Entry: ${project.mainFile}", color = NeonPurple)
                        }
                        SecurityRiskPill(riskLevel = securityReport.riskLevel)
                    }
                    Text(
                        text = project.aiSummary.ifBlank { "Run AI Analyze to inspect files and generate a beginner-friendly execution plan." },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) CrimsonDark else SurfaceCard
                ),
                border = BorderStroke(
                    1.dp,
                    when (securityReport.riskLevel) {
                        SecurityRiskLevel.SAFE -> NeonGreen.copy(alpha = 0.5f)
                        SecurityRiskLevel.CAUTION -> AmberWarn.copy(alpha = 0.6f)
                        SecurityRiskLevel.HIGH_RISK -> CrimsonError
                    }
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = when (securityReport.riskLevel) {
                                SecurityRiskLevel.SAFE -> NeonGreen
                                SecurityRiskLevel.CAUTION -> AmberWarn
                                SecurityRiskLevel.HIGH_RISK -> CrimsonError
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("PRE-EXECUTION SECURITY SCAN", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Text(securityReport.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    securityReport.findings.take(6).forEach { finding ->
                        Surface(
                            color = TerminalBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SurfaceBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${finding.ruleTitle} (${finding.filePath}:${finding.lineNumber})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (finding.severity == SecurityRiskLevel.HIGH_RISK) CrimsonError else AmberWarn
                                )
                                Text(
                                    text = finding.matchedSnippet,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = finding.recommendation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (detectedDeps.isNotEmpty() || missingDeps.isNotEmpty()) {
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
                        Text("LIBRARIES & DEPENDENCIES", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        if (detectedDeps.isNotEmpty()) {
                            Text("Detected:", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                detectedDeps.forEach { dep ->
                                    StatusPill(label = dep, color = ElectricBlue)
                                }
                            }
                        }
                        if (missingDeps.isNotEmpty()) {
                            Text("Needs Installation in Termux:", style = MaterialTheme.typography.labelMedium, color = AmberWarn)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                missingDeps.forEach { dep ->
                                    StatusPill(label = dep, color = AmberWarn)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (planSteps.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("AI EXECUTION PLAN", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        planSteps.forEachIndexed { idx, step ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = NeonGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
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
                    Text("GENERATED TERMUX COMMANDS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    OutlinedTextField(
                        value = editableSetup,
                        onValueChange = { editableSetup = it },
                        label = { Text("Setup Commands (one per line)") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editableRunCmd,
                        onValueChange = { editableRunCmd = it },
                        label = { Text("Main Run Command") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val list = editableSetup.lines().map { it.trim() }.filter { it.isNotBlank() }
                            onSaveCommands(project.id, list, editableRunCmd)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Command Configuration")
                    }
                }
            }
        }

        item {
            NeonRunButton(
                text = "RUN PROJECT (SETUP + EXECUTE)",
                onClick = { onRunWithSetup(project) },
                enabled = !isAnalyzing && editableRunCmd.isNotBlank(),
                testTag = "analyzer_run_setup_btn"
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onRunDirect(project) },
                enabled = !isAnalyzing && editableRunCmd.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Skip Setup & Run Main File Only", color = ElectricBlue)
            }
        }
    }
}
