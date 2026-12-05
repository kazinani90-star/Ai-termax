package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectRepository
import com.example.domain.model.UploadProgress
import com.example.ui.theme.BgMidnight
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun UploadScreen(
    uploadProgress: UploadProgress?,
    activeProject: ProjectEntity?,
    onImportFiles: (List<android.net.Uri>) -> Unit,
    onImportFolder: (android.net.Uri) -> Unit,
    onOpenAnalyzer: () -> Unit,
    onRunProject: (ProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onImportFolder(uri)
    }

    val fileNodes = activeProject?.let { ProjectRepository.jsonToFileTree(it.fileTreeJson) }.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "UPLOAD PROJECT",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Upload ZIP archives, Python/Shell scripts, requirements.txt, or entire device folders. Folder structures are preserved automatically.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        if (uploadProgress != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, ElectricBlue),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uploadProgress.stage,
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricBlue
                            )
                            Text(
                                text = "${(uploadProgress.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonGreen
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uploadProgress.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = NeonGreen,
                            trackColor = SurfaceBorder
                        )
                        Text(
                            text = "File: ${uploadProgress.currentFile} (${uploadProgress.filesExtracted} extracted, ${formatFileSize(uploadProgress.bytesProcessed)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            UploadOptionCard(
                title = "Upload ZIP Archive",
                description = "Auto-extracts large ZIP files (e.g., bot projects, Node/Java/Python bundles) preserving all subfolders.",
                buttonText = "Select ZIP File",
                icon = Icons.Default.FolderZip,
                accent = NeonGreen,
                testTag = "upload_zip_button",
                onClick = {
                    zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                }
            )
        }

        item {
            UploadOptionCard(
                title = "Upload Project Folder",
                description = "Pick any folder directly from device storage (such as /storage/emulated/0/Recordings/...) keeping the exact hierarchy.",
                buttonText = "Select Folder",
                icon = Icons.Default.CreateNewFolder,
                accent = ElectricBlue,
                testTag = "upload_folder_button",
                onClick = { folderLauncher.launch(null) }
            )
        }

        item {
            UploadOptionCard(
                title = "Upload Scripts & Config Files",
                description = "Select one or multiple .py, .sh, requirements.txt, .js, .json, or .java files together.",
                buttonText = "Select Files (.py, .sh, .txt)",
                icon = Icons.Default.Code,
                accent = NeonPurple,
                testTag = "upload_files_button",
                onClick = {
                    multiFileLauncher.launch(arrayOf("*/*"))
                }
            )
        }

        if (activeProject != null) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LATEST EXTRACTED PROJECT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlue
                                )
                                Text(
                                    text = activeProject.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${activeProject.fileCount} files • ${formatFileSize(activeProject.sizeBytes)} • Termux: ${activeProject.termuxTargetDir}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onOpenAnalyzer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = BgMidnight
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Analyzer")
                            }
                            if (activeProject.runCommand.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onRunProject(activeProject) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Run Project", color = NeonGreen)
                                }
                            }
                        }
                    }
                }
            }

            if (fileNodes.isNotEmpty()) {
                item {
                    Text(
                        text = "EXTRACTED FILE TREE (${fileNodes.count { !it.isDirectory }} FILES)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                items(fileNodes.take(60)) { node ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (node.isDirectory) Icons.Default.CreateNewFolder else Icons.Default.InsertDriveFile,
                                contentDescription = null,
                                tint = if (node.isDirectory) ElectricBlue else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = node.relativePath,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (node.isDirectory) ElectricBlue else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!node.isDirectory) {
                            Text(
                                text = formatFileSize(node.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadOptionCard(
    title: String,
    description: String,
    buttonText: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = BgMidnight
                )
            ) {
                Text(text = buttonText, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
