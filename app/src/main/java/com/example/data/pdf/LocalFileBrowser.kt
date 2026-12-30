package com.example.data.pdf

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class FileRootKind {
    ALL_PDFS,
    DOWNLOADED,
    APP_STORAGE,
    PUBLIC_DOWNLOADS,
    LINKED_FOLDER,
}

data class LocalBrowserRoot(
    val id: String,
    val label: String,
    val subtitle: String,
    val pathOrUri: String,
    val kind: FileRootKind,
    val isSafTree: Boolean = false,
)

data class LocalFileEntry(
    val name: String,
    val pathOrUri: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val sourceLabel: String,
    val isSafDocument: Boolean = false,
    val isInternalDownloaded: Boolean = false,
    val safTreeUri: String? = null,
    val safDocumentId: String? = null,
)

data class FolderBreadcrumb(
    val label: String,
    val pathOrUri: String,
    val isSafTree: Boolean,
    val safTreeUri: String? = null,
    val safDocumentId: String? = null,
)

class LocalFileBrowser(private val context: Context) {

    fun internalPdfDir(): File {
        val dir = File(context.filesDir, "pdfs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getRoots(linkedFolderUris: Set<String>): List<LocalBrowserRoot> {
        val roots = mutableListOf<LocalBrowserRoot>()
        roots.add(
            LocalBrowserRoot(
                id = "all_pdfs",
                label = "All PDFs",
                subtitle = "Every accessible folder",
                pathOrUri = "virtual://all_pdfs",
                kind = FileRootKind.ALL_PDFS,
            ),
        )
        roots.add(
            LocalBrowserRoot(
                id = "downloaded",
                label = "Downloaded",
                subtitle = "Saved inside StudyTV",
                pathOrUri = internalPdfDir().absolutePath,
                kind = FileRootKind.DOWNLOADED,
            ),
        )
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { dir ->
            if (!dir.exists()) dir.mkdirs()
            roots.add(
                LocalBrowserRoot(
                    id = "app_downloads",
                    label = "App Files",
                    subtitle = "StudyTV external folder",
                    pathOrUri = dir.absolutePath,
                    kind = FileRootKind.APP_STORAGE,
                ),
            )
        }
        // Only expose public Downloads if readable without extra broad storage permissions
        runCatching {
            @Suppress("DEPRECATION")
            val pubDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (pubDownloads != null && pubDownloads.exists() && pubDownloads.isDirectory && pubDownloads.canRead()) {
                val probe = pubDownloads.listFiles()
                if (probe != null) {
                    roots.add(
                        LocalBrowserRoot(
                            id = "public_downloads",
                            label = "Device Downloads",
                            subtitle = "Readable files",
                            pathOrUri = pubDownloads.absolutePath,
                            kind = FileRootKind.PUBLIC_DOWNLOADS,
                        ),
                    )
                }
            }
        }
        linkedFolderUris.forEach { uriStr ->
            val label = resolveTreeDisplayName(uriStr)
            roots.add(
                LocalBrowserRoot(
                    id = "saf:$uriStr",
                    label = label,
                    subtitle = "Linked folder",
                    pathOrUri = uriStr,
                    kind = FileRootKind.LINKED_FOLDER,
                    isSafTree = true,
                ),
            )
        }
        return roots
    }

    suspend fun listAllAccessiblePdfs(linkedFolderUris: Set<String>): List<LocalFileEntry> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<LocalFileEntry>()
            val seenPaths = mutableSetOf<String>()

            // 1. Internal StudyTV downloaded PDFs
            collectLocalPdfsRecursive(
                dir = internalPdfDir(),
                sourceLabel = "Downloaded",
                isInternal = true,
                maxDepth = 3,
                out = results,
                seen = seenPaths,
            )

            // 2. App-specific external folders (Downloads + Documents + root)
            listOfNotNull(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
                context.getExternalFilesDir(null),
            ).distinctBy { it.absolutePath }.forEach { dir ->
                collectLocalPdfsRecursive(
                    dir = dir,
                    sourceLabel = "App Files",
                    isInternal = false,
                    maxDepth = 3,
                    out = results,
                    seen = seenPaths,
                )
            }

            // 3. Readable public Downloads (if permitted by OS without broad permissions)
            runCatching {
                @Suppress("DEPRECATION")
                val pub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (pub != null && pub.exists() && pub.canRead()) {
                    collectLocalPdfsRecursive(
                        dir = pub,
                        sourceLabel = "Downloads",
                        isInternal = false,
                        maxDepth = 2,
                        out = results,
                        seen = seenPaths,
                    )
                }
            }

            // 4. User-linked SAF folders (persistent OpenDocumentTree grants)
            linkedFolderUris.forEach { treeUriStr ->
                runCatching {
                    val treeUri = Uri.parse(treeUriStr)
                    val docId = DocumentsContract.getTreeDocumentId(treeUri)
                    val label = resolveTreeDisplayName(treeUriStr)
                    collectSafPdfsRecursive(
                        treeUri = treeUri,
                        documentId = docId,
                        sourceLabel = label,
                        maxDepth = 3,
                        out = results,
                        seen = seenPaths,
                    )
                }
            }

            results.sortedByDescending { it.lastModified }
        }

    suspend fun listDirectory(
        pathOrUri: String,
        isSafTree: Boolean,
        sourceLabel: String,
        isInternal: Boolean = false,
        safTreeUri: String? = null,
        safDocumentId: String? = null,
    ): List<LocalFileEntry> = withContext(Dispatchers.IO) {
        if (isSafTree) {
            val tree = Uri.parse(safTreeUri ?: pathOrUri)
            val docId = safDocumentId ?: runCatching {
                DocumentsContract.getTreeDocumentId(tree)
            }.getOrNull() ?: return@withContext emptyList()
            listSafChildren(tree, docId, sourceLabel)
        } else {
            val dir = File(pathOrUri)
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return@withContext emptyList()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return@withContext emptyList()
            val nowMs = System.currentTimeMillis()
            children.mapNotNull { file ->
                if (file.name.startsWith(".") || file.name.endsWith(".tmp")) return@mapNotNull null
                if (!file.isDirectory && !file.name.lowercase().endsWith(".pdf")) return@mapNotNull null
                if (isInternal && file.isFile && PdfDownloader.isExpired(file.lastModified(), nowMs)) {
                    runCatching { file.delete() }
                    return@mapNotNull null
                }
                LocalFileEntry(
                    name = cleanDisplayName(file.name, isInternal),
                    pathOrUri = file.absolutePath,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModified = file.lastModified(),
                    sourceLabel = sourceLabel,
                    isInternalDownloaded = isInternal && file.isFile,
                )
            }.sortedWith(compareByDescending<LocalFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    suspend fun deleteInternalPdf(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val baseDir = internalPdfDir().canonicalFile
            val candidate = File(path).canonicalFile
            if (candidate.path.startsWith(baseDir.path + File.separator) && candidate.exists()) {
                candidate.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun resolveTreeDisplayName(treeUriStr: String): String {
        return runCatching {
            val uri = Uri.parse(treeUriStr)
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val afterColon = docId.substringAfter(':', docId)
            val lastPart = afterColon.substringAfterLast('/').trim()
            lastPart.ifBlank { if (docId.startsWith("primary")) "Internal Storage" else "Linked Folder" }
        }.getOrDefault("Linked Folder")
    }

    private fun collectLocalPdfsRecursive(
        dir: File,
        sourceLabel: String,
        isInternal: Boolean,
        maxDepth: Int,
        out: MutableList<LocalFileEntry>,
        seen: MutableSet<String>,
        depth: Int = 0,
    ) {
        if (depth > maxDepth || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return
        val nowMs = System.currentTimeMillis()
        for (file in files) {
            if (file.name.startsWith(".") || file.name.endsWith(".tmp")) continue
            if (file.isDirectory) {
                collectLocalPdfsRecursive(file, sourceLabel, isInternal, maxDepth, out, seen, depth + 1)
            } else if (file.name.lowercase().endsWith(".pdf")) {
                if (isInternal && PdfDownloader.isExpired(file.lastModified(), nowMs)) {
                    runCatching { file.delete() }
                    continue
                }
                val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                if (seen.add(canonical)) {
                    out.add(
                        LocalFileEntry(
                            name = cleanDisplayName(file.name, isInternal),
                            pathOrUri = file.absolutePath,
                            isDirectory = false,
                            sizeBytes = file.length(),
                            lastModified = file.lastModified(),
                            sourceLabel = sourceLabel,
                            isInternalDownloaded = isInternal,
                        ),
                    )
                }
            }
        }
    }

    private fun listSafChildren(
        treeUri: Uri,
        parentDocId: String,
        sourceLabel: String,
    ): List<LocalFileEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val items = mutableListOf<LocalFileEntry>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "PDF" else "PDF"
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
                        name.lowercase().endsWith(".pdf")
                    if (!isDir && !isPdf) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    items.add(
                        LocalFileEntry(
                            name = name,
                            pathOrUri = docUri.toString(),
                            isDirectory = isDir,
                            sizeBytes = size,
                            lastModified = modified,
                            sourceLabel = sourceLabel,
                            isSafDocument = true,
                            safTreeUri = treeUri.toString(),
                            safDocumentId = docId,
                        ),
                    )
                }
            }
        }
        return items.sortedWith(compareByDescending<LocalFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun collectSafPdfsRecursive(
        treeUri: Uri,
        documentId: String,
        sourceLabel: String,
        maxDepth: Int,
        out: MutableList<LocalFileEntry>,
        seen: MutableSet<String>,
        depth: Int = 0,
    ) {
        if (depth > maxDepth || out.size >= 300) return
        val children = listSafChildren(treeUri, documentId, sourceLabel)
        for (entry in children) {
            if (entry.isDirectory) {
                val childId = entry.safDocumentId ?: continue
                collectSafPdfsRecursive(treeUri, childId, sourceLabel, maxDepth, out, seen, depth + 1)
            } else if (seen.add(entry.pathOrUri)) {
                out.add(entry)
            }
        }
    }

    private fun cleanDisplayName(rawName: String, isInternal: Boolean): String {
        // Strip internal 12-char sha256 hash prefix like "a1b2c3d4e5f6_"
        val stripped = if (isInternal && Regex("^[0-9a-f]{12}_").containsMatchIn(rawName)) {
            rawName.substring(13)
        } else {
            rawName
        }
        return stripped.replace('_', ' ')
    }
}
