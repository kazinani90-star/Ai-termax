package com.example.domain.files

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.domain.model.ProjectFileNode
import com.example.domain.model.UploadProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ImportedProjectResult(
    val projectId: String,
    val projectName: String,
    val slug: String,
    val localPath: String,
    val sharedMirrorPath: String,
    val termuxTargetDir: String,
    val totalSizeBytes: Long,
    val fileNodes: List<ProjectFileNode>,
    val sourceKind: String
)

class ProjectFileManager(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    suspend fun importFiles(
        uris: List<Uri>,
        onProgress: suspend (UploadProgress) -> Unit
    ): ImportedProjectResult = withContext(Dispatchers.IO) {
        require(uris.isNotEmpty()) { "No files selected." }

        val firstMeta = queryFileMeta(uris.first())
        val isSingleZip = uris.size == 1 && firstMeta.name.endsWith(".zip", ignoreCase = true)

        val projectId = UUID.randomUUID().toString()
        val rawName = if (isSingleZip) {
            firstMeta.name.removeSuffix(".zip").removeSuffix(".ZIP")
        } else if (uris.size == 1) {
            firstMeta.name.substringBeforeLast(".")
        } else {
            firstMeta.name.substringBeforeLast(".") + "_bundle"
        }
        val projectName = rawName.ifBlank { "Project_${projectId.take(6)}" }
        val slug = sanitizeSlug(projectName)
        val targetDir = File(projectsRoot, projectId).apply { mkdirs() }

        val totalEstimatedBytes = uris.sumOf { queryFileMeta(it).sizeBytes.coerceAtLeast(1024L) }
        var bytesProcessed = 0L
        var extractedCount = 0
        val fileNodes = mutableListOf<ProjectFileNode>()

        if (isSingleZip) {
            val zipUri = uris.first()
            onProgress(
                UploadProgress(
                    stage = "Reading & extracting ZIP archive...",
                    progressFraction = 0.05f,
                    bytesProcessed = 0L,
                    totalBytes = totalEstimatedBytes,
                    currentFile = firstMeta.name,
                    filesExtracted = 0
                )
            )
            context.contentResolver.openInputStream(zipUri)?.use { rawStream ->
                ZipInputStream(BufferedInputStream(rawStream, 65536)).use { zis ->
                    val buffer = ByteArray(65536)
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        val safeName = entry.name.replace("\\", "/").trimStart('/')
                        if (safeName.isNotEmpty() && !safeName.startsWith("__MACOSX/")) {
                            val outFile = File(targetDir, safeName)
                            val canonicalTarget = targetDir.canonicalPath + File.separator
                            val canonicalOut = outFile.canonicalPath
                            if (!canonicalOut.startsWith(canonicalTarget) && canonicalOut != targetDir.canonicalPath) {
                                throw SecurityException("Blocked unsafe ZIP entry path: ${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                var entryBytes = 0L
                                FileOutputStream(outFile).use { fos ->
                                    var read: Int
                                    while (zis.read(buffer).also { read = it } != -1) {
                                        fos.write(buffer, 0, read)
                                        entryBytes += read
                                        bytesProcessed += read
                                    }
                                }
                                extractedCount++
                                if (extractedCount % 5 == 0 || extractedCount == 1) {
                                    val fraction = if (totalEstimatedBytes > 0) {
                                        (bytesProcessed.toFloat() / (totalEstimatedBytes * 2f)).coerceIn(0.08f, 0.85f)
                                    } else {
                                        0.5f
                                    }
                                    onProgress(
                                        UploadProgress(
                                            stage = "Extracting archive...",
                                            progressFraction = fraction,
                                            bytesProcessed = bytesProcessed,
                                            totalBytes = totalEstimatedBytes,
                                            currentFile = safeName,
                                            filesExtracted = extractedCount
                                        )
                                    )
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Unable to open selected ZIP file.")

            normalizeSingleWrapperFolder(targetDir)
        } else {
            val buffer = ByteArray(65536)
            for ((index, uri) in uris.withIndex()) {
                val meta = queryFileMeta(uri)
                val safeFileName = sanitizeRelativeFileName(meta.name)
                val outFile = File(targetDir, safeFileName)
                outFile.parentFile?.mkdirs()
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesProcessed += read
                        }
                    }
                }
                extractedCount++
                onProgress(
                    UploadProgress(
                        stage = "Importing files (${index + 1}/${uris.size})...",
                        progressFraction = ((index + 1).toFloat() / uris.size).coerceIn(0.1f, 0.85f),
                        bytesProcessed = bytesProcessed,
                        totalBytes = totalEstimatedBytes,
                        currentFile = safeFileName,
                        filesExtracted = extractedCount
                    )
                )
            }
        }

        collectFileNodes(targetDir, targetDir, fileNodes)
        val actualTotalSize = fileNodes.filter { !it.isDirectory }.sumOf { it.sizeBytes }

        onProgress(
            UploadProgress(
                stage = "Mirroring to Termux-accessible Downloads folder...",
                progressFraction = 0.92f,
                bytesProcessed = actualTotalSize,
                totalBytes = actualTotalSize,
                currentFile = "Download/AIAutoFileRunner/$slug",
                filesExtracted = fileNodes.count { !it.isDirectory }
            )
        )
        val mirrorPath = mirrorProjectToSharedDownloads(targetDir, slug)

        onProgress(
            UploadProgress(
                stage = "Project ready",
                progressFraction = 1.0f,
                bytesProcessed = actualTotalSize,
                totalBytes = actualTotalSize,
                currentFile = projectName,
                filesExtracted = fileNodes.count { !it.isDirectory }
            )
        )

        ImportedProjectResult(
            projectId = projectId,
            projectName = projectName,
            slug = slug,
            localPath = targetDir.absolutePath,
            sharedMirrorPath = mirrorPath,
            termuxTargetDir = "~/ai_runner/$slug",
            totalSizeBytes = actualTotalSize,
            fileNodes = fileNodes,
            sourceKind = if (isSingleZip) "ZIP" else "FILES"
        )
    }

    suspend fun importFolderTree(
        treeUri: Uri,
        onProgress: suspend (UploadProgress) -> Unit
    ): ImportedProjectResult = withContext(Dispatchers.IO) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val folderName = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { "ImportedProject" }
        val projectId = UUID.randomUUID().toString()
        val slug = sanitizeSlug(folderName)
        val targetDir = File(projectsRoot, projectId).apply { mkdirs() }

        var copiedFiles = 0
        var totalBytes = 0L
        val buffer = ByteArray(65536)

        suspend fun copyDirectory(parentDocId: String, currentRelPath: String) {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (name == ".git" || name == "__pycache__" || name == "node_modules") continue
                    val relPath = if (currentRelPath.isEmpty()) name else "$currentRelPath/$name"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        File(targetDir, relPath).mkdirs()
                        copyDirectory(childId, relPath)
                    } else {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        val outFile = File(targetDir, relPath)
                        outFile.parentFile?.mkdirs()
                        context.contentResolver.openInputStream(docUri)?.use { input ->
                            FileOutputStream(outFile).use { output ->
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    output.write(buffer, 0, read)
                                    totalBytes += read
                                }
                            }
                        }
                        copiedFiles++
                        if (copiedFiles % 4 == 0 || copiedFiles == 1) {
                            onProgress(
                                UploadProgress(
                                    stage = "Copying folder structure...",
                                    progressFraction = (0.15f + (copiedFiles % 20) * 0.035f).coerceAtMost(0.85f),
                                    bytesProcessed = totalBytes,
                                    totalBytes = totalBytes,
                                    currentFile = relPath,
                                    filesExtracted = copiedFiles
                                )
                            )
                        }
                    }
                }
            }
        }

        copyDirectory(rootDocId, "")
        val fileNodes = mutableListOf<ProjectFileNode>()
        collectFileNodes(targetDir, targetDir, fileNodes)
        val actualBytes = fileNodes.filter { !it.isDirectory }.sumOf { it.sizeBytes }

        val externalOriginalPath = resolvePrimaryStoragePath(rootDocId)
        val mirrorPath = externalOriginalPath ?: mirrorProjectToSharedDownloads(targetDir, slug)

        onProgress(
            UploadProgress(
                stage = "Folder imported",
                progressFraction = 1.0f,
                bytesProcessed = actualBytes,
                totalBytes = actualBytes,
                currentFile = folderName,
                filesExtracted = copiedFiles
            )
        )

        ImportedProjectResult(
            projectId = projectId,
            projectName = folderName,
            slug = slug,
            localPath = targetDir.absolutePath,
            sharedMirrorPath = mirrorPath,
            termuxTargetDir = "~/ai_runner/$slug",
            totalSizeBytes = actualBytes,
            fileNodes = fileNodes,
            sourceKind = "FOLDER"
        )
    }

    fun deleteLocalProjectFiles(localPath: String) {
        runCatching {
            val dir = File(localPath)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    private fun resolvePrimaryStoragePath(treeDocId: String): String? {
        return if (treeDocId.startsWith("primary:")) {
            val sub = treeDocId.removePrefix("primary:").trimStart('/')
            "/storage/emulated/0/$sub"
        } else {
            null
        }
    }

    private fun mirrorProjectToSharedDownloads(sourceDir: File, slug: String): String {
        val downloadRelativeBase = "Download/AIAutoFileRunner/$slug"
        val expectedPath = "/storage/emulated/0/$downloadRelativeBase"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val resolver = context.contentResolver
                sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val rel = file.relativeTo(sourceDir).path.replace("\\", "/")
                    val parentRel = rel.substringBeforeLast('/', "")
                    val displayName = rel.substringAfterLast('/')
                    val relativeDir = if (parentRel.isEmpty()) {
                        "${Environment.DIRECTORY_DOWNLOADS}/AIAutoFileRunner/$slug"
                    } else {
                        "${Environment.DIRECTORY_DOWNLOADS}/AIAutoFileRunner/$slug/$parentRel"
                    }
                    val values = ContentValues().apply {
                        put(android.provider.MediaStore.Downloads.DISPLAY_NAME, displayName)
                        put(android.provider.MediaStore.Downloads.RELATIVE_PATH, relativeDir)
                        put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            FileInputStream(file).use { input ->
                                input.copyTo(out, 65536)
                            }
                        }
                        values.clear()
                        values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                }
            }
        } else {
            runCatching {
                val extDir = File(context.getExternalFilesDir(null), "projects/$slug")
                extDir.mkdirs()
                sourceDir.copyRecursively(extDir, overwrite = true)
                return extDir.absolutePath
            }
        }
        return expectedPath
    }

    private fun normalizeSingleWrapperFolder(rootDir: File) {
        val children = rootDir.listFiles()?.toList() ?: return
        if (children.size == 1 && children.first().isDirectory) {
            val wrapper = children.first()
            val innerFiles = wrapper.listFiles() ?: return
            for (item in innerFiles) {
                val dest = File(rootDir, item.name)
                if (!item.renameTo(dest)) {
                    item.copyRecursively(dest, overwrite = true)
                    item.deleteRecursively()
                }
            }
            wrapper.deleteRecursively()
        }
    }

    private fun collectFileNodes(rootDir: File, dir: File, out: MutableList<ProjectFileNode>) {
        val children = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: return
        for (child in children) {
            val rel = child.relativeTo(rootDir).path.replace("\\", "/")
            if (child.isDirectory) {
                out.add(ProjectFileNode(relativePath = rel, sizeBytes = 0L, extension = "", isDirectory = true))
                collectFileNodes(rootDir, child, out)
            } else {
                out.add(
                    ProjectFileNode(
                        relativePath = rel,
                        sizeBytes = child.length(),
                        extension = child.extension.lowercase(),
                        isDirectory = false
                    )
                )
            }
        }
    }

    private data class FileMeta(val name: String, val sizeBytes: Long)

    private fun queryFileMeta(uri: Uri): FileMeta {
        var name = "uploaded_file"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return FileMeta(name, size)
    }

    private fun sanitizeSlug(name: String): String =
        name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "project" }
            .take(36)

    private fun sanitizeRelativeFileName(name: String): String =
        name.replace("\\", "/").substringAfterLast('/').ifBlank { "file.txt" }
}
