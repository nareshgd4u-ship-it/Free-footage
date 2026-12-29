package com.example.data.local

import com.example.model.DownloadOption
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MediaType
import com.example.model.SearchPageResult
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

const val CACHE_TTL_MS: Long = 24L * 60L * 60L * 1000L // 24 hours

class FootageRepository(
    private val sceneDao: SceneDao,
    private val cacheDao: SearchCacheDao
) {
    val allScenes: Flow<List<SceneEntity>> = sceneDao.observeAllScenes()

    fun observeValidCacheCount(): Flow<Int> {
        val minTs = System.currentTimeMillis() - CACHE_TTL_MS
        return cacheDao.observeValidCacheCount(minTs)
    }

    suspend fun replaceAllScenes(lines: List<String>) {
        sceneDao.clearAllScenes()
        val entities = lines.mapIndexed { index, text ->
            SceneEntity(
                sceneNumber = index + 1,
                bengaliText = text
            )
        }
        if (entities.isNotEmpty()) {
            sceneDao.insertScenes(entities)
        }
    }

    suspend fun replaceAllScenesWithQueries(pairs: List<Pair<String, String>>) {
        sceneDao.clearAllScenes()
        val entities = pairs.mapIndexed { index, (label, query) ->
            SceneEntity(
                sceneNumber = index + 1,
                bengaliText = label,
                englishQuery = query
            )
        }
        if (entities.isNotEmpty()) {
            sceneDao.insertScenes(entities)
        }
    }

    suspend fun appendScenes(lines: List<String>) {
        if (lines.isEmpty()) return
        val existing = sceneDao.getAllScenesOnce()
        val startNum = (existing.maxOfOrNull { it.sceneNumber } ?: 0) + 1
        val entities = lines.mapIndexed { index, text ->
            SceneEntity(
                sceneNumber = startNum + index,
                bengaliText = text
            )
        }
        sceneDao.insertScenes(entities)
    }

    suspend fun appendScenesWithQueries(pairs: List<Pair<String, String>>) {
        if (pairs.isEmpty()) return
        val existing = sceneDao.getAllScenesOnce()
        val startNum = (existing.maxOfOrNull { it.sceneNumber } ?: 0) + 1
        val entities = pairs.mapIndexed { index, (label, query) ->
            SceneEntity(
                sceneNumber = startNum + index,
                bengaliText = label,
                englishQuery = query
            )
        }
        sceneDao.insertScenes(entities)
    }

    suspend fun updateEnglishQuery(sceneId: Long, query: String) {
        sceneDao.updateEnglishQuery(sceneId, query.trim())
    }

    suspend fun markSceneDone(sceneId: Long, isDone: Boolean, filename: String = "") {
        sceneDao.updateDoneStatus(sceneId, isDone, filename)
    }

    suspend fun deleteScene(sceneId: Long) {
        sceneDao.deleteScene(sceneId)
    }

    suspend fun clearAllScenes() {
        sceneDao.clearAllScenes()
    }

    suspend fun getCachedSearch(cacheKey: String): SearchPageResult? {
        val now = System.currentTimeMillis()
        val entry = cacheDao.getCacheEntry(cacheKey) ?: return null
        if (now - entry.cachedAtMillis > CACHE_TTL_MS) {
            cacheDao.purgeExpired(now - CACHE_TTL_MS)
            return null
        }
        return runCatching {
            deserializeSearchPage(entry.responseJson, entry.cachedAtMillis)
        }.getOrNull()
    }

    suspend fun putCachedSearch(cacheKey: String, items: List<MediaItem>, hasMore: Boolean) {
        val now = System.currentTimeMillis()
        val json = serializeSearchPage(items, hasMore)
        cacheDao.putCacheEntry(
            SearchCacheEntity(
                cacheKey = cacheKey,
                responseJson = json,
                cachedAtMillis = now
            )
        )
    }

    suspend fun clearAllCache() {
        cacheDao.clearAll()
    }

    private fun serializeSearchPage(items: List<MediaItem>, hasMore: Boolean): String {
        val root = JSONObject()
        root.put("hasMore", hasMore)
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("source", item.source.name)
            obj.put("type", item.type.name)
            obj.put("thumbnailUrl", item.thumbnailUrl)
            obj.put("previewUrl", item.previewUrl)
            obj.put("pageUrl", item.pageUrl)
            obj.put("creatorName", item.creatorName)
            obj.put("creatorUrl", item.creatorUrl)
            obj.put("width", item.width)
            obj.put("height", item.height)
            if (item.durationSeconds != null) {
                obj.put("durationSeconds", item.durationSeconds)
            }
            obj.put("title", item.title)

            val qArr = JSONArray()
            for (q in item.qualityOptions) {
                val qObj = JSONObject()
                qObj.put("id", q.id)
                qObj.put("label", q.label)
                qObj.put("width", q.width)
                qObj.put("height", q.height)
                qObj.put("url", q.url)
                qObj.put("extension", q.extension)
                qObj.put("isHdPreferred", q.isHdPreferred)
                qArr.put(qObj)
            }
            obj.put("qualityOptions", qArr)
            arr.put(obj)
        }
        root.put("items", arr)
        return root.toString()
    }

    private fun deserializeSearchPage(rawJson: String, cachedAtMillis: Long): SearchPageResult {
        val root = JSONObject(rawJson)
        val hasMore = root.optBoolean("hasMore", false)
        val arr = root.getJSONArray("items")
        val items = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val qArr = obj.optJSONArray("qualityOptions") ?: JSONArray()
                val options = buildList {
                    for (j in 0 until qArr.length()) {
                        val qObj = qArr.getJSONObject(j)
                        add(
                            DownloadOption(
                                id = qObj.getString("id"),
                                label = qObj.getString("label"),
                                width = qObj.optInt("width", 0),
                                height = qObj.optInt("height", 0),
                                url = qObj.getString("url"),
                                extension = qObj.optString("extension", "mp4"),
                                isHdPreferred = qObj.optBoolean("isHdPreferred", false)
                            )
                        )
                    }
                }
                add(
                    MediaItem(
                        id = obj.getString("id"),
                        source = MediaSource.valueOf(obj.getString("source")),
                        type = MediaType.valueOf(obj.getString("type")),
                        thumbnailUrl = obj.getString("thumbnailUrl"),
                        previewUrl = obj.getString("previewUrl"),
                        pageUrl = obj.getString("pageUrl"),
                        creatorName = obj.optString("creatorName", "Unknown"),
                        creatorUrl = obj.optString("creatorUrl", ""),
                        width = obj.optInt("width", 0),
                        height = obj.optInt("height", 0),
                        durationSeconds = if (obj.has("durationSeconds")) {
                            obj.optInt("durationSeconds")
                        } else {
                            null
                        },
                        qualityOptions = options,
                        title = obj.optString("title", "")
                    )
                )
            }
        }
        return SearchPageResult(
            items = items,
            hasMore = hasMore,
            fromCache = true,
            cachedAtMillis = cachedAtMillis
        )
    }
}
