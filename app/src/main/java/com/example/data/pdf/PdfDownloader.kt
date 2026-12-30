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
)

class PdfDownloader(
    private val context: Context,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val maxFileBytes = 150L * 1024L * 1024L // 150 MB safety cap

    private fun pdfDirectory(): File {
        val dir = File(context.filesDir, "pdfs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private val defaultUserAgent =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    suspend fun download(
        rawUrl: String,
        contentDisposition: String? = null,
        cookieHeader: String? = null,
        userAgent: String? = null,
        refererHeader: String? = null,
        onProgress: (Float?) -> Unit = {},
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
                    throw IllegalStateException("PDF exceeds 150 MB limit.")
                }

                val cdHeader = contentDisposition ?: response.header("Content-Disposition")
                val friendlyName = UrlUtils.extractPdfFileName(cleanUrl, cdHeader)
                val hash = sha256Short(cleanUrl)
                val baseDir = pdfDirectory().canonicalFile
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
                val headerBytes = ByteArray(5)
                var headerRead = 0
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count == -1) break
                            if (headerRead < 5) {
                                val toCopy = minOf(5 - headerRead, count)
                                System.arraycopy(buffer, 0, headerBytes, headerRead, toCopy)
                                headerRead += toCopy
                            }
                            bytesReadTotal += count
                            if (bytesReadTotal > maxFileBytes) {
                                throw IllegalStateException("PDF exceeds 150 MB limit.")
                            }
                            output.write(buffer, 0, count)
                            if (totalBytes > 0L) {
                                onProgress((bytesReadTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            } else {
                                onProgress(null)
                            }
                        }
                        output.flush()
                    }
                }

                // Verify PDF file signature (%PDF-)
                val isPdfMagic = headerRead >= 4 &&
                    headerBytes[0] == '%'.code.toByte() &&
                    headerBytes[1] == 'P'.code.toByte() &&
                    headerBytes[2] == 'D'.code.toByte() &&
                    headerBytes[3] == 'F'.code.toByte()
                if (!isPdfMagic) {
                    tempFile.delete()
                    throw IllegalStateException("This link did not return a valid PDF document.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                DownloadedPdf(
                    file = targetFile,
                    title = friendlyName.removeSuffix(".pdf").replace('_', ' ').ifBlank { "Lecture Notes" },
                    sizeBytes = targetFile.length(),
                    sourceUrl = cleanUrl,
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
