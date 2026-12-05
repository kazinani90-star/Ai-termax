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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.ExecutionHistoryEntity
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    history: List<ExecutionHistoryEntity>,
    onDiagnoseEntry: (ExecutionHistoryEntity) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("EXECUTION HISTORY", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("All Termux runs, exit codes, and outputs saved locally.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                if (history.isNotEmpty()) {
                    OutlinedButton(onClick = onClearHistory) {
                        Text("Clear", color = CrimsonError)
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Execution Runs Recorded Yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Run any project via Termux to view stdout, stderr, and exit codes here.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { item ->
                var expanded by remember { mutableStateOf(false) }
                val statusColor = when (item.status) {
                    "SUCCESS" -> NeonGreen
                    "FAILED" -> CrimsonError
                    "RUNNING" -> ElectricBlue
                    else -> TextSecondary
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.projectName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = "${item.status}${item.exitCode?.let { " ($it)" } ?: ""}",
                                color = statusColor
                            )
                        }
                        Text(
                            text = "${dateFormat.format(Date(item.startedAt))} • ${item.mode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "$ ${item.commandExecuted}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue,
                            maxLines = if (expanded) 6 else 2
                        )

                        if (expanded) {
                            val outputPreview = buildString {
                                if (item.stdoutText.isNotBlank()) {
                                    appendLine("--- STDOUT ---")
                                    appendLine(item.stdoutText.take(2500))
                                }
                                if (item.stderrText.isNotBlank()) {
                                    appendLine("--- STDERR ---")
                                    appendLine(item.stderrText.take(2500))
                                }
                            }.trim().ifBlank { "No captured output (interactive Termux session or pending result)." }

                            Surface(
                                color = TerminalBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SurfaceBorder)
                            ) {
                                Text(
                                    text = outputPreview,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.stderrText.isNotBlank()) CrimsonError else TextPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }

                            if (item.status == "FAILED") {
                                OutlinedButton(
                                    onClick = { onDiagnoseEntry(item) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Diagnose with AI Error Fixer", color = NeonPurple)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
