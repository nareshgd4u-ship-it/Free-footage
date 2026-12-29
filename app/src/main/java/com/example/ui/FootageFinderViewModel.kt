package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadHelper
import com.example.data.download.DownloadStartResult
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.FootageRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.SceneEntity
import com.example.data.remote.GeminiKeywordRepository
import com.example.data.remote.GeminiResult
import com.example.data.remote.RepoResult
import com.example.data.remote.StockMediaRepository
import com.example.model.ApiError
import com.example.model.AppTab
import com.example.model.DownloadFallbackInfo
import com.example.model.DownloadOption
import com.example.model.KeyTestStatus
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MediaType
import com.example.model.OrientationFilter
import com.example.model.SourceFilter
import com.example.model.ThemeMode
import com.example.model.buildDownloadFilename
import com.example.model.splitScriptIntoScenes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val activeSceneId: Long? = null,
    val activeSceneNumber: Int? = null,
    val activeSceneText: String = "",
    val query: String = "",
    val mediaType: MediaType = MediaType.VIDEO,
    val orientation: OrientationFilter = OrientationFilter.LANDSCAPE,
    val sourceFilter: SourceFilter = SourceFilter.BOTH,
    val items: List<MediaItem> = emptyList(),
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long = 0L,
    val hasSearchedOnce: Boolean = false,
    val error: ApiError? = null,
    val partialErrors: List<ApiError> = emptyList()
)

data class ScriptUiState(
    val inputText: String = "",
    val isGeneratingAll: Boolean = false,
    val generatingSceneIds: Set<Long> = emptySet(),
    val failedSceneIds: Set<Long> = emptySet(),
    val aiNoticeError: String? = null,
    val scriptError: String? = null
)

data class SettingsUiState(
    val pexelsTestStatus: KeyTestStatus = KeyTestStatus.Idle,
    val pixabayTestStatus: KeyTestStatus = KeyTestStatus.Idle
)

class FootageFinderViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val preferencesRepo = PreferencesRepository(application)
    private val footageRepo = FootageRepository(database.sceneDao(), database.searchCacheDao())
    private val geminiRepo = GeminiKeywordRepository()
    private val stockRepo = StockMediaRepository(application, footageRepo)

    val preferences: StateFlow<AppPreferences> = preferencesRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppPreferences()
        )

    val scenes: StateFlow<List<SceneEntity>> = footageRepo.allScenes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val cacheCount: StateFlow<Int> = footageRepo.observeValidCacheCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val _currentTab = MutableStateFlow(AppTab.SCRIPT)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _scriptState = MutableStateFlow(ScriptUiState())
    val scriptState: StateFlow<ScriptUiState> = _scriptState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _settingsState = MutableStateFlow(SettingsUiState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _previewItem = MutableStateFlow<MediaItem?>(null)
    val previewItem: StateFlow<MediaItem?> = _previewItem.asStateFlow()

    private val _downloadItem = MutableStateFlow<MediaItem?>(null)
    val downloadItem: StateFlow<MediaItem?> = _downloadItem.asStateFlow()

    private val _downloadFallback = MutableStateFlow<DownloadFallbackInfo?>(null)
    val downloadFallback: StateFlow<DownloadFallbackInfo?> = _downloadFallback.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun toggleThemeMode() {
        viewModelScope.launch {
            val current = preferencesRepo.preferencesFlow.first().themeMode
            val next = if (current == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
            preferencesRepo.setThemeMode(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepo.setThemeMode(mode)
        }
    }

    // --- Script actions ---

    fun onScriptInputChanged(text: String) {
        _scriptState.update { it.copy(inputText = text, scriptError = null) }
    }

    fun splitAndReplaceScenes() {
        val raw = _scriptState.value.inputText
        val parsed = splitScriptIntoScenes(raw)
        if (parsed.isEmpty()) {
            _scriptState.update { it.copy(scriptError = "আগে স্ক্রিপ্টের অন্তত একটি লাইন লিখুন বা পেস্ট করুন।") }
            return
        }
        viewModelScope.launch {
            footageRepo.replaceAllScenes(parsed)
            _scriptState.update {
                it.copy(
                    inputText = "",
                    scriptError = null,
                    aiNoticeError = null,
                    failedSceneIds = emptySet()
                )
            }
            _toastMessages.tryEmit("${parsed.size}টি দৃশ্য তৈরি হয়েছে।")
        }
    }

    fun appendScenesFromInput() {
        val raw = _scriptState.value.inputText
        val parsed = splitScriptIntoScenes(raw)
        if (parsed.isEmpty()) {
            _scriptState.update { it.copy(scriptError = "যোগ করার জন্য অন্তত একটি লাইন লিখুন।") }
            return
        }
        viewModelScope.launch {
            footageRepo.appendScenes(parsed)
            _scriptState.update { it.copy(inputText = "", scriptError = null) }
            _toastMessages.tryEmit("নতুন ${parsed.size}টি দৃশ্য যোগ হয়েছে।")
        }
    }

    fun updateSceneQuery(sceneId: Long, query: String) {
        viewModelScope.launch {
            footageRepo.updateEnglishQuery(sceneId, query)
            _scriptState.update { state ->
                state.copy(failedSceneIds = state.failedSceneIds - sceneId)
            }
            if (_searchState.value.activeSceneId == sceneId) {
                _searchState.update { it.copy(query = query) }
            }
        }
    }

    fun toggleSceneDone(scene: SceneEntity) {
        viewModelScope.launch {
            footageRepo.markSceneDone(
                sceneId = scene.id,
                isDone = !scene.isDone,
                filename = if (!scene.isDone) scene.lastDownloadedFile else ""
            )
        }
    }

    fun deleteScene(sceneId: Long) {
        viewModelScope.launch {
            footageRepo.deleteScene(sceneId)
            if (_searchState.value.activeSceneId == sceneId) {
                _searchState.update {
                    it.copy(
                        activeSceneId = null,
                        activeSceneNumber = null,
                        activeSceneText = ""
                    )
                }
            }
        }
    }

    fun clearAllScenes() {
        viewModelScope.launch {
            footageRepo.clearAllScenes()
            _searchState.update {
                SearchUiState(
                    mediaType = it.mediaType,
                    orientation = it.orientation,
                    sourceFilter = it.sourceFilter
                )
            }
            _scriptState.update { it.copy(aiNoticeError = null, failedSceneIds = emptySet()) }
        }
    }

    fun generateKeywordsForAllPending() {
        val currentScenes = scenes.value
        val targets = currentScenes.filter { it.englishQuery.isBlank() }
            .ifEmpty { currentScenes }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _scriptState.update {
                it.copy(
                    isGeneratingAll = true,
                    aiNoticeError = null,
                    generatingSceneIds = targets.map { s -> s.id }.toSet()
                )
            }
            when (val result = geminiRepo.suggestQueries(targets)) {
                is GeminiResult.Success -> {
                    val map = result.data
                    val failed = mutableSetOf<Long>()
                    for (scene in targets) {
                        val suggested = map[scene.sceneNumber]
                        if (!suggested.isNullOrBlank()) {
                            footageRepo.updateEnglishQuery(scene.id, suggested)
                        } else {
                            failed.add(scene.id)
                        }
                    }
                    _scriptState.update {
                        it.copy(
                            isGeneratingAll = false,
                            generatingSceneIds = emptySet(),
                            failedSceneIds = failed,
                            aiNoticeError = if (failed.isNotEmpty()) {
                                "কিছু দৃশ্যে AI কীওয়ার্ড দেয়নি। নিজে ইংরেজি কীওয়ার্ড লিখে নিন।"
                            } else null
                        )
                    }
                }

                is GeminiResult.Error -> {
                    val bnMsg = if (result.isTimeout) {
                        "AI উত্তর দিতে বেশি সময় নিয়েছে। আবার চেষ্টা করুন অথবা নিজে ইংরেজি কীওয়ার্ড লিখুন।"
                    } else {
                        "AI থেকে কীওয়ার্ড আনা যায়নি (${result.message})। নিজে ইংরেজি কীওয়ার্ড লিখে খুঁজতে পারবেন।"
                    }
                    _scriptState.update {
                        it.copy(
                            isGeneratingAll = false,
                            generatingSceneIds = emptySet(),
                            failedSceneIds = targets.map { s -> s.id }.toSet(),
                            aiNoticeError = bnMsg
                        )
                    }
                }
            }
        }
    }

    fun generateKeywordForScene(scene: SceneEntity) {
        viewModelScope.launch {
            _scriptState.update {
                it.copy(
                    generatingSceneIds = it.generatingSceneIds + scene.id,
                    failedSceneIds = it.failedSceneIds - scene.id,
                    aiNoticeError = null
                )
            }
            when (val result = geminiRepo.suggestQueries(listOf(scene))) {
                is GeminiResult.Success -> {
                    val suggested = result.data[scene.sceneNumber]
                    if (!suggested.isNullOrBlank()) {
                        footageRepo.updateEnglishQuery(scene.id, suggested)
                        _scriptState.update {
                            it.copy(generatingSceneIds = it.generatingSceneIds - scene.id)
                        }
                    } else {
                        _scriptState.update {
                            it.copy(
                                generatingSceneIds = it.generatingSceneIds - scene.id,
                                failedSceneIds = it.failedSceneIds + scene.id,
                                aiNoticeError = "এই দৃশ্যের জন্য AI সাজেশন পাওয়া যায়নি। নিজে ইংরেজি কীওয়ার্ড লিখুন।"
                            )
                        }
                    }
                }

                is GeminiResult.Error -> {
                    val bnMsg = if (result.isTimeout) {
                        "AI উত্তর দিতে বেশি সময় নিয়েছে। আবার চেষ্টা করুন অথবা নিজে লিখুন।"
                    } else {
                        "AI থেকে কীওয়ার্ড আনা যায়নি। নিজে ইংরেজি কীওয়ার্ড লিখে নিন।"
                    }
                    _scriptState.update {
                        it.copy(
                            generatingSceneIds = it.generatingSceneIds - scene.id,
                            failedSceneIds = it.failedSceneIds + scene.id,
                            aiNoticeError = bnMsg
                        )
                    }
                }
            }
        }
    }

    // --- Search actions ---

    fun openSearchForScene(scene: SceneEntity) {
        val query = scene.englishQuery.trim()
        _searchState.update {
            it.copy(
                activeSceneId = scene.id,
                activeSceneNumber = scene.sceneNumber,
                activeSceneText = scene.bengaliText,
                query = query,
                items = emptyList(),
                currentPage = 1,
                hasMore = false,
                error = null,
                partialErrors = emptyList(),
                hasSearchedOnce = false
            )
        }
        _currentTab.value = AppTab.SEARCH
        if (query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun onMediaTypeChanged(type: MediaType) {
        if (_searchState.value.mediaType == type) return
        _searchState.update { it.copy(mediaType = type) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun onOrientationChanged(orientation: OrientationFilter) {
        if (_searchState.value.orientation == orientation) return
        _searchState.update { it.copy(orientation = orientation) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun onSourceFilterChanged(sourceFilter: SourceFilter) {
        if (_searchState.value.sourceFilter == sourceFilter) return
        _searchState.update { it.copy(sourceFilter = sourceFilter) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun triggerSearch(forceRefresh: Boolean = false) {
        val activeId = _searchState.value.activeSceneId
        val q = _searchState.value.query.trim()
        if (activeId != null && q.isNotBlank()) {
            viewModelScope.launch {
                footageRepo.updateEnglishQuery(activeId, q)
            }
        }
        executeSearch(page = 1, forceRefresh = forceRefresh)
    }

    fun loadMoreResults() {
        val state = _searchState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        executeSearch(page = state.currentPage + 1, forceRefresh = false)
    }

    private fun executeSearch(page: Int, forceRefresh: Boolean) {
        val state = _searchState.value
        val trimmedQuery = state.query.trim()
        if (trimmedQuery.isBlank()) {
            _toastMessages.tryEmit("আগে ইংরেজি সার্চ কীওয়ার্ড লিখুন।")
            return
        }

        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            _searchState.update {
                if (page == 1) {
                    it.copy(
                        isLoading = true,
                        isLoadingMore = false,
                        error = null,
                        partialErrors = emptyList(),
                        hasSearchedOnce = true
                    )
                } else {
                    it.copy(isLoadingMore = true, error = null)
                }
            }

            when (
                val res = stockRepo.search(
                    query = trimmedQuery,
                    type = state.mediaType,
                    orientation = state.orientation,
                    sourceFilter = state.sourceFilter,
                    page = page,
                    pexelsKey = prefs.pexelsApiKey,
                    pixabayKey = prefs.pixabayApiKey,
                    forceRefresh = forceRefresh
                )
            ) {
                is RepoResult.Success -> {
                    val data = res.data
                    _searchState.update { current ->
                        val mergedItems = if (page == 1) {
                            data.items
                        } else {
                            (current.items + data.items).distinctBy { it.id }
                        }
                        current.copy(
                            items = mergedItems,
                            currentPage = page,
                            hasMore = data.hasMore,
                            isLoading = false,
                            isLoadingMore = false,
                            fromCache = data.fromCache,
                            cachedAtMillis = data.cachedAtMillis,
                            error = null,
                            partialErrors = data.partialErrors
                        )
                    }
                }

                is RepoResult.Failure -> {
                    _searchState.update { current ->
                        current.copy(
                            items = if (page == 1) emptyList() else current.items,
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = if (page == 1) false else current.hasMore,
                            error = res.error
                        )
                    }
                }
            }
        }
    }

    // --- Preview & Download actions ---

    fun openPreview(item: MediaItem) {
        _previewItem.value = item
    }

    fun closePreview() {
        _previewItem.value = null
    }

    fun openDownloadSheet(item: MediaItem) {
        _downloadItem.value = item
    }

    fun closeDownloadSheet() {
        _downloadItem.value = null
    }

    fun dismissDownloadFallback() {
        _downloadFallback.value = null
    }

    fun startDownload(item: MediaItem, option: DownloadOption) {
        val state = _searchState.value
        val filename = buildDownloadFilename(
            sceneNumber = state.activeSceneNumber,
            keyword = state.query.ifBlank { item.title.ifBlank { "footage" } },
            source = item.source,
            extension = option.extension
        )
        _downloadItem.value = null
        val context = getApplication<Application>()
        val result = DownloadHelper.enqueueDownload(
            context = context,
            url = option.url,
            filename = filename,
            mimeTitle = "Footage Finder • $filename"
        )
        when (result) {
            is DownloadStartResult.Enqueued -> {
                _toastMessages.tryEmit("ডাউনলোড শুরু হয়েছে: $filename")
                val sceneId = state.activeSceneId
                if (sceneId != null) {
                    viewModelScope.launch {
                        footageRepo.markSceneDone(sceneId, isDone = true, filename = filename)
                    }
                }
            }

            is DownloadStartResult.Blocked -> {
                // Still mark scene when user saves via browser fallback confirmation, or let fallback dialog handle it.
                _downloadFallback.value = DownloadFallbackInfo(
                    item = item,
                    option = option,
                    filename = filename,
                    reason = result.reason
                )
            }
        }
    }

    fun openFallbackInBrowserAndMarkDone(info: DownloadFallbackInfo) {
        val context = getApplication<Application>()
        DownloadHelper.openUrlInBrowser(context, info.option.url)
        val sceneId = _searchState.value.activeSceneId
        if (sceneId != null) {
            viewModelScope.launch {
                footageRepo.markSceneDone(sceneId, isDone = true, filename = info.filename)
            }
        }
        _downloadFallback.value = null
    }

    fun openExternalUrl(url: String) {
        DownloadHelper.openUrlInBrowser(getApplication(), url)
    }

    // --- Settings actions ---

    fun saveApiKey(source: MediaSource, key: String) {
        viewModelScope.launch {
            preferencesRepo.saveApiKey(source, key)
            resetTestStatus(source)
            _toastMessages.tryEmit("${source.label} API কী সংরক্ষিত হয়েছে।")
        }
    }

    fun deleteApiKey(source: MediaSource) {
        viewModelScope.launch {
            preferencesRepo.deleteApiKey(source)
            resetTestStatus(source)
            _toastMessages.tryEmit("${source.label} API কী মুছে ফেলা হয়েছে।")
        }
    }

    fun testApiKey(source: MediaSource, rawKey: String) {
        viewModelScope.launch {
            setTestStatus(source, KeyTestStatus.Testing)
            val status = stockRepo.testApiKey(source, rawKey)
            setTestStatus(source, status)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            footageRepo.clearAllCache()
            _toastMessages.tryEmit("সব সার্চ ক্যাশ মুছে ফেলা হয়েছে।")
        }
    }

    private fun resetTestStatus(source: MediaSource) {
        setTestStatus(source, KeyTestStatus.Idle)
    }

    private fun setTestStatus(source: MediaSource, status: KeyTestStatus) {
        _settingsState.update { state ->
            when (source) {
                MediaSource.PEXELS -> state.copy(pexelsTestStatus = status)
                MediaSource.PIXABAY -> state.copy(pixabayTestStatus = status)
            }
        }
    }
}
