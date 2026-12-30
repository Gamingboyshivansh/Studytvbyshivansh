package com.example.data.pdf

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

class PdfDocumentController(
    private val context: Context,
) : Closeable {
    private val mutex = Mutex()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private val isLowRamDevice: Boolean = runCatching {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        am == null || am.isLowRamDevice || am.memoryClass <= 128
    }.getOrDefault(false)

    private val maxRenderWidthPx: Int = if (isLowRamDevice) 1440 else 2200
    private val thumbCache = object : LruCache<Int, Bitmap>(if (isLowRamDevice) 14 else 28) {}

    var pageCount: Int = 0
        private set

    var currentSourceUri: String? = null
        private set

    suspend fun open(sourceUri: String): Result<Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                closeLocked()
                thumbCache.evictAll()

                val pfd = if (sourceUri.startsWith("content://")) {
                    context.contentResolver.openFileDescriptor(Uri.parse(sourceUri), "r")
                } else {
                    val file = File(sourceUri)
                    if (!file.exists()) {
                        throw IllegalStateException("PDF file no longer exists on device.")
                    }
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } ?: throw IllegalStateException("Could not open PDF file descriptor.")

                val pdfRenderer = PdfRenderer(pfd)
                if (pdfRenderer.pageCount <= 0) {
                    pdfRenderer.close()
                    pfd.close()
                    throw IllegalStateException("This PDF has no readable pages.")
                }

                descriptor = pfd
                renderer = pdfRenderer
                pageCount = pdfRenderer.pageCount
                currentSourceUri = sourceUri
                pageCount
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
    }

    override fun close() {
        runCatching { renderer?.close() }
        runCatching { descriptor?.close() }
        renderer = null
        descriptor = null
        pageCount = 0
        currentSourceUri = null
        thumbCache.evictAll()
    }
}
