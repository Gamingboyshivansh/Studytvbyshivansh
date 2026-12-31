package com.example.data.pdf

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

object ExternalPdfLauncher {

    /**
     * Opens a local PDF (internal file, staged file, SAF content:// URI, or readable file path)
     * in another PDF viewer app using Android's system "Open with" chooser.
     *
     * Uses FileProvider strictly scoped to filesDir/pdfs/ and cacheDir/pdf_staging/ so
     * FileUriExposedException can never occur and no broad storage permissions are required.
     */
    suspend fun openWithChooser(
        context: Context,
        sourcePathOrUri: String,
        title: String = "Open PDF with",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = sourcePathOrUri.trim()
            if (trimmed.isEmpty()) {
                throw IllegalArgumentException("No PDF file is selected.")
            }

            val shareUri: Uri = when {
                trimmed.startsWith("content://") -> Uri.parse(trimmed)
                trimmed.startsWith("https://") || trimmed.startsWith("http://") -> Uri.parse(trimmed)
                else -> {
                    val rawPath = if (trimmed.startsWith("file://")) {
                        Uri.parse(trimmed).path ?: throw IllegalArgumentException("Invalid file URI.")
                    } else {
                        trimmed
                    }
                    val file = File(rawPath).canonicalFile
                    if (!file.exists() || !file.isFile || !file.canRead()) {
                        throw IllegalStateException("PDF file is missing or unreadable.")
                    }
                    val shareableFile = ensureInProviderDirectory(context, file)
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        shareableFile,
                    )
                }
            }

            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareUri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

            val chooser = Intent.createChooser(viewIntent, title).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    putExtra(
                        Intent.EXTRA_EXCLUDE_COMPONENTS,
                        arrayOf(ComponentName(context, MainActivity::class.java)),
                    )
                }
            }

            withContext(Dispatchers.Main) {
                val pm = context.packageManager
                val candidates = pm.queryIntentActivities(viewIntent, 0)
                    .filter { it.activityInfo.packageName != context.packageName }
                if (candidates.isEmpty()) {
                    throw IllegalStateException("No other PDF viewer app found. Install Adobe, Drive, or WPS to use Open With.")
                }
                context.startActivity(chooser)
            }
        }
    }

    private fun ensureInProviderDirectory(context: Context, canonicalSource: File): File {
        val pdfsDir = File(context.filesDir, "pdfs").apply { if (!exists()) mkdirs() }.canonicalFile
        val stagingDir = File(context.cacheDir, "pdf_staging").apply { if (!exists()) mkdirs() }.canonicalFile

        if (canonicalSource.path.startsWith(pdfsDir.path + File.separator) ||
            canonicalSource.path.startsWith(stagingDir.path + File.separator)
        ) {
            return canonicalSource
        }

        // Safely copy external readable file into pdf_staging so FileProvider can grant read access
        runCatching {
            val existing = stagingDir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            if (existing.size > 2) existing.drop(2).forEach { it.delete() }
        }
        val hash = sha256Short(canonicalSource.path)
        val safeName = canonicalSource.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(64)
            .let { if (it.lowercase().endsWith(".pdf")) it else "$it.pdf" }
        val target = File(stagingDir, "${hash}_${safeName}").canonicalFile
        if (!target.path.startsWith(stagingDir.path + File.separator)) {
            throw SecurityException("Invalid PDF staging path.")
        }
        if (!target.exists() || target.length() != canonicalSource.length()) {
            val freeBytes = runCatching { stagingDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
            if (freeBytes < canonicalSource.length() + 50L * 1024L * 1024L) {
                throw IllegalStateException("Not enough free storage to prepare this large PDF for Open With.")
            }
            FileInputStream(canonicalSource).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 256 * 1024)
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
        }
        return target
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
