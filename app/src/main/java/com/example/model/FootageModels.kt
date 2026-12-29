package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class AppTab {
    SCRIPT,
    SEARCH,
    SETTINGS
}

enum class MediaSource(val label: String, val slug: String) {
    PEXELS("Pexels", "pexels"),
    PIXABAY("Pixabay", "pixabay")
}

enum class SourceFilter {
    PEXELS,
    PIXABAY,
    BOTH
}

enum class MediaType {
    VIDEO,
    PHOTO
}

enum class OrientationFilter(val pexelsParam: String, val pixabayParam: String) {
    LANDSCAPE("landscape", "horizontal"),
    PORTRAIT("portrait", "vertical"),
    SQUARE("square", "all")
}

enum class ThemeMode {
    LIGHT,
    DARK
}

data class DownloadOption(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val url: String,
    val extension: String,
    val isHdPreferred: Boolean = false
)

data class MediaItem(
    val id: String,
    val source: MediaSource,
    val type: MediaType,
    val thumbnailUrl: String,
    val previewUrl: String,
    val pageUrl: String,
    val creatorName: String,
    val creatorUrl: String,
    val width: Int,
    val height: Int,
    val durationSeconds: Int? = null,
    val qualityOptions: List<DownloadOption> = emptyList(),
    val title: String = ""
)

data class SearchPageResult(
    val items: List<MediaItem>,
    val hasMore: Boolean,
    val fromCache: Boolean,
    val cachedAtMillis: Long,
    val partialErrors: List<ApiError> = emptyList()
)

sealed interface ApiError {
    data class InvalidKey(val source: MediaSource) : ApiError
    data class MissingKey(val source: MediaSource) : ApiError
    data class RateLimited(
        val source: MediaSource,
        val retryAtMillis: Long,
        val waitSeconds: Long
    ) : ApiError
    data object NoInternet : ApiError
    data object NoResults : ApiError
    data class Unknown(val message: String) : ApiError
}

sealed interface KeyTestStatus {
    data object Idle : KeyTestStatus
    data object Testing : KeyTestStatus
    data object Valid : KeyTestStatus
    data class Failed(val error: ApiError) : KeyTestStatus
}

data class DownloadFallbackInfo(
    val item: MediaItem,
    val option: DownloadOption,
    val filename: String,
    val reason: String
)

fun Int.toBengaliDigits(): String = toString().toBengaliDigits()

fun String.toBengaliDigits(): String {
    val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '0'..'9') {
            sb.append(bnDigits[ch - '0'])
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) {
        "${mins.toBengaliDigits()}:${secs.toString().padStart(2, '0').toBengaliDigits()}"
    } else {
        "0:${secs.toString().padStart(2, '0').toBengaliDigits()}"
    }
}

fun formatRetryWaitBengali(waitSeconds: Long, retryAtMillis: Long): String {
    val safeSec = waitSeconds.coerceAtLeast(1L)
    val durationText = when {
        safeSec < 60L -> "${safeSec.toString().toBengaliDigits()} সেকেন্ড"
        safeSec % 60L == 0L -> "${(safeSec / 60L).toString().toBengaliDigits()} মিনিট"
        else -> {
            val m = safeSec / 60L
            val s = safeSec % 60L
            "${m.toString().toBengaliDigits()} মিনিট ${s.toString().toBengaliDigits()} সেকেন্ড"
        }
    }
    val clock = SimpleDateFormat("hh:mm a", Locale.US).format(Date(retryAtMillis))
    return "$durationText (সময় আনুমানিক $clock)"
}

/**
 * Splits a Bengali script into ordered scene lines using newlines and Bengali full stop (।).
 */
fun splitScriptIntoScenes(rawText: String): List<String> {
    if (rawText.isBlank()) return emptyList()
    return rawText
        .replace("\r\n", "\n")
        .split('\n')
        .flatMap { line ->
            // Split each line by Bengali dari (।) while preserving clean trimmed phrases
            line.split('।')
        }
        .map { segment ->
            segment
                .replace(Regex("^[\\s\\-•*\\d০-৯.)]+"), "")
                .trim()
        }
        .filter { it.isNotBlank() }
}

/**
 * Client-side orientation filter (used for Pixabay video results and square matching).
 */
fun matchesOrientation(width: Int, height: Int, orientation: OrientationFilter): Boolean {
    if (width <= 0 || height <= 0) return true
    return when (orientation) {
        OrientationFilter.LANDSCAPE -> width > height
        OrientationFilter.PORTRAIT -> height > width
        OrientationFilter.SQUARE -> {
            val diffRatio = abs(width - height).toDouble() / max(width, height).toDouble()
            diffRatio <= 0.12
        }
    }
}

/**
 * Builds deterministic download filename: scene number + short keyword + source + extension.
 */
fun buildDownloadFilename(
    sceneNumber: Int?,
    keyword: String,
    source: MediaSource,
    extension: String
): String {
    val cleanScene = if (sceneNumber != null && sceneNumber > 0) {
        "scene_${sceneNumber}"
    } else {
        "clip"
    }
    val cleanKeyword = keyword
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(24)
        .ifBlank { "footage" }
    val cleanExt = extension.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
    return "${cleanScene}_${cleanKeyword}_${source.slug}.$cleanExt"
}
