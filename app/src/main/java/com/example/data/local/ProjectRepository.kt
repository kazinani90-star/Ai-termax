package com.example.data.local

import com.example.domain.model.ProjectFileNode
import com.example.domain.model.SecurityFinding
import com.example.domain.model.SecurityReport
import com.example.domain.model.SecurityRiskLevel
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val historyDao: ExecutionHistoryDao
) {
    val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()
    val allHistory: Flow<List<ExecutionHistoryEntity>> = historyDao.observeAllHistory()

    fun observeProject(projectId: String): Flow<ProjectEntity?> =
        projectDao.observeProjectById(projectId)

    suspend fun getProject(projectId: String): ProjectEntity? =
        projectDao.getProjectById(projectId)

    suspend fun saveProject(project: ProjectEntity) =
        projectDao.insertOrUpdate(project)

    suspend fun deleteProject(projectId: String) {
        projectDao.deleteById(projectId)
        historyDao.deleteForProject(projectId)
    }

    suspend fun insertExecution(entry: ExecutionHistoryEntity): Long =
        historyDao.insert(entry)

    suspend fun updateExecution(entry: ExecutionHistoryEntity) =
        historyDao.update(entry)

    suspend fun getExecution(id: Long): ExecutionHistoryEntity? =
        historyDao.getById(id)

    suspend fun clearHistory() = historyDao.clearAll()

    companion object {
        fun stringListToJson(items: List<String>): String {
            val arr = JSONArray()
            items.forEach { arr.put(it) }
            return arr.toString()
        }

        fun jsonToStringList(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { idx ->
                    arr.optString(idx).takeIf { it.isNotBlank() }
                }
            }.getOrDefault(emptyList())
        }

        fun fileTreeToJson(nodes: List<ProjectFileNode>): String {
            val arr = JSONArray()
            nodes.forEach { node ->
                arr.put(
                    JSONObject().apply {
                        put("path", node.relativePath)
                        put("size", node.sizeBytes)
                        put("ext", node.extension)
                        put("dir", node.isDirectory)
                    }
                )
            }
            return arr.toString()
        }

        fun jsonToFileTree(json: String): List<ProjectFileNode> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { idx ->
                    val obj = arr.getJSONObject(idx)
                    ProjectFileNode(
                        relativePath = obj.optString("path"),
                        sizeBytes = obj.optLong("size", 0L),
                        extension = obj.optString("ext"),
                        isDirectory = obj.optBoolean("dir", false)
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun securityReportToJson(report: SecurityReport): String {
            val findingsArr = JSONArray()
            report.findings.forEach { finding ->
                findingsArr.put(
                    JSONObject().apply {
                        put("filePath", finding.filePath)
                        put("lineNumber", finding.lineNumber)
                        put("severity", finding.severity.name)
                        put("ruleTitle", finding.ruleTitle)
                        put("matchedSnippet", finding.matchedSnippet)
                        put("recommendation", finding.recommendation)
                    }
                )
            }
            return JSONObject().apply {
                put("riskLevel", report.riskLevel.name)
                put("scannedFilesCount", report.scannedFilesCount)
                put("summary", report.summary)
                put("findings", findingsArr)
            }.toString()
        }

        fun jsonToSecurityReport(json: String): SecurityReport {
            if (json.isBlank()) return SecurityReport()
            return runCatching {
                val obj = JSONObject(json)
                val risk = runCatching {
                    SecurityRiskLevel.valueOf(obj.optString("riskLevel", "SAFE"))
                }.getOrDefault(SecurityRiskLevel.SAFE)
                val arr = obj.optJSONArray("findings") ?: JSONArray()
                val findings = (0 until arr.length()).map { idx ->
                    val f = arr.getJSONObject(idx)
                    SecurityFinding(
                        filePath = f.optString("filePath"),
                        lineNumber = f.optInt("lineNumber", 1),
                        severity = runCatching {
                            SecurityRiskLevel.valueOf(f.optString("severity", "CAUTION"))
                        }.getOrDefault(SecurityRiskLevel.CAUTION),
                        ruleTitle = f.optString("ruleTitle"),
                        matchedSnippet = f.optString("matchedSnippet"),
                        recommendation = f.optString("recommendation")
                    )
                }
                SecurityReport(
                    riskLevel = risk,
                    scannedFilesCount = obj.optInt("scannedFilesCount", 0),
                    findings = findings,
                    summary = obj.optString("summary", "No suspicious patterns detected.")
                )
            }.getOrDefault(SecurityReport())
        }
    }
}
