package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "execution_history")
data class ExecutionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val projectName: String,
    val commandExecuted: String,
    val mode: String,
    val status: String,
    val exitCode: Int?,
    val stdoutText: String,
    val stderrText: String,
    val aiDiagnosisJson: String?,
    val startedAt: Long,
    val finishedAt: Long?
)
