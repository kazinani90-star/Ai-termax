package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val slug: String,
    val localPath: String,
    val sharedMirrorPath: String,
    val termuxTargetDir: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val sourceKind: String,
    val projectType: String,
    val mainFile: String,
    val installStatus: String,
    val lastExecutionStatus: String,
    val lastExitCode: Int?,
    val setupCommandsJson: String,
    val runCommand: String,
    val detectedDependenciesJson: String,
    val missingDependenciesJson: String,
    val securityRiskLevel: String,
    val securityReportJson: String,
    val aiSummary: String,
    val executionPlanJson: String,
    val fileTreeJson: String,
    val createdAt: Long,
    val updatedAt: Long
)
