package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.SecurityRiskLevel
import com.example.domain.model.WorkflowStage
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BgMidnight
import com.example.ui.theme.CrimsonDark
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDark
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.PendingExecutionApproval

@Composable
fun NeonRunButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isRunning: Boolean = false,
    testTag: String = "run_project_button"
) {
    val transition = rememberInfiniteTransition(label = "neon_pulse")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = NeonGreen.copy(alpha = glowAlpha),
                spotColor = NeonGreen.copy(alpha = glowAlpha)
            )
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = NeonGreen,
            contentColor = BgMidnight,
            disabledContainerColor = SurfaceElevated,
            disabledContentColor = TextSecondary
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (isRunning) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = BgMidnight
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "RUNNING IN TERMUX...",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        } else {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SecurityRiskPill(riskLevel: SecurityRiskLevel) {
    when (riskLevel) {
        SecurityRiskLevel.SAFE -> StatusPill("SECURE", NeonGreen, Icons.Default.Shield)
        SecurityRiskLevel.CAUTION -> StatusPill("CAUTION", AmberWarn, Icons.Default.Warning)
        SecurityRiskLevel.HIGH_RISK -> StatusPill("HIGH RISK", CrimsonError, Icons.Default.Error)
    }
}

@Composable
fun WorkflowStepperCard(
    currentStage: WorkflowStage?,
    modifier: Modifier = Modifier
) {
    val stages = listOf(
        WorkflowStage.UPLOAD_FILE to "Upload",
        WorkflowStage.EXTRACT_FILE to "Extract",
        WorkflowStage.ANALYZE_PROJECT to "AI Scan",
        WorkflowStage.GENERATE_COMMANDS to "Commands",
        WorkflowStage.USER_APPROVAL to "Approve",
        WorkflowStage.EXECUTE_TERMUX to "Termux",
        WorkflowStage.LIVE_OUTPUT to "Output"
    )
    val activeIdx = stages.indexOfFirst { it.first == currentStage }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "AUTO EXECUTION PIPELINE",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricBlue
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                stages.forEachIndexed { idx, (_, title) ->
                    val completed = currentStage == WorkflowStage.COMPLETED || (activeIdx >= 0 && idx < activeIdx)
                    val active = activeIdx == idx
                    val dotColor = when {
                        currentStage == WorkflowStage.ERROR_DIAGNOSIS && idx >= stages.lastIndex - 1 -> CrimsonError
                        completed -> NeonGreen
                        active -> ElectricBlue
                        else -> SurfaceBorder
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (active) 12.dp else 9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active || completed) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ApprovalSheetDialog(
    approval: PendingExecutionApproval,
    onApprove: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = if (approval.securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) {
                    Icons.Default.Warning
                } else {
                    Icons.Default.Security
                },
                contentDescription = null,
                tint = if (approval.securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) CrimsonError else NeonGreen
            )
        },
        title = {
            Text(
                text = approval.title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Project: ${approval.project.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Working Dir: ${approval.project.termuxTargetDir}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlue
                )

                if (approval.securityReport.findings.isNotEmpty()) {
                    Surface(
                        color = if (approval.securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) CrimsonDark else SurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (approval.securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) CrimsonError else AmberWarn
                        )
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Security Scanner: ${approval.securityReport.riskLevel.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (approval.securityReport.riskLevel == SecurityRiskLevel.HIGH_RISK) CrimsonError else AmberWarn
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = approval.securityReport.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }

                Text(
                    text = "Commands to execute in Termux:",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )

                Surface(
                    color = TerminalBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SurfaceBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        approval.commands.forEach { cmd ->
                            Text(
                                text = "$ $cmd",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeonGreen
                            )
                        }
                    }
                }

                Text(
                    text = "No package installation or shell command runs without your confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                modifier = Modifier.testTag("approve_execution_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonGreen,
                    contentColor = BgMidnight
                )
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (approval.isFixAndRetry) "Approve Fix & Retry" else "Approve & Run")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_execution_button")
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun GradientBannerBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF13224F),
                        Color(0xFF281959),
                        Color(0xFF0E1B3B)
                    )
                )
            )
            .border(1.dp, ElectricBlue.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        content()
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.2f MB", bytes / (1024f * 1024f))
    }
}
