package com.example.data.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

sealed interface PdfOpenResult {
    data class NativeReady(
        val pageCount: Int,
        val localFilePath: String,
        val fileSizeBytes: Long,
    ) : PdfOpenResult

    data class FallbackRequired(
        val localFilePath: String,
        val fileSizeBytes: Long,
        val reason: String,
    ) : PdfOpenResult
}

internal fun findPdfHeaderOffset(bytes: ByteArray, length: Int): Int {
    val limit = minOf(length, bytes.size) - 4
    if (limit < 0) return -1
    for (i in 0..limit) {
        if (bytes[i] == '%'.code.toByte() &&
            bytes[i + 1] == 'P'.code.toByte() &&
            bytes[i + 2] == 'D'.code.toByte() &&
            bytes[i + 3] == 'F'.code.toByte()
        ) {
            return i
        }
    }
    return -1
}

class PdfDocumentController(
    private val context: Context,
) : Closeable {
    private val mutex = Mutex()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private val isLowRamDevice: Boolean = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am == null || am.isLowRamDevice || am.memoryClass <= 128
    }.getOrDefault(false)

    private val maxRenderWidthPx: Int = if (isLowRamDevice) 1440 else 2200
    private val thumbCache = object : LruCache<Int, Bitmap>(if (isLowRamDevice) 14 else 28) {}

    var pageCount: Int = 0
        private set

    var currentSourceUri: String? = null
        private set

    var currentLocalFilePath: String? = null
        private set

    private fun stagingDirectory(): File {
        val dir = File(context.cacheDir, "pdf_staging")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Always resolves any content://, file://, or local path into a real seekable local File
     * (stripping any leading bytes before %PDF- per spec), then attempts native PdfRenderer.
     * If native PdfRenderer returns 0 pages or throws on a valid PDF (e.g., owner-encrypted
     * coaching PDFs or stubbed emulator PdfRenderer), returns FallbackRequired so the UI can
     * open the built-in Compatibility Reader immediately instead of failing with a dead end.
     */
    suspend fun open(sourceUri: String): Result<PdfOpenResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                closeLocked()
                thumbCache.evictAll()

                val trimmed = sourceUri.trim()

                // Zero-copy fast path for content:// PDFs (instant open, 0 extra disk space for 100 MB+ books)
                if (trimmed.startsWith("content://")) {
                    val uri = Uri.parse(trimmed)
                    var directPfd: ParcelFileDescriptor? = null
                    var directRenderer: PdfRenderer? = null
                    try {
                        directPfd = context.contentResolver.openFileDescriptor(uri, "r")
                        if (directPfd != null) {
                            val size = directPfd.statSize.coerceAtLeast(0L)
                            directRenderer = PdfRenderer(directPfd)
                            val count = directRenderer.pageCount
                            if (count > 0) {
                                directRenderer.openPage(0).use { /* ok */ }
                                descriptor = directPfd
                                renderer = directRenderer
                                pageCount = count
                                currentSourceUri = sourceUri
                                currentLocalFilePath = null
                                return@runCatching PdfOpenResult.NativeReady(
                                    pageCount = count,
                                    localFilePath = sourceUri,
                                    fileSizeBytes = size,
                                )
                            }
                        }
                    } catch (_: Throwable) {
                        // Fall through cleanly to staged seekable copy + Compatibility Reader
                    }
                    runCatching { directRenderer?.close() }
                    runCatching { directPfd?.close() }
                }

                val localFile = stageToSeekableFile(sourceUri)
                if (!localFile.exists() || localFile.length() < 16L) {
                    throw IllegalStateException("PDF file is empty or unreadable.")
                }

                // Verify %PDF- signature exists in the first 1024 bytes
                val header = ByteArray(1024)
                val headerRead = FileInputStream(localFile).use { it.read(header) }
                if (headerRead <= 0 || findPdfHeaderOffset(header, headerRead) < 0) {
                    throw IllegalStateException("This file does not appear to be a valid PDF document.")
                }

                currentSourceUri = sourceUri
                currentLocalFilePath = localFile.absolutePath

                var pfd: ParcelFileDescriptor? = null
                var pdfRenderer: PdfRenderer? = null
                try {
                    pfd = ParcelFileDescriptor.open(localFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    pdfRenderer = PdfRenderer(pfd)
                    val count = pdfRenderer.pageCount
                    if (count <= 0) {
                        pdfRenderer.close()
                        pfd.close()
                        return@runCatching PdfOpenResult.FallbackRequired(
                            localFilePath = localFile.absolutePath,
                            fileSizeBytes = localFile.length(),
                            reason = "Native renderer reported 0 pages. Switched to Compatibility Reader.",
                        )
                    }
                    // Smoke-test opening page 0 to catch broken PDFs early
                    pdfRenderer.openPage(0).use { /* ok */ }

                    descriptor = pfd
                    renderer = pdfRenderer
                    pageCount = count
                    PdfOpenResult.NativeReady(
                        pageCount = count,
                        localFilePath = localFile.absolutePath,
                        fileSizeBytes = localFile.length(),
                    )
                } catch (err: Throwable) {
                    runCatching { pdfRenderer?.close() }
                    runCatching { pfd?.close() }
                    PdfOpenResult.FallbackRequired(
                        localFilePath = localFile.absolutePath,
                        fileSizeBytes = localFile.length(),
                        reason = err.message ?: "Native renderer could not decode this PDF.",
                    )
                }
            }
        }
    }

    private fun stageToSeekableFile(sourceUri: String): File {
        val trimmed = sourceUri.trim()
        val stagingDir = stagingDirectory().canonicalFile

        val isContentUri = trimmed.startsWith("content://")
        val isFileUri = trimmed.startsWith("file://")

        if (!isContentUri && !isFileUri) {
            val direct = File(trimmed)
            if (!direct.exists()) {
                throw IllegalStateException("PDF file no longer exists on device.")
            }
            // If leading garbage precedes %PDF-, copy from %PDF- into staging
            val probe = ByteArray(1024)
            val n = FileInputStream(direct).use { it.read(probe) }
            val offset = if (n > 0) findPdfHeaderOffset(probe, n) else -1
            if (offset == 0) {
                return direct
            }
            if (offset > 0) {
                pruneStagingDir(stagingDir)
                val staged = File(stagingDir, "${sha256Short(trimmed)}.pdf").canonicalFile
                if (!staged.path.startsWith(stagingDir.path + File.separator)) {
                    throw SecurityException("Invalid PDF staging path.")
                }
                FileInputStream(direct).use { input ->
                    if (input.skip(offset.toLong()) != offset.toLong()) {
                        // Fall back cleanly if skip was short
                    }
                    FileOutputStream(staged).use { output ->
                        input.copyTo(output, bufferSize = 256 * 1024)
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                return staged
            }
            return direct
        }

        // Copy content:// or file:// stream into a real seekable file
        pruneStagingDir(stagingDir)
        val uri = Uri.parse(trimmed)
        val staged = File(stagingDir, "${sha256Short(trimmed)}.pdf").canonicalFile
        if (!staged.path.startsWith(stagingDir.path + File.separator)) {
            throw SecurityException("Invalid PDF staging path.")
        }

        val freeBytes = runCatching { stagingDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
        if (freeBytes < 120L * 1024L * 1024L) {
            throw IllegalStateException(
                "Low device storage (${freeBytes / (1024 * 1024)} MB free). Use Open With to read large PDFs without copying.",
            )
        }

        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not read selected PDF file.")

        val temp = File(stagingDir, "${sha256Short(trimmed)}.tmp").canonicalFile
        var totalWritten = 0L
        val preamble = ByteArray(1024)
        var preambleLen = 0
        var headerFound = false

        try {
            inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val count = input.read(buf)
                        if (count == -1) break
                        if (!headerFound) {
                            val spaceLeft = preamble.size - preambleLen
                            val toCopy = minOf(spaceLeft, count)
                            if (toCopy > 0) {
                                System.arraycopy(buf, 0, preamble, preambleLen, toCopy)
                                preambleLen += toCopy
                            }
                            val off = findPdfHeaderOffset(preamble, preambleLen)
                            if (off >= 0) {
                                headerFound = true
                                val writeLen = preambleLen - off
                                if (writeLen > 0) {
                                    output.write(preamble, off, writeLen)
                                    totalWritten += writeLen
                                }
                                val remLen = count - toCopy
                                if (remLen > 0) {
                                    output.write(buf, toCopy, remLen)
                                    totalWritten += remLen
                                }
                            } else if (preambleLen >= preamble.size) {
                                // Not starting with PDF header; write raw so caller shows clean error
                                output.write(preamble, 0, preambleLen)
                                totalWritten += preambleLen
                                val remLen = count - toCopy
                                if (remLen > 0) {
                                    output.write(buf, toCopy, remLen)
                                    totalWritten += remLen
                                }
                                headerFound = true
                            }
                        } else {
                            output.write(buf, 0, count)
                            totalWritten += count
                        }
                        if (totalWritten > 1024L * 1024L * 1024L) {
                            throw IllegalStateException("PDF exceeds 1 GB limit.")
                        }
                    }
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
        } catch (err: Throwable) {
            runCatching { temp.delete() }
            throw err
        }

        if (totalWritten <= 0L) {
            runCatching { temp.delete() }
            throw IllegalStateException("Selected PDF file is empty.")
        }
        if (staged.exists()) staged.delete()
        if (!temp.renameTo(staged)) {
            temp.copyTo(staged, overwrite = true)
            temp.delete()
        }
        return staged
    }

    private fun pruneStagingDir(dir: File) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            // Keep at most 2 staged files so 100 MB+ PDFs never fill Fire Stick / phone cache
            if (files.size > 2) {
                files.drop(2).forEach { it.delete() }
            }
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        rotationDegrees: Int = 0,
    ): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val r = renderer ?: return@withLock null
            if (pageIndex < 0 || pageIndex >= r.pageCount) return@withLock null
            runCatching {
                r.openPage(pageIndex).use { page ->
                    val clampedWidth = targetWidthPx.coerceIn(480, maxRenderWidthPx)
                    val isQuarterTurn = (rotationDegrees % 180) != 0
                    val baseW = if (isQuarterTurn) page.height else page.width
                    val baseH = if (isQuarterTurn) page.width else page.height
                    val ratio = baseH.toFloat() / baseW.coerceAtLeast(1).toFloat()
                    val renderWidth = clampedWidth
                    val renderHeight = (renderWidth * ratio).toInt().coerceIn(200, if (isLowRamDevice) 2200 else 3200)

                    val rawBitmap = Bitmap.createBitmap(
                        if (isQuarterTurn) renderHeight else renderWidth,
                        if (isQuarterTurn) renderWidth else renderHeight,
                        Bitmap.Config.ARGB_8888,
                    )
                    val canvas = Canvas(rawBitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(rawBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    if (rotationDegrees % 360 == 0) {
                        rawBitmap
                    } else {
                        val matrix = android.graphics.Matrix().apply {
                            postRotate((rotationDegrees % 360).toFloat())
                        }
                        val rotated = Bitmap.createBitmap(
                            rawBitmap,
                            0,
                            0,
                            rawBitmap.width,
                            rawBitmap.height,
                            matrix,
                            true,
                        )
                        if (rotated != rawBitmap) rawBitmap.recycle()
                        rotated
                    }
                }
            }.getOrNull()
        }
    }

    suspend fun renderThumbnail(pageIndex: Int, widthPx: Int = 180): Bitmap? =
        withContext(Dispatchers.IO) {
            thumbCache.get(pageIndex)?.let { cached ->
                if (!cached.isRecycled) return@withContext cached
            }
            mutex.withLock {
                thumbCache.get(pageIndex)?.let { cached ->
                    if (!cached.isRecycled) return@withLock cached
                }
                val r = renderer ?: return@withLock null
                if (pageIndex < 0 || pageIndex >= r.pageCount) return@withLock null
                runCatching {
                    r.openPage(pageIndex).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = widthPx.coerceIn(100, if (isLowRamDevice) 160 else 240)
                        val h = (w * ratio).toInt().coerceIn(120, 320)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        thumbCache.put(pageIndex, bmp)
                        bmp
                    }
                }.getOrNull()
            }
        }

    private fun closeLocked() {
        runCatching { renderer?.close() }
        runCatching { descriptor?.close() }
        renderer = null
        descriptor = null
        pageCount = 0
        currentSourceUri = null
        currentLocalFilePath = null
    }

    fun evictThumbnails() {
        runCatching { thumbCache.evictAll() }
    }

    override fun close() {
        runCatching { renderer?.close() }
        runCatching { descriptor?.close() }
        renderer = null
        descriptor = null
        pageCount = 0
        currentSourceUri = null
        currentLocalFilePath = null
        thumbCache.evictAll()
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
