package com.example.domain.files

import com.example.domain.model.ProjectFileNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalScanResult(
    val projectName: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val fileTreeSummary: String,
    val keyManifestContents: Map<String, String>,
    val detectedImports: List<String>,
    val entryFileCandidates: List<String>,
    val sampleCodeSnippets: Map<String, String>
)

class ProjectScanner {

    private val pythonStdLib = setOf(
        "os", "sys", "re", "json", "time", "datetime", "math", "random", "logging",
        "threading", "multiprocessing", "asyncio", "subprocess", "pathlib", "shutil",
        "socket", "ssl", "http", "urllib", "hashlib", "hmac", "base64", "binascii",
        "struct", "collections", "itertools", "functools", "typing", "enum", "dataclasses",
        "io", "csv", "sqlite3", "argparse", "configparser", "traceback", "warnings",
        "copy", "uuid", "zlib", "gzip", "zipfile", "tarfile", "tempfile", "glob", "signal",
        "platform", "getpass", "secrets", "string", "textwrap", "abc", "contextlib", "queue"
    )

    private val manifestNames = setOf(
        "requirements.txt", "setup.sh", "install.sh", "start.sh", "run.sh",
        "package.json", "pyproject.toml", "pipfile", "pom.xml", "build.gradle",
        "build.gradle.kts", "readme.md", "auto_deps.py"
    )

    private val entryFileNames = listOf(
        "main.py", "app.py", "bot.py", "run.py", "start.py", "server.py", "cli.py",
        "index.js", "server.js", "app.js", "main.js", "index.ts",
        "run.sh", "start.sh", "setup.sh", "main.sh",
        "Main.java", "App.java"
    )

    suspend fun scanProject(
        projectName: String,
        rootDir: File,
        nodes: List<ProjectFileNode>
    ): LocalScanResult = withContext(Dispatchers.IO) {
        val filesOnly = nodes.filter { !it.isDirectory }
        val treeLines = filesOnly.take(120).joinToString("\n") { node ->
            "- ${node.relativePath} (${formatSize(node.sizeBytes)})"
        }
        val extraSuffix = if (filesOnly.size > 120) "\n... and ${filesOnly.size - 120} more files" else ""

        val manifests = linkedMapOf<String, String>()
        val snippets = linkedMapOf<String, String>()
        val importedModules = linkedSetOf<String>()
        val localModuleNames = filesOnly
            .filter { it.extension == "py" }
            .map { it.relativePath.substringAfterLast('/').removeSuffix(".py") }
            .toSet()

        val entryCandidates = mutableListOf<String>()

        filesOnly.forEach { node ->
            val file = File(rootDir, node.relativePath)
            if (!file.exists() || !file.isFile) return@forEach

            val baseName = node.relativePath.substringAfterLast('/')
            val baseLower = baseName.lowercase()

            if (baseLower in manifestNames && file.length() <= 200_000L) {
                manifests[node.relativePath] = readPreview(file, 3500)
            }

            if (baseName in entryFileNames || baseLower in entryFileNames) {
                entryCandidates.add(node.relativePath)
                if (file.length() <= 500_000L && snippets.size < 4) {
                    snippets[node.relativePath] = readPreview(file, 2500)
                }
            }

            if (node.extension == "py" && file.length() <= 500_000L) {
                extractPythonImports(file, localModuleNames, importedModules)
            }
        }

        // If no standard entry file matched, pick top-level .py / .js / .sh / .java files
        if (entryCandidates.isEmpty()) {
            filesOnly.filter { it.extension in setOf("py", "js", "ts", "sh", "java") }
                .take(5)
                .forEach { node ->
                    entryCandidates.add(node.relativePath)
                    val file = File(rootDir, node.relativePath)
                    if (snippets.size < 3 && file.exists()) {
                        snippets[node.relativePath] = readPreview(file, 2000)
                    }
                }
        }

        LocalScanResult(
            projectName = projectName,
            fileCount = filesOnly.size,
            totalSizeBytes = filesOnly.sumOf { it.sizeBytes },
            fileTreeSummary = treeLines + extraSuffix,
            keyManifestContents = manifests,
            detectedImports = importedModules.toList().sorted(),
            entryFileCandidates = entryCandidates.distinct(),
            sampleCodeSnippets = snippets
        )
    }

    private fun extractPythonImports(
        file: File,
        localModules: Set<String>,
        outImports: MutableSet<String>
    ) {
        val importRegex = Regex("""^\s*import\s+([a-zA-Z0-9_.,\s]+)""")
        val fromRegex = Regex("""^\s*from\s+([a-zA-Z0-9_]+)(?:\.[a-zA-Z0-9_.]+)?\s+import\b""")
        runCatching {
            file.useLines { lines ->
                lines.take(400).forEach { line ->
                    val m1 = importRegex.find(line)
                    if (m1 != null) {
                        m1.groupValues[1].split(",").forEach { part ->
                            val mod = part.trim().split(" ").first().split(".").first()
                            if (mod.isNotBlank() && mod !in pythonStdLib && mod !in localModules && !mod.endsWith("_pb2")) {
                                outImports.add(mod)
                            }
                        }
                    }
                    val m2 = fromRegex.find(line)
                    if (m2 != null) {
                        val mod = m2.groupValues[1].trim()
                        if (mod.isNotBlank() && mod !in pythonStdLib && mod !in localModules && !mod.endsWith("_pb2")) {
                            outImports.add(mod)
                        }
                    }
                }
            }
        }
    }

    private fun readPreview(file: File, maxChars: Int): String {
        return runCatching {
            file.bufferedReader().use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf, 0, maxChars)
                if (read > 0) String(buf, 0, read) else ""
            }
        }.getOrDefault("")
    }

    private fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "${bytes}B"
            bytes < 1024 * 1024 -> "${bytes / 1024}KB"
            else -> String.format("%.1fMB", bytes / (1024f * 1024f))
        }
    }
}
