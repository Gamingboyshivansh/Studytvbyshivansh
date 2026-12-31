package com.example.data.pdf

import android.content.Context
import com.example.data.repository.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class DownloadedPdf(
    val file: File,
    val title: String,
    val sizeBytes: Long,
    val sourceUrl: String,
    val reusedFromCache: Boolean = false,
)

class PdfDownloader(
    private val context: Context,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val maxFileBytes = 1024L * 1024L * 1024L // 1 GB safety cap
    private val minFreeSpaceCushionBytes = 100L * 1024L * 1024L // Keep 100 MB free on device

    companion object {
        const val DOWNLOAD_TTL_MS: Long = 48L * 60L * 60L * 1000L // 48 hours
        private const val STALE_TEMP_TTL_MS: Long = 60L * 60L * 1000L // 1 hour

        fun isExpired(lastActiveMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
            if (lastActiveMs <= 0L) return false
            return (nowMs - lastActiveMs) >= DOWNLOAD_TTL_MS
        }

        fun remainingTtlMs(lastActiveMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
            if (lastActiveMs <= 0L) return DOWNLOAD_TTL_MS
            val elapsed = (nowMs - lastActiveMs).coerceAtLeast(0L)
            return (DOWNLOAD_TTL_MS - elapsed).coerceAtLeast(0L)
        }

        fun formatRemainingTtl(lastActiveMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            val remaining = remainingTtlMs(lastActiveMs, nowMs)
            if (remaining <= 0L) return "Expired"
            val totalMinutes = remaining / 60_000L
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return when {
                hours > 0L -> "Deletes in ${hours}h ${minutes}m"
                minutes > 0L -> "Deletes in ${minutes}m"
                else -> "Deletes soon"
            }
        }
    }

    private fun pdfDirectory(): File {
        val dir = File(context.filesDir, "pdfs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private val defaultUserAgent =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    /**
     * Checks if a valid, non-expired downloaded PDF already exists locally for [rawUrl].
     * If found and still valid, resets its 48-hour expiry timer and returns it.
     * If expired, deletes it and returns null.
     */
    suspend fun findCachedByUrl(
        rawUrl: String,
        nowMs: Long = System.currentTimeMillis(),
    ): DownloadedPdf? = withContext(Dispatchers.IO) {
        val cleanUrl = UrlUtils.normalizeStrictWebUrl(rawUrl) ?: return@withContext null
        val hash = sha256Short(cleanUrl)
        val prefix = "${hash}_"
        val baseDir = pdfDirectory().canonicalFile
        val matches = baseDir.listFiles { f ->
            f.isFile && f.name.startsWith(prefix) && f.name.lowercase().endsWith(".pdf")
        }?.sortedByDescending { it.lastModified() }.orEmpty()

        for (candidate in matches) {
            val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: continue
            if (!canonical.path.startsWith(baseDir.path + File.separator)) continue
            if (canonical.length() < 16L || isExpired(canonical.lastModified(), nowMs)) {
                runCatching { canonical.delete() }
                continue
            }
            // Reset 48-hour auto-delete timer on reuse
            runCatching { canonical.setLastModified(nowMs) }
            val friendlyName = canonical.name.removePrefix(prefix)
            return@withContext DownloadedPdf(
                file = canonical,
                title = friendlyName.removeSuffix(".pdf").replace('_', ' ').ifBlank { "Lecture Notes" },
                sizeBytes = canonical.length(),
                sourceUrl = cleanUrl,
                reusedFromCache = true,
            )
        }
        null
    }

    /**
     * Resets the 48-hour auto-delete timer for an internal downloaded PDF.
     */
    fun touchInternalFile(path: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return runCatching {
            val baseDir = pdfDirectory().canonicalFile
            val candidate = File(path).canonicalFile
            if (candidate.path.startsWith(baseDir.path + File.separator) && candidate.isFile) {
                candidate.setLastModified(nowMs)
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Deletes all internal downloaded PDFs older than 48 hours (and stale .tmp files older than 1 hour).
     * Returns canonical paths of deleted PDF files.
     */
    suspend fun purgeExpiredInternalFiles(
        protectedPaths: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> = withContext(Dispatchers.IO) {
        val deleted = mutableListOf<String>()
        val baseDir = pdfDirectory().canonicalFile
        val protectedCanonical = protectedPaths.mapNotNull {
            runCatching { File(it).canonicalPath }.getOrNull()
        }.toSet()
        val files = runCatching { baseDir.listFiles() }.getOrNull() ?: return@withContext deleted
        for (file in files) {
            if (!file.isFile) continue
            val canonical = runCatching { file.canonicalFile }.getOrNull() ?: continue
            if (!canonical.path.startsWith(baseDir.path + File.separator)) continue
            if (canonical.path in protectedCanonical) continue
            val lower = canonical.name.lowercase()
            when {
                lower.endsWith(".tmp") -> {
                    if ((nowMs - canonical.lastModified()) >= STALE_TEMP_TTL_MS) {
                        runCatching { canonical.delete() }
                    }
                }
                lower.endsWith(".pdf") -> {
                    if (isExpired(canonical.lastModified(), nowMs)) {
                        if (runCatching { canonical.delete() }.getOrDefault(false)) {
                            deleted.add(canonical.path)
                        }
                    }
                }
            }
        }
        deleted
    }

    suspend fun download(
        rawUrl: String,
        contentDisposition: String? = null,
        cookieHeader: String? = null,
        userAgent: String? = null,
        refererHeader: String? = null,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Result<DownloadedPdf> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = UrlUtils.normalizeStrictWebUrl(rawUrl)
                ?: throw IllegalArgumentException("Only valid http/https PDF URLs are supported.")

            val requestBuilder = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "application/pdf,application/octet-stream;q=0.9,*/*;q=0.8")
                .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: defaultUserAgent)
            if (!cookieHeader.isNullOrBlank()) {
                requestBuilder.header("Cookie", cookieHeader)
            }
            if (!refererHeader.isNullOrBlank() && UrlUtils.isAllowedWebUrl(refererHeader)) {
                requestBuilder.header("Referer", refererHeader)
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server returned HTTP ${response.code}")
                }
                val body = response.body
                    ?: throw IllegalStateException("Empty response from server.")
                val totalBytes = body.contentLength()
                if (totalBytes > maxFileBytes) {
                    throw IllegalStateException("PDF exceeds 1 GB limit.")
                }

                val cdHeader = contentDisposition ?: response.header("Content-Disposition")
                val friendlyName = UrlUtils.extractPdfFileName(cleanUrl, cdHeader)
                val hash = sha256Short(cleanUrl)
                val baseDir = pdfDirectory().canonicalFile
                val freeBytes = runCatching { baseDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
                val requiredFree = if (totalBytes > 0L) {
                    totalBytes + minFreeSpaceCushionBytes
                } else {
                    150L * 1024L * 1024L
                }
                if (freeBytes < requiredFree) {
                    val needLabel = if (totalBytes > 0L) UrlUtils.formatBytes(totalBytes) else "this PDF"
                    throw IllegalStateException(
                        "Not enough free storage for $needLabel (${UrlUtils.formatBytes(freeBytes)} free). Delete old files or use Open With.",
                    )
                }

                val targetFile = File(baseDir, "${hash}_${friendlyName}").canonicalFile
                // Enforce strict directory confinement
                if (!targetFile.path.startsWith(baseDir.path + File.separator)) {
                    throw SecurityException("Invalid PDF destination path.")
                }

                val tempFile = File(baseDir, "${hash}_download.tmp").canonicalFile
                if (!tempFile.path.startsWith(baseDir.path + File.separator)) {
                    throw SecurityException("Invalid temporary file path.")
                }

                var bytesReadTotal = 0L
                val preambleCheck = ByteArray(1024)
                var preambleLen = 0
                var pdfOffset = -1
                var foundHeader = false
                var lastProgressAtMs = 0L

                try {
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count == -1) break
                                if (!foundHeader) {
                                    val spaceLeft = preambleCheck.size - preambleLen
                                    val toCopy = minOf(spaceLeft, count)
                                    if (toCopy > 0) {
                                        System.arraycopy(buffer, 0, preambleCheck, preambleLen, toCopy)
                                        preambleLen += toCopy
                                    }
                                    pdfOffset = findPdfHeaderOffset(preambleCheck, preambleLen)
                                    if (pdfOffset >= 0) {
                                        foundHeader = true
                                        val writeLen = preambleLen - pdfOffset
                                        if (writeLen > 0) {
                                            output.write(preambleCheck, pdfOffset, writeLen)
                                            bytesReadTotal += writeLen
                                        }
                                        val remainderStart = toCopy
                                        val remainderLen = count - remainderStart
                                        if (remainderLen > 0) {
                                            output.write(buffer, remainderStart, remainderLen)
                                            bytesReadTotal += remainderLen
                                        }
                                    } else if (preambleLen >= preambleCheck.size) {
                                        break
                                    }
                                } else {
                                    bytesReadTotal += count
                                    if (bytesReadTotal > maxFileBytes) {
                                        throw IllegalStateException("PDF exceeds 1 GB limit.")
                                    }
                                    output.write(buffer, 0, count)
                                }
                                val now = System.currentTimeMillis()
                                if (now - lastProgressAtMs >= 120L) {
                                    lastProgressAtMs = now
                                    onProgress(bytesReadTotal, totalBytes)
                                }
                            }
                            output.flush()
                            runCatching { output.fd.sync() }
                        }
                    }
                } catch (err: Throwable) {
                    runCatching { tempFile.delete() }
                    throw err
                }

                onProgress(bytesReadTotal, totalBytes)

                if (!foundHeader || bytesReadTotal < 16L) {
                    runCatching { tempFile.delete() }
                    throw IllegalStateException("This link did not return a valid PDF document.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                // Explicitly start the 48-hour expiry timer from completion time
                runCatching { targetFile.setLastModified(System.currentTimeMillis()) }

                DownloadedPdf(
                    file = targetFile,
                    title = friendlyName.removeSuffix(".pdf").replace('_', ' ').ifBlank { "Lecture Notes" },
                    sizeBytes = targetFile.length(),
                    sourceUrl = cleanUrl,
                    reusedFromCache = false,
                )
            }
        }
    }

    fun deleteInternalFile(path: String) {
        runCatching {
            val baseDir = pdfDirectory().canonicalFile
            val candidate = File(path).canonicalFile
            if (candidate.path.startsWith(baseDir.path + File.separator) && candidate.exists()) {
                candidate.delete()
            }
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
