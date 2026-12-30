package com.example.data.repository

import android.net.Uri
import java.net.URLEncoder

enum class SearchEngine(val label: String, val queryPrefix: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q="),
}

object UrlUtils {
    private val allowedSchemes = setOf("http", "https")

    fun isAllowedWebUrl(raw: String): Boolean {
        val parsed = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        return scheme in allowedSchemes && !parsed.host.isNullOrBlank()
    }

    fun normalizeStrictWebUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") ||
            lower.startsWith("data:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("intent:")
        ) {
            return null
        }
        val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
        return candidate.takeIf { isAllowedWebUrl(it) }
    }

    fun resolveInputToUrl(input: String, engine: SearchEngine): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "https://nexttoppers.com"
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") ||
            lower.startsWith("data:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:")
        ) {
            return engine.queryPrefix + URLEncoder.encode(trimmed, "UTF-8")
        }
        val looksLikeDomain = !trimmed.contains(" ") &&
            (trimmed.contains(".") || lower.startsWith("http://") || lower.startsWith("https://"))
        if (looksLikeDomain) {
            val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
            if (isAllowedWebUrl(candidate)) return candidate
        }
        return engine.queryPrefix + URLEncoder.encode(trimmed, "UTF-8")
    }

    fun looksLikePdfUrl(url: String, mimeType: String? = null): Boolean {
        if (mimeType?.contains("application/pdf", ignoreCase = true) == true) return true
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
        val path = parsed.path?.lowercase() ?: return false
        if (path.endsWith(".pdf")) return true
        val query = parsed.query?.lowercase().orEmpty()
        return query.contains("format=pdf") || query.contains(".pdf&") || query.endsWith(".pdf")
    }

    fun displayHost(url: String): String {
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        return parsed?.host?.removePrefix("www.").takeIf { !it.isNullOrBlank() } ?: url
    }

    fun extractPdfFileName(url: String, contentDisposition: String? = null): String {
        if (!contentDisposition.isNullOrBlank()) {
            val regex = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
            val match = regex.find(contentDisposition)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank()) {
                return sanitizeFileName(Uri.decode(match))
            }
        }
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val last = parsed?.lastPathSegment?.takeIf { it.isNotBlank() } ?: "study_notes.pdf"
        val withExt = if (last.lowercase().endsWith(".pdf")) last else "$last.pdf"
        return sanitizeFileName(withExt)
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[^a-zA-Z0-9._\- ]"""), "_")
            .trim()
            .trimStart('.')
            .take(80)
        val safe = cleaned.ifBlank { "study_notes" }
        return if (safe.lowercase().endsWith(".pdf")) safe else "$safe.pdf"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "PDF"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format("%.1f MB", mb)
            kb >= 1.0 -> String.format("%.0f KB", kb)
            else -> "$bytes B"
        }
    }
}
