package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.FootageRepository
import com.example.model.ApiError
import com.example.model.DownloadOption
import com.example.model.KeyTestStatus
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MediaType
import com.example.model.OrientationFilter
import com.example.model.SearchPageResult
import com.example.model.SourceFilter
import com.example.model.extractConciseStockQuery
import com.example.model.matchesOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

const val ITEMS_PER_PAGE = 12

sealed interface RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>
    data class Failure(val error: ApiError) : RepoResult<Nothing>
}

class StockMediaRepository(
    private val context: Context,
    private val footageRepository: FootageRepository
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun buildCacheKey(
        source: SourceFilter,
        type: MediaType,
        orientation: OrientationFilter,
        query: String,
        page: Int
    ): String {
        val normalizedQuery = query.trim().lowercase()
        return "${source.name}|${type.name}|${orientation.name}|$normalizedQuery|$page"
    }

    suspend fun search(
        query: String,
        type: MediaType,
        orientation: OrientationFilter,
        sourceFilter: SourceFilter,
        page: Int,
        pexelsKey: String,
        pixabayKey: String,
        forceRefresh: Boolean = false
    ): RepoResult<SearchPageResult> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return@withContext RepoResult.Failure(ApiError.NoResults)
        }

        val initialResult = executeSearchInternal(
            query = trimmedQuery,
            type = type,
            orientation = orientation,
            sourceFilter = sourceFilter,
            page = page,
            pexelsKey = pexelsKey,
            pixabayKey = pixabayKey,
            forceRefresh = forceRefresh
        )

        // Smart retry with shorter core keywords on page 1 if a long query returns 0 hits
        if (page == 1 && initialResult is RepoResult.Failure && initialResult.error is ApiError.NoResults) {
            val words = trimmedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size >= 3) {
                val shortened = extractConciseStockQuery(trimmedQuery, maxWords = 2)
                if (shortened.isNotBlank() && !shortened.equals(trimmedQuery, ignoreCase = true)) {
                    val retryRes = executeSearchInternal(
                        query = shortened,
                        type = type,
                        orientation = orientation,
                        sourceFilter = sourceFilter,
                        page = 1,
                        pexelsKey = pexelsKey,
                        pixabayKey = pixabayKey,
                        forceRefresh = forceRefresh
                    )
                    if (retryRes is RepoResult.Success) {
                        return@withContext RepoResult.Success(
                            retryRes.data.copy(
                                effectiveQuery = shortened,
                                usedSimplifiedQuery = true
                            )
                        )
                    }
                }
            }
        }

        initialResult
    }

    private suspend fun executeSearchInternal(
        query: String,
        type: MediaType,
        orientation: OrientationFilter,
        sourceFilter: SourceFilter,
        page: Int,
        pexelsKey: String,
        pixabayKey: String,
        forceRefresh: Boolean
    ): RepoResult<SearchPageResult> {
        val cacheKey = buildCacheKey(sourceFilter, type, orientation, query, page)
        if (!forceRefresh) {
            val cached = footageRepository.getCachedSearch(cacheKey)
            if (cached != null) {
                return RepoResult.Success(cached.copy(effectiveQuery = query))
            }
        }

        if (!isNetworkAvailable()) {
            return RepoResult.Failure(ApiError.NoInternet)
        }

        val now = System.currentTimeMillis()
        return when (sourceFilter) {
            SourceFilter.PEXELS -> {
                if (pexelsKey.isBlank()) {
                    return RepoResult.Failure(ApiError.MissingKey(MediaSource.PEXELS))
                }
                when (val result = fetchPexels(query, type, orientation, page, ITEMS_PER_PAGE, pexelsKey)) {
                    is RepoResult.Failure -> result
                    is RepoResult.Success -> {
                        if (result.data.first.isEmpty() && page == 1) {
                            RepoResult.Failure(ApiError.NoResults)
                        } else {
                            footageRepository.putCachedSearch(cacheKey, result.data.first, result.data.second)
                            RepoResult.Success(
                                SearchPageResult(
                                    items = result.data.first,
                                    hasMore = result.data.second,
                                    fromCache = false,
                                    cachedAtMillis = now,
                                    effectiveQuery = query
                                )
                            )
                        }
                    }
                }
            }

            SourceFilter.PIXABAY -> {
                if (pixabayKey.isBlank()) {
                    return RepoResult.Failure(ApiError.MissingKey(MediaSource.PIXABAY))
                }
                when (val result = fetchPixabay(query, type, orientation, page, ITEMS_PER_PAGE, pixabayKey)) {
                    is RepoResult.Failure -> result
                    is RepoResult.Success -> {
                        if (result.data.first.isEmpty() && page == 1) {
                            RepoResult.Failure(ApiError.NoResults)
                        } else {
                            footageRepository.putCachedSearch(cacheKey, result.data.first, result.data.second)
                            RepoResult.Success(
                                SearchPageResult(
                                    items = result.data.first,
                                    hasMore = result.data.second,
                                    fromCache = false,
                                    cachedAtMillis = now,
                                    effectiveQuery = query
                                )
                            )
                        }
                    }
                }
            }

            SourceFilter.BOTH -> {
                val hasPexels = pexelsKey.isNotBlank()
                val hasPixabay = pixabayKey.isNotBlank()
                if (!hasPexels && !hasPixabay) {
                    return RepoResult.Failure(ApiError.MissingKey(MediaSource.PIXABAY))
                }
                coroutineScope {
                    val perSourceCount = if (hasPexels && hasPixabay) 6 else ITEMS_PER_PAGE
                    val pexelsDeferred = if (hasPexels) {
                        async {
                            fetchPexels(query, type, orientation, page, perSourceCount, pexelsKey)
                        }
                    } else null
                    val pixabayDeferred = if (hasPixabay) {
                        async {
                            fetchPixabay(query, type, orientation, page, perSourceCount, pixabayKey)
                        }
                    } else null

                    val pexelsRes = pexelsDeferred?.await()
                    val pixabayRes = pixabayDeferred?.await()

                    val partialErrors = mutableListOf<ApiError>()
                    val pexelsItems = when (pexelsRes) {
                        is RepoResult.Success -> pexelsRes.data.first
                        is RepoResult.Failure -> {
                            partialErrors.add(pexelsRes.error)
                            emptyList()
                        }
                        null -> emptyList()
                    }
                    val pixabayItems = when (pixabayRes) {
                        is RepoResult.Success -> pixabayRes.data.first
                        is RepoResult.Failure -> {
                            partialErrors.add(pixabayRes.error)
                            emptyList()
                        }
                        null -> emptyList()
                    }

                    val combined = interleave(pexelsItems, pixabayItems).take(ITEMS_PER_PAGE)
                    val hasMore = (pexelsRes as? RepoResult.Success)?.data?.second == true ||
                        (pixabayRes as? RepoResult.Success)?.data?.second == true

                    if (combined.isEmpty()) {
                        val primaryError = partialErrors.firstOrNull { it !is ApiError.NoResults }
                            ?: ApiError.NoResults
                        RepoResult.Failure(primaryError)
                    } else {
                        footageRepository.putCachedSearch(cacheKey, combined, hasMore)
                        RepoResult.Success(
                            SearchPageResult(
                                items = combined,
                                hasMore = hasMore,
                                fromCache = false,
                                cachedAtMillis = now,
                                partialErrors = partialErrors.filter { it !is ApiError.NoResults },
                                effectiveQuery = query
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun testApiKey(source: MediaSource, apiKey: String): KeyTestStatus =
        withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                return@withContext KeyTestStatus.Failed(ApiError.MissingKey(source))
            }
            if (!isNetworkAvailable()) {
                return@withContext KeyTestStatus.Failed(ApiError.NoInternet)
            }
            val result = when (source) {
                MediaSource.PEXELS -> {
                    val url = "https://api.pexels.com/v1/search".toHttpUrl().newBuilder()
                        .addQueryParameter("query", "nature")
                        .addQueryParameter("per_page", "1")
                        .build()
                    val request = Request.Builder()
                        .url(url)
                        .header("Authorization", trimmed)
                        .get()
                        .build()
                    executeForBody(request, MediaSource.PEXELS)
                }

                MediaSource.PIXABAY -> {
                    // Pixabay requires per_page >= 3
                    val url = "https://pixabay.com/api/".toHttpUrl().newBuilder()
                        .addQueryParameter("key", trimmed)
                        .addQueryParameter("q", "nature")
                        .addQueryParameter("per_page", "3")
                        .build()
                    val request = Request.Builder()
                        .url(url)
                        .get()
                        .build()
                    executeForBody(request, MediaSource.PIXABAY)
                }
            }

            when (result) {
                is RepoResult.Success -> KeyTestStatus.Valid
                is RepoResult.Failure -> KeyTestStatus.Failed(result.error)
            }
        }

    private fun fetchPexels(
        query: String,
        type: MediaType,
        orientation: OrientationFilter,
        page: Int,
        perPage: Int,
        apiKey: String
    ): RepoResult<Pair<List<MediaItem>, Boolean>> {
        val baseUrl = when (type) {
            MediaType.PHOTO -> "https://api.pexels.com/v1/search"
            MediaType.VIDEO -> "https://api.pexels.com/v1/videos/search"
        }
        val urlBuilder = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("per_page", perPage.toString())

        orientation.pexelsParam?.let { param ->
            urlBuilder.addQueryParameter("orientation", param)
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("Authorization", apiKey.trim())
            .get()
            .build()

        return when (val bodyRes = executeForBody(request, MediaSource.PEXELS)) {
            is RepoResult.Failure -> bodyRes
            is RepoResult.Success -> {
                runCatching {
                    val root = JSONObject(bodyRes.data)
                    val items = when (type) {
                        MediaType.PHOTO -> parsePexelsPhotos(root)
                        MediaType.VIDEO -> parsePexelsVideos(root)
                    }
                    val hasMore = root.has("next_page") && !root.isNull("next_page") &&
                        root.optString("next_page").isNotBlank()
                    RepoResult.Success(items to hasMore)
                }.getOrElse { ex ->
                    RepoResult.Failure(ApiError.Unknown(ex.localizedMessage ?: "Pexels parse error"))
                }
            }
        }
    }

    private fun fetchPixabay(
        query: String,
        type: MediaType,
        orientation: OrientationFilter,
        page: Int,
        targetCount: Int,
        apiKey: String
    ): RepoResult<Pair<List<MediaItem>, Boolean>> {
        val baseUrl = when (type) {
            MediaType.PHOTO -> "https://pixabay.com/api/"
            MediaType.VIDEO -> "https://pixabay.com/api/videos/"
        }
        val needsClientRatioFilter = orientation != OrientationFilter.ALL &&
            (type == MediaType.VIDEO || orientation == OrientationFilter.SQUARE)
        val requestPerPage = if (needsClientRatioFilter) {
            50
        } else {
            maxOf(3, targetCount)
        }

        val urlBuilder = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey.trim())
            .addQueryParameter("q", query)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("per_page", requestPerPage.toString())

        if (type == MediaType.PHOTO) {
            urlBuilder.addQueryParameter("image_type", "photo")
            orientation.pixabayParam?.let { param ->
                urlBuilder.addQueryParameter("orientation", param)
            }
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .build()

        return when (val bodyRes = executeForBody(request, MediaSource.PIXABAY)) {
            is RepoResult.Failure -> bodyRes
            is RepoResult.Success -> {
                runCatching {
                    val root = JSONObject(bodyRes.data)
                    val rawItems = when (type) {
                        MediaType.PHOTO -> parsePixabayPhotos(root)
                        MediaType.VIDEO -> parsePixabayVideos(root)
                    }
                    val filtered = if (needsClientRatioFilter) {
                        rawItems.filter { matchesOrientation(it.width, it.height, orientation) }
                    } else {
                        rawItems
                    }
                    val pageItems = filtered.take(targetCount)
                    val totalHits = root.optInt("totalHits", 0)
                    val hasMore = (page * requestPerPage) < totalHits || filtered.size > targetCount
                    RepoResult.Success(pageItems to hasMore)
                }.getOrElse { ex ->
                    RepoResult.Failure(ApiError.Unknown(ex.localizedMessage ?: "Pixabay parse error"))
                }
            }
        }
    }

    private fun executeForBody(request: Request, source: MediaSource): RepoResult<String> {
        return try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                val bodyString = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> RepoResult.Success(bodyString)
                    code == 401 || code == 403 -> RepoResult.Failure(ApiError.InvalidKey(source))
                    code == 400 && source == MediaSource.PIXABAY &&
                        bodyString.contains("invalid", ignoreCase = true) -> {
                        RepoResult.Failure(ApiError.InvalidKey(source))
                    }
                    code == 429 -> RepoResult.Failure(parseRateLimitError(response, source))
                    else -> {
                        val hint = bodyString.take(120).ifBlank { "HTTP $code" }
                        RepoResult.Failure(ApiError.Unknown("${source.label} ($code): $hint"))
                    }
                }
            }
        } catch (_: IOException) {
            RepoResult.Failure(ApiError.NoInternet)
        } catch (e: Exception) {
            RepoResult.Failure(ApiError.Unknown(e.localizedMessage ?: "Network error"))
        }
    }

    private fun parseRateLimitError(response: Response, source: MediaSource): ApiError.RateLimited {
        val now = System.currentTimeMillis()
        val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
        val rateReset = response.header("X-Ratelimit-Reset")?.trim()?.toLongOrNull()

        val waitSeconds = when {
            retryAfter != null && retryAfter > 0L -> retryAfter
            rateReset != null -> {
                val nowSec = now / 1000L
                val diff = if (rateReset > nowSec) rateReset - nowSec else rateReset
                diff.coerceAtLeast(10L)
            }
            else -> 60L
        }
        return ApiError.RateLimited(
            source = source,
            retryAtMillis = now + waitSeconds * 1000L,
            waitSeconds = waitSeconds
        )
    }

    private fun parsePexelsPhotos(root: JSONObject): List<MediaItem> {
        val arr = root.optJSONArray("photos") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val src = p.getJSONObject("src")
                val width = p.optInt("width", 0)
                val height = p.optInt("height", 0)
                val options = buildList {
                    val original = src.optString("original")
                    val large2x = src.optString("large2x")
                    val large = src.optString("large")
                    val medium = src.optString("medium")
                    if (large2x.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "large2x",
                                label = "HD (Large 2x)",
                                width = minOf(width, 1880),
                                height = if (width > 0) (height * minOf(width, 1880) / width) else 0,
                                url = large2x,
                                extension = "jpg",
                                isHdPreferred = true
                            )
                        )
                    }
                    if (original.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "original",
                                label = "মূল রেজোলিউশন (Original)",
                                width = width,
                                height = height,
                                url = original,
                                extension = "jpg",
                                isHdPreferred = large2x.isBlank()
                            )
                        )
                    }
                    if (large.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "large",
                                label = "স্ট্যান্ডার্ড (Large)",
                                width = minOf(width, 940),
                                height = if (width > 0) (height * minOf(width, 940) / width) else 0,
                                url = large,
                                extension = "jpg"
                            )
                        )
                    }
                    if (medium.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "medium",
                                label = "কম্প্যাক্ট (Medium)",
                                width = minOf(width, 500),
                                height = if (width > 0) (height * minOf(width, 500) / width) else 0,
                                url = medium,
                                extension = "jpg"
                            )
                        )
                    }
                }
                add(
                    MediaItem(
                        id = "pexels_p_${p.getLong("id")}",
                        source = MediaSource.PEXELS,
                        type = MediaType.PHOTO,
                        thumbnailUrl = src.optString("medium").ifBlank { src.optString("large") },
                        previewUrl = src.optString("large2x").ifBlank { src.optString("large") },
                        pageUrl = p.optString("url", "https://www.pexels.com/"),
                        creatorName = p.optString("photographer", "Pexels Creator"),
                        creatorUrl = p.optString("photographer_url", "https://www.pexels.com/"),
                        width = width,
                        height = height,
                        qualityOptions = options,
                        title = p.optString("alt", "")
                    )
                )
            }
        }
    }

    private fun parsePexelsVideos(root: JSONObject): List<MediaItem> {
        val arr = root.optJSONArray("videos") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val user = v.optJSONObject("user")
                val filesArr = v.optJSONArray("video_files") ?: JSONArray()
                val rawOptions = buildList {
                    for (j in 0 until filesArr.length()) {
                        val f = filesArr.getJSONObject(j)
                        val link = f.optString("link")
                        val fileType = f.optString("file_type", "video/mp4")
                        if (link.isBlank() || !fileType.contains("mp4", ignoreCase = true)) continue
                        val fw = f.optInt("width", 0)
                        val fh = f.optInt("height", 0)
                        val quality = f.optString("quality", "").uppercase()
                        val tag = when {
                            maxOf(fw, fh) >= 3840 -> "4K UHD"
                            maxOf(fw, fh) >= 1920 || (quality == "HD" && maxOf(fw, fh) >= 1280) -> "HD"
                            else -> "SD"
                        }
                        add(
                            DownloadOption(
                                id = "${f.optLong("id", j.toLong())}",
                                label = "$tag (${fw}×${fh})",
                                width = fw,
                                height = fh,
                                url = link,
                                extension = "mp4",
                                isHdPreferred = false
                            )
                        )
                    }
                }
                val deduped = rawOptions
                    .distinctBy { "${it.width}x${it.height}" }
                    .sortedByDescending { maxOf(it.width, it.height) }

                val preferredIdx = deduped.indexOfFirst {
                    val m = maxOf(it.width, it.height)
                    m in 1280..2048
                }.takeIf { it >= 0 } ?: 0

                val finalOptions = deduped.mapIndexed { idx, opt ->
                    opt.copy(isHdPreferred = idx == preferredIdx)
                }.sortedByDescending { it.isHdPreferred }

                val previewUrl = finalOptions.firstOrNull {
                    maxOf(it.width, it.height) in 640..1280
                }?.url ?: finalOptions.firstOrNull()?.url.orEmpty()

                if (finalOptions.isEmpty()) continue

                add(
                    MediaItem(
                        id = "pexels_v_${v.getLong("id")}",
                        source = MediaSource.PEXELS,
                        type = MediaType.VIDEO,
                        thumbnailUrl = v.optString("image", ""),
                        previewUrl = previewUrl,
                        pageUrl = v.optString("url", "https://www.pexels.com/videos/"),
                        creatorName = user?.optString("name").orEmpty().ifBlank { "Pexels Creator" },
                        creatorUrl = user?.optString("url").orEmpty().ifBlank { "https://www.pexels.com/" },
                        width = v.optInt("width", 0),
                        height = v.optInt("height", 0),
                        durationSeconds = v.optInt("duration", 0),
                        qualityOptions = finalOptions
                    )
                )
            }
        }
    }

    private fun parsePixabayPhotos(root: JSONObject): List<MediaItem> {
        val arr = root.optJSONArray("hits") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val fullW = p.optInt("imageWidth", 0)
                val fullH = p.optInt("imageHeight", 0)
                val webUrl = p.optString("webformatURL")
                val largeUrl = p.optString("largeImageURL")
                val fullHdUrl = p.optString("fullHDURL")
                val options = buildList {
                    if (largeUrl.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "large",
                                label = "HD (${minOf(fullW, 1280)}px)",
                                width = minOf(fullW, 1280),
                                height = if (fullW > 0) (fullH * minOf(fullW, 1280) / fullW) else 0,
                                url = largeUrl,
                                extension = "jpg",
                                isHdPreferred = true
                            )
                        )
                    }
                    if (fullHdUrl.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "fullhd",
                                label = "Full HD (1920px)",
                                width = fullW,
                                height = fullH,
                                url = fullHdUrl,
                                extension = "jpg",
                                isHdPreferred = largeUrl.isBlank()
                            )
                        )
                    }
                    if (webUrl.isNotBlank()) {
                        add(
                            DownloadOption(
                                id = "web",
                                label = "SD (${p.optInt("webformatWidth", 640)}×${p.optInt("webformatHeight", 0)})",
                                width = p.optInt("webformatWidth", 0),
                                height = p.optInt("webformatHeight", 0),
                                url = webUrl,
                                extension = "jpg"
                            )
                        )
                    }
                }
                val creator = p.optString("user", "Pixabay Creator")
                val userId = p.optLong("user_id", 0L)
                add(
                    MediaItem(
                        id = "pixabay_p_${p.getLong("id")}",
                        source = MediaSource.PIXABAY,
                        type = MediaType.PHOTO,
                        thumbnailUrl = webUrl.ifBlank { p.optString("previewURL") },
                        previewUrl = largeUrl.ifBlank { webUrl },
                        pageUrl = p.optString("pageURL", "https://pixabay.com/"),
                        creatorName = creator,
                        creatorUrl = if (userId > 0L) "https://pixabay.com/users/$creator-$userId/" else "https://pixabay.com/",
                        width = fullW,
                        height = fullH,
                        qualityOptions = options,
                        title = p.optString("tags", "")
                    )
                )
            }
        }
    }

    private fun parsePixabayVideos(root: JSONObject): List<MediaItem> {
        val arr = root.optJSONArray("hits") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val videosObj = v.optJSONObject("videos") ?: continue
                val tierOrder = listOf(
                    "large" to "HD / Large",
                    "medium" to "HD / Medium",
                    "small" to "SD / Small",
                    "tiny" to "Tiny"
                )
                val options = buildList {
                    for ((tierKey, tierLabel) in tierOrder) {
                        val tier = videosObj.optJSONObject(tierKey) ?: continue
                        val url = tier.optString("url")
                        val tw = tier.optInt("width", 0)
                        val th = tier.optInt("height", 0)
                        if (url.isBlank()) continue
                        add(
                            DownloadOption(
                                id = tierKey,
                                label = "$tierLabel (${tw}×${th})",
                                width = tw,
                                height = th,
                                url = url,
                                extension = "mp4",
                                isHdPreferred = tierKey == "large" || tierKey == "medium"
                            )
                        )
                    }
                }
                if (options.isEmpty()) continue
                val preferredIdx = options.indexOfFirst { it.id == "large" }
                    .takeIf { it >= 0 }
                    ?: options.indexOfFirst { it.id == "medium" }.takeIf { it >= 0 }
                    ?: 0
                val finalOptions = options.mapIndexed { idx, opt ->
                    opt.copy(isHdPreferred = idx == preferredIdx)
                }

                val best = finalOptions.first()
                val thumb = videosObj.optJSONObject("medium")?.optString("thumbnail")
                    .orEmpty()
                    .ifBlank { videosObj.optJSONObject("small")?.optString("thumbnail").orEmpty() }
                    .ifBlank { videosObj.optJSONObject("tiny")?.optString("thumbnail").orEmpty() }
                val preview = videosObj.optJSONObject("small")?.optString("url")
                    .orEmpty()
                    .ifBlank { videosObj.optJSONObject("medium")?.optString("url").orEmpty() }
                    .ifBlank { best.url }
                val creator = v.optString("user", "Pixabay Creator")
                val userId = v.optLong("user_id", 0L)
                add(
                    MediaItem(
                        id = "pixabay_v_${v.getLong("id")}",
                        source = MediaSource.PIXABAY,
                        type = MediaType.VIDEO,
                        thumbnailUrl = thumb,
                        previewUrl = preview,
                        pageUrl = v.optString("pageURL", "https://pixabay.com/videos/"),
                        creatorName = creator,
                        creatorUrl = if (userId > 0L) "https://pixabay.com/users/$creator-$userId/" else "https://pixabay.com/",
                        width = best.width,
                        height = best.height,
                        durationSeconds = v.optInt("duration", 0),
                        qualityOptions = finalOptions,
                        title = v.optString("tags", "")
                    )
                )
            }
        }
    }

    private fun <T> interleave(first: List<T>, second: List<T>): List<T> {
        val result = mutableListOf<T>()
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) result.add(first[i])
            if (i < second.size) result.add(second[i])
        }
        return result
    }
}
