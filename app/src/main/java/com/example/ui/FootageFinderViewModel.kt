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
import com.example.data.remote.TranslationHelper
import com.example.model.ApiError
import com.example.model.AppTab
import com.example.model.BatchDownloadEntry
import com.example.model.DownloadFallbackInfo
import com.example.model.DownloadOption
import com.example.model.KeyTestStatus
import com.example.model.MediaItem
import com.example.model.MediaSource
import com.example.model.MediaType
import com.example.model.OrientationFilter
import com.example.model.SceneListFilter
import com.example.model.ScriptInputMode
import com.example.model.SourceFilter
import com.example.model.ThemeMode
import com.example.model.buildDownloadFilename
import com.example.model.containsBengali
import com.example.model.extractConciseStockQuery
import com.example.model.splitKeywordsIntoList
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
    val orientation: OrientationFilter = OrientationFilter.ALL,
    val sourceFilter: SourceFilter = SourceFilter.BOTH,
    val items: List<MediaItem> = emptyList(),
    val selectedItemIds: List<String> = emptyList(),
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isTranslatingQuery: Boolean = false,
    val isLoadingMore: Boolean = false,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long = 0L,
    val hasSearchedOnce: Boolean = false,
    val infoNotice: String? = null,
    val error: ApiError? = null,
    val partialErrors: List<ApiError> = emptyList()
)

data class ScriptUiState(
    val inputMode: ScriptInputMode = ScriptInputMode.BENGALI_SCRIPT,
    val sceneFilter: SceneListFilter = SceneListFilter.ALL,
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
    private val translator = TranslationHelper()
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

    private val _showBatchSheet = MutableStateFlow(false)
    val showBatchSheet: StateFlow<Boolean> = _showBatchSheet.asStateFlow()

    private val _downloadFallback = MutableStateFlow<DownloadFallbackInfo?>(null)
    val downloadFallback: StateFlow<DownloadFallbackInfo?> = _downloadFallback.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    init {
        // Smart default source filter based on which API key is actually configured
        viewModelScope.launch {
            val prefs = preferencesRepo.preferencesFlow.first()
            val smartSource = when {
                prefs.pexelsApiKey.isNotBlank() && prefs.pixabayApiKey.isNotBlank() -> SourceFilter.BOTH
                prefs.pixabayApiKey.isNotBlank() -> SourceFilter.PIXABAY
                prefs.pexelsApiKey.isNotBlank() -> SourceFilter.PEXELS
                else -> SourceFilter.BOTH
            }
            _searchState.update { it.copy(sourceFilter = smartSource) }
        }
    }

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

    fun onScriptInputModeChanged(mode: ScriptInputMode) {
        _scriptState.update { it.copy(inputMode = mode, scriptError = null) }
    }

    fun onSceneFilterChanged(filter: SceneListFilter) {
        _scriptState.update { it.copy(sceneFilter = filter) }
    }

    fun onScriptInputChanged(text: String) {
        _scriptState.update { it.copy(inputText = text, scriptError = null) }
    }

    fun splitAndReplaceScenes() {
        val state = _scriptState.value
        val raw = state.inputText
        if (state.inputMode == ScriptInputMode.MULTI_KEYWORDS) {
            val keywords = splitKeywordsIntoList(raw)
            if (keywords.isEmpty()) {
                _scriptState.update { it.copy(scriptError = "অন্তত একটি কীওয়ার্ড লিখুন বা পেস্ট করুন।") }
                return
            }
            viewModelScope.launch {
                val pairs = keywords.map { kw ->
                    val enQuery = if (containsBengali(kw)) "" else kw
                    kw to enQuery
                }
                footageRepo.replaceAllScenesWithQueries(pairs)
                _scriptState.update {
                    it.copy(
                        inputText = "",
                        scriptError = null,
                        aiNoticeError = null,
                        failedSceneIds = emptySet()
                    )
                }
                _toastMessages.tryEmit("${keywords.size}টি কীওয়ার্ড তালিকা তৈরি হয়েছে।")
                // Auto-translate any Bengali items in the keyword queue
                val inserted = footageRepo.allScenes.first()
                val bnOnly = inserted.filter { it.englishQuery.isBlank() && containsBengali(it.bengaliText) }
                if (bnOnly.isNotEmpty()) {
                    generateKeywordsInternal(bnOnly)
                }
            }
        } else {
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
                _toastMessages.tryEmit("${parsed.size}টি দৃশ্য তৈরি হয়েছে — ইংরেজি কীওয়ার্ড প্রস্তুত করা হচ্ছে…")
                val inserted = footageRepo.allScenes.first()
                generateKeywordsInternal(inserted)
            }
        }
    }

    fun appendScenesFromInput() {
        val state = _scriptState.value
        val raw = state.inputText
        if (state.inputMode == ScriptInputMode.MULTI_KEYWORDS) {
            val keywords = splitKeywordsIntoList(raw)
            if (keywords.isEmpty()) {
                _scriptState.update { it.copy(scriptError = "যোগ করার জন্য অন্তত একটি কীওয়ার্ড লিখুন।") }
                return
            }
            viewModelScope.launch {
                val pairs = keywords.map { kw -> kw to (if (containsBengali(kw)) "" else kw) }
                footageRepo.appendScenesWithQueries(pairs)
                _scriptState.update { it.copy(inputText = "", scriptError = null) }
                _toastMessages.tryEmit("নতুন ${keywords.size}টি কীওয়ার্ড যোগ হয়েছে।")
            }
        } else {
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
    }

    fun updateSceneQuery(sceneId: Long, query: String) {
        viewModelScope.launch {
            footageRepo.updateEnglishQuery(sceneId, query)
            _scriptState.update { st -> st.copy(failedSceneIds = st.failedSceneIds - sceneId) }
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
            generateKeywordsInternal(targets)
        }
    }

    fun generateKeywordForScene(scene: SceneEntity) {
        viewModelScope.launch {
            generateKeywordsInternal(listOf(scene))
        }
    }

    private suspend fun generateKeywordsInternal(targets: List<SceneEntity>) {
        if (targets.isEmpty()) return
        _scriptState.update {
            it.copy(
                isGeneratingAll = targets.size > 1,
                aiNoticeError = null,
                generatingSceneIds = it.generatingSceneIds + targets.map { s -> s.id }.toSet()
            )
        }

        // First try real English copy-through for non-Bengali lines
        val bengaliTargets = mutableListOf<SceneEntity>()
        for (scene in targets) {
            if (!containsBengali(scene.bengaliText)) {
                footageRepo.updateEnglishQuery(scene.id, extractConciseStockQuery(scene.bengaliText, 4))
            } else {
                bengaliTargets.add(scene)
            }
        }

        if (bengaliTargets.isEmpty()) {
            _scriptState.update {
                it.copy(
                    isGeneratingAll = false,
                    generatingSceneIds = it.generatingSceneIds - targets.map { s -> s.id }.toSet()
                )
            }
            return
        }

        // 1. Try Gemini (Firebase AI Logic)
        when (val result = geminiRepo.suggestQueries(bengaliTargets)) {
            is GeminiResult.Success -> {
                val map = result.data
                val missing = mutableListOf<SceneEntity>()
                for (scene in bengaliTargets) {
                    val suggested = map[scene.sceneNumber]
                    if (!suggested.isNullOrBlank()) {
                        footageRepo.updateEnglishQuery(scene.id, suggested)
                    } else {
                        missing.add(scene)
                    }
                }
                val stillFailed = mutableSetOf<Long>()
                for (scene in missing) {
                    val tr = translator.translateBengaliToKeyword(scene.bengaliText)
                    if (!tr.isNullOrBlank()) {
                        footageRepo.updateEnglishQuery(scene.id, tr)
                    } else {
                        stillFailed.add(scene.id)
                    }
                }
                _scriptState.update {
                    it.copy(
                        isGeneratingAll = false,
                        generatingSceneIds = it.generatingSceneIds - targets.map { s -> s.id }.toSet(),
                        failedSceneIds = stillFailed,
                        aiNoticeError = if (stillFailed.isNotEmpty()) {
                            "কিছু দৃশ্যের কীওয়ার্ড তৈরি করা যায়নি। নিজে ইংরেজি কীওয়ার্ড লিখে নিন।"
                        } else null
                    )
                }
            }

            is GeminiResult.Error -> {
                // 2. Real Bengali->English translation API fallback (so standalone APKs work cleanly too!)
                var translatedCount = 0
                val stillFailed = mutableSetOf<Long>()
                for (scene in bengaliTargets) {
                    val tr = translator.translateBengaliToKeyword(scene.bengaliText)
                    if (!tr.isNullOrBlank()) {
                        footageRepo.updateEnglishQuery(scene.id, tr)
                        translatedCount++
                    } else {
                        stillFailed.add(scene.id)
                    }
                }
                val notice = when {
                    translatedCount > 0 && stillFailed.isEmpty() ->
                        "Gemini সংযোগ না পাওয়ায় স্বয়ংক্রিয় অনুবাদ (bn→en) দিয়ে ইংরেজি কীওয়ার্ড বসানো হয়েছে। চাইলে যেকোনোটি এডিট করুন।"
                    translatedCount > 0 ->
                        "Gemini সংযোগ না পাওয়ায় কিছু লাইন অনুবাদ (bn→en) করা হয়েছে; বাকিগুলোতে নিজে ইংরেজি কীওয়ার্ড লিখুন।"
                    else ->
                        "AI ও অনুবাদ থেকে কীওয়ার্ড আনা যায়নি। ইন্টারনেট চেক করুন অথবা নিজে ইংরেজি কীওয়ার্ড লিখুন।"
                }
                _scriptState.update {
                    it.copy(
                        isGeneratingAll = false,
                        generatingSceneIds = it.generatingSceneIds - targets.map { s -> s.id }.toSet(),
                        failedSceneIds = stillFailed,
                        aiNoticeError = notice
                    )
                }
            }
        }
    }

    // --- Search actions ---

    fun openSearchForScene(scene: SceneEntity) {
        val initialQuery = scene.englishQuery.trim()
            .ifBlank { if (!containsBengali(scene.bengaliText)) extractConciseStockQuery(scene.bengaliText, 4) else "" }

        _searchState.update {
            it.copy(
                activeSceneId = scene.id,
                activeSceneNumber = scene.sceneNumber,
                activeSceneText = scene.bengaliText,
                query = initialQuery,
                items = emptyList(),
                selectedItemIds = emptyList(),
                currentPage = 1,
                hasMore = false,
                infoNotice = null,
                error = null,
                partialErrors = emptyList(),
                hasSearchedOnce = false
            )
        }
        _currentTab.value = AppTab.SEARCH

        if (initialQuery.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        } else {
            // Auto-convert Bengali scene right away so user never lands on an empty dead screen
            viewModelScope.launch {
                translateAndSearchBengali(scene.bengaliText, sceneId = scene.id)
            }
        }
    }

    fun goToNextScene() {
        val list = scenes.value
        if (list.isEmpty()) return
        val currentId = _searchState.value.activeSceneId
        val idx = list.indexOfFirst { it.id == currentId }
        val next = if (idx in 0 until list.lastIndex) list[idx + 1] else list.firstOrNull()
        next?.let(::openSearchForScene)
    }

    fun goToPreviousScene() {
        val list = scenes.value
        if (list.isEmpty()) return
        val currentId = _searchState.value.activeSceneId
        val idx = list.indexOfFirst { it.id == currentId }
        val prev = if (idx > 0) list[idx - 1] else list.lastOrNull()
        prev?.let(::openSearchForScene)
    }

    fun onSearchQueryChanged(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun onMediaTypeChanged(type: MediaType) {
        if (_searchState.value.mediaType == type) return
        _searchState.update { it.copy(mediaType = type, selectedItemIds = emptyList()) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun onOrientationChanged(orientation: OrientationFilter) {
        if (_searchState.value.orientation == orientation) return
        _searchState.update { it.copy(orientation = orientation, selectedItemIds = emptyList()) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun onSourceFilterChanged(sourceFilter: SourceFilter) {
        if (_searchState.value.sourceFilter == sourceFilter) return
        _searchState.update { it.copy(sourceFilter = sourceFilter, selectedItemIds = emptyList()) }
        if (_searchState.value.query.isNotBlank()) {
            executeSearch(page = 1, forceRefresh = false)
        }
    }

    fun triggerSearch(forceRefresh: Boolean = false) {
        val raw = _searchState.value.query.trim()
        if (raw.isBlank()) {
            _toastMessages.tryEmit("আগে ইংরেজি বা বাংলা সার্চ কীওয়ার্ড লিখুন।")
            return
        }
        val activeId = _searchState.value.activeSceneId
        if (containsBengali(raw)) {
            viewModelScope.launch {
                translateAndSearchBengali(raw, sceneId = activeId, forceRefresh = forceRefresh)
            }
            return
        }
        if (activeId != null) {
            viewModelScope.launch {
                footageRepo.updateEnglishQuery(activeId, raw)
            }
        }
        executeSearch(page = 1, forceRefresh = forceRefresh)
    }

    private suspend fun translateAndSearchBengali(
        bengaliText: String,
        sceneId: Long?,
        forceRefresh: Boolean = false
    ) {
        _searchState.update {
            it.copy(
                isTranslatingQuery = true,
                isLoading = true,
                error = null,
                infoNotice = "বাংলা লাইনটি ইংরেজি কীওয়ার্ডে রূপান্তর করা হচ্ছে…"
            )
        }
        val dummyScene = SceneEntity(
            id = sceneId ?: 0L,
            sceneNumber = _searchState.value.activeSceneNumber ?: 1,
            bengaliText = bengaliText
        )
        var resolvedQuery: String? = null
        var usedTranslator = false

        when (val aiRes = geminiRepo.suggestQueries(listOf(dummyScene))) {
            is GeminiResult.Success -> {
                resolvedQuery = aiRes.data[dummyScene.sceneNumber]
            }
            is GeminiResult.Error -> {
                resolvedQuery = translator.translateBengaliToKeyword(bengaliText)
                usedTranslator = resolvedQuery != null
            }
        }

        if (resolvedQuery.isNullOrBlank()) {
            resolvedQuery = translator.translateBengaliToKeyword(bengaliText)
            usedTranslator = resolvedQuery != null
        }

        if (!resolvedQuery.isNullOrBlank()) {
            val clean = resolvedQuery.trim()
            if (sceneId != null) {
                footageRepo.updateEnglishQuery(sceneId, clean)
            }
            _searchState.update {
                it.copy(
                    query = clean,
                    isTranslatingQuery = false,
                    infoNotice = if (usedTranslator) {
                        "বাংলা থেকে অনুবাদ (bn→en) করে '$clean' দিয়ে খোঁজা হয়েছে।"
                    } else {
                        "Gemini AI কীওয়ার্ড '$clean' দিয়ে খোঁজা হয়েছে।"
                    }
                )
            }
            executeSearch(page = 1, forceRefresh = forceRefresh)
        } else {
            _searchState.update {
                it.copy(
                    isTranslatingQuery = false,
                    isLoading = false,
                    infoNotice = "বাংলা লেখাটি ইংরেজিতে অনুবাদ করা যায়নি। দয়া করে ছোট ইংরেজি কীওয়ার্ড লিখে খুঁজুন।"
                )
            }
        }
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
            // Ensure we always search the user's configured key if the selected BOTH/other key is missing
            val effectiveSource = when {
                state.sourceFilter == SourceFilter.PEXELS && prefs.pexelsApiKey.isBlank() && prefs.pixabayApiKey.isNotBlank() -> {
                    SourceFilter.PIXABAY
                }
                state.sourceFilter == SourceFilter.PIXABAY && prefs.pixabayApiKey.isBlank() && prefs.pexelsApiKey.isNotBlank() -> {
                    SourceFilter.PEXELS
                }
                else -> state.sourceFilter
            }

            _searchState.update {
                if (page == 1) {
                    it.copy(
                        sourceFilter = effectiveSource,
                        isLoading = true,
                        isLoadingMore = false,
                        selectedItemIds = emptyList(),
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
                    sourceFilter = effectiveSource,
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
                        val notice = when {
                            data.usedSimplifiedQuery ->
                                "মূল বড় লাইনে কিছু পাওয়া যায়নি, তাই '${data.effectiveQuery}' দিয়ে দেখানো হচ্ছে।"
                            else -> current.infoNotice
                        }
                        current.copy(
                            items = mergedItems,
                            currentPage = page,
                            hasMore = data.hasMore,
                            isLoading = false,
                            isLoadingMore = false,
                            fromCache = data.fromCache,
                            cachedAtMillis = data.cachedAtMillis,
                            infoNotice = notice,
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

    // --- Multi-Select & Batch Download ---

    fun toggleSelectItem(item: MediaItem) {
        _searchState.update { state ->
            val current = state.selectedItemIds
            val updated = if (item.id in current) {
                current - item.id
            } else {
                current + item.id
            }
            state.copy(selectedItemIds = updated)
        }
    }

    fun selectAllVisibleItems() {
        _searchState.update { state ->
            state.copy(selectedItemIds = state.items.map { it.id })
        }
    }

    fun clearSelection() {
        _searchState.update { it.copy(selectedItemIds = emptyList()) }
    }

    fun openBatchDownloadSheet() {
        if (_searchState.value.selectedItemIds.isNotEmpty()) {
            _showBatchSheet.value = true
        }
    }

    fun closeBatchDownloadSheet() {
        _showBatchSheet.value = false
    }

    fun buildBatchDownloadPreview(preferHd: Boolean): List<BatchDownloadEntry> {
        val state = _searchState.value
        val byId = state.items.associateBy { it.id }
        return state.selectedItemIds.mapIndexedNotNull { idx, id ->
            val item = byId[id] ?: return@mapIndexedNotNull null
            val opt = pickDownloadOption(item, preferHd) ?: return@mapIndexedNotNull null
            val shortIndex = (idx + 1).toString().padStart(2, '0')
            val filename = buildDownloadFilename(
                sceneNumber = state.activeSceneNumber,
                keyword = state.query.ifBlank { item.title.ifBlank { "footage" } },
                source = item.source,
                extension = opt.extension,
                uniqueSuffix = shortIndex
            )
            BatchDownloadEntry(item = item, option = opt, filename = filename)
        }
    }

    private fun pickDownloadOption(item: MediaItem, preferHd: Boolean): DownloadOption? {
        if (item.qualityOptions.isEmpty()) return null
        return if (preferHd) {
            item.qualityOptions.firstOrNull { it.isHdPreferred } ?: item.qualityOptions.first()
        } else {
            item.qualityOptions.lastOrNull() ?: item.qualityOptions.first()
        }
    }

    fun startBatchDownload(preferHd: Boolean) {
        val entries = buildBatchDownloadPreview(preferHd)
        _showBatchSheet.value = false
        if (entries.isEmpty()) return

        val context = getApplication<Application>()
        var enqueuedCount = 0
        var firstBlocked: DownloadFallbackInfo? = null
        val lastGoodFilename = StringBuilder()

        for (entry in entries) {
            val res = DownloadHelper.enqueueDownload(
                context = context,
                url = entry.option.url,
                filename = entry.filename,
                mimeTitle = "Footage Finder • ${entry.filename}"
            )
            when (res) {
                is DownloadStartResult.Enqueued -> {
                    enqueuedCount++
                    if (lastGoodFilename.isEmpty()) lastGoodFilename.append(entry.filename)
                }
                is DownloadStartResult.Blocked -> {
                    if (firstBlocked == null) {
                        firstBlocked = DownloadFallbackInfo(
                            item = entry.item,
                            option = entry.option,
                            filename = entry.filename,
                            reason = res.reason
                        )
                    }
                }
            }
        }

        if (enqueuedCount > 0) {
            _toastMessages.tryEmit("${enqueuedCount}টি ফাইল একসাথে ডাউনলোড শুরু হয়েছে!")
            val sceneId = _searchState.value.activeSceneId
            if (sceneId != null) {
                viewModelScope.launch {
                    val label = if (enqueuedCount > 1) {
                        "${enqueuedCount}টি ফাইল • ${lastGoodFilename}"
                    } else {
                        lastGoodFilename.toString()
                    }
                    footageRepo.markSceneDone(sceneId, isDone = true, filename = label)
                }
            }
        }

        if (firstBlocked != null) {
            _downloadFallback.value = firstBlocked
        }
        clearSelection()
    }

    // --- Single Preview & Download actions ---

    fun openPreview(item: MediaItem) {
        if (_searchState.value.selectedItemIds.isNotEmpty()) {
            toggleSelectItem(item)
        } else {
            _previewItem.value = item
        }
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
        val shortId = item.id.takeLast(5)
        val filename = buildDownloadFilename(
            sceneNumber = state.activeSceneNumber,
            keyword = state.query.ifBlank { item.title.ifBlank { "footage" } },
            source = item.source,
            extension = option.extension,
            uniqueSuffix = shortId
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
            // Update smart source selection if user just saved their first working key
            val prefs = preferencesRepo.preferencesFlow.first()
            if (prefs.pexelsApiKey.isNotBlank() && prefs.pixabayApiKey.isNotBlank()) {
                _searchState.update { it.copy(sourceFilter = SourceFilter.BOTH) }
            } else if (prefs.pixabayApiKey.isNotBlank()) {
                _searchState.update { it.copy(sourceFilter = SourceFilter.PIXABAY) }
            } else if (prefs.pexelsApiKey.isNotBlank()) {
                _searchState.update { it.copy(sourceFilter = SourceFilter.PEXELS) }
            }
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
