package com.creuzerm.thermalbanner.icons.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.creuzerm.thermalbanner.icons.ai.AiBackendMode
import com.creuzerm.thermalbanner.icons.ai.AiModelPreset
import com.creuzerm.thermalbanner.icons.ai.AiPrefsStore
import com.creuzerm.thermalbanner.icons.ai.AiSettingsState
import com.creuzerm.thermalbanner.icons.ai.IconAiBackend
import com.creuzerm.thermalbanner.icons.ai.IconAiReviewResult
import com.creuzerm.thermalbanner.icons.ai.IconReviewRequest
import com.creuzerm.thermalbanner.icons.ai.InstalledModelFile
import com.creuzerm.thermalbanner.icons.ai.LanVisionConfig
import com.creuzerm.thermalbanner.icons.ai.LanVisionIconBackend
import com.creuzerm.thermalbanner.icons.ai.LiteRtLmIconBackend
import com.creuzerm.thermalbanner.icons.ai.ModelDownloadManager
import com.creuzerm.thermalbanner.icons.data.IconIndexDatabase
import com.creuzerm.thermalbanner.icons.data.IconSearchQueryHelper
import com.creuzerm.thermalbanner.icons.data.IndexedIcon
import com.creuzerm.thermalbanner.icons.data.LibraryInfo
import com.creuzerm.thermalbanner.icons.data.SeedSearchStrategy
import com.creuzerm.thermalbanner.icons.fetch.IconFetcherAndCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CompanionUiState(
    val isPickerMode: Boolean = false,
    val totalIndexedIcons: Int = 0,
    val libraries: List<LibraryInfo> = emptyList(),
    val selectedLibraryId: String? = null,
    val searchQuery: String = "",
    val searchResults: List<IndexedIcon> = emptyList(),
    val cachedIcons: List<IndexedIcon> = emptyList(),
    val selectedIcon: IndexedIcon? = null,
    val selectedPreviewBitmap: Bitmap? = null,
    val isFetchingIcon: Boolean = false,
    val isInspectingAi: Boolean = false,
    val isExpandingTheme: Boolean = false,
    val isSearching: Boolean = false,
    val isAiSearchActive: Boolean = false,
    val aiExpandedKeywords: List<String> = emptyList(),
    val offlineRelatedTerms: List<String> = emptyList(),
    val usedBroadMatch: Boolean = false,
    val aiReview: IconAiReviewResult? = null,
    val aiSettings: AiSettingsState = AiSettingsState(),
    val installedModels: List<InstalledModelFile> = emptyList(),
    val downloadingPresetId: String? = null,
    val downloadProgressFraction: Float = 0f,
    val statusMessage: String? = null
)

class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val database = IconIndexDatabase(application)
    private val fetcher = IconFetcherAndCache(application, database)
    private val aiPrefs = AiPrefsStore(application)
    private val modelManager = ModelDownloadManager(application)

    private val liteRtBackend = LiteRtLmIconBackend(
        context = application,
        modelFileProvider = { modelManager.resolveModelFile(_uiState.value.aiSettings.selectedModelFileName) }
    )
    private val lanBackend = LanVisionIconBackend(
        configProvider = { _uiState.value.aiSettings.lanConfig }
    )

    private val _uiState = MutableStateFlow(
        CompanionUiState(
            aiSettings = aiPrefs.load(),
            installedModels = modelManager.listInstalledModels()
        )
    )
    val uiState: StateFlow<CompanionUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var aiSearchJob: Job? = null
    private var selectJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val total = runCatching { database.totalIconCount() }.getOrDefault(0)
            val libs = runCatching { database.listLibraries() }.getOrDefault(emptyList())
            val initial = runCatching { database.searchIcons(query = "", limit = 80) }.getOrDefault(emptyList())
            val cached = runCatching { database.listCachedIcons() }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    totalIndexedIcons = total,
                    libraries = libs,
                    searchResults = if (
                        it.searchQuery.isBlank() &&
                        !it.isSearching &&
                        !it.isExpandingTheme &&
                        !it.isAiSearchActive &&
                        it.searchResults.isEmpty()
                    ) {
                        initial
                    } else {
                        it.searchResults
                    },
                    cachedIcons = cached
                )
            }
        }
    }

    override fun onCleared() {
        liteRtBackend.close()
        super.onCleared()
    }

    fun setPickerMode(isPicker: Boolean) {
        _uiState.update { it.copy(isPickerMode = isPicker) }
    }

    fun dismissStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun seedPickerContext(rawContext: String?) {
        val plan = IconSearchQueryHelper.planContextSeed(rawContext)
        when (plan.strategy) {
            SeedSearchStrategy.NONE -> Unit
            SeedSearchStrategy.REGULAR_KEYWORD -> {
                aiSearchJob?.cancel()
                _uiState.update {
                    it.copy(
                        searchQuery = plan.queryText,
                        isAiSearchActive = false,
                        aiExpandedKeywords = emptyList(),
                        isExpandingTheme = false
                    )
                }
                scheduleSearch(immediate = true)
            }
            SeedSearchStrategy.AI_WHEN_AVAILABLE -> {
                viewModelScope.launch {
                    val backend = activeAiBackend()
                    if (backend != null && backend.isReady()) {
                        _uiState.update {
                            it.copy(
                                searchQuery = plan.queryText,
                                isAiSearchActive = false,
                                aiExpandedKeywords = emptyList()
                            )
                        }
                        expandSearchWithAi(explicitQuery = plan.queryText, autoTriggered = true)
                    }
                }
            }
        }
    }

    fun selectAiKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        aiSearchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = clean,
                isAiSearchActive = false,
                aiExpandedKeywords = emptyList(),
                isExpandingTheme = false
            )
        }
        scheduleSearch(immediate = true)
    }

    fun runRegularSearchNow() {
        aiSearchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isAiSearchActive = false,
                aiExpandedKeywords = emptyList(),
                isExpandingTheme = false,
                statusMessage = if (state.downloadingPresetId != null) state.statusMessage else null
            )
        }
        scheduleSearch(immediate = true)
    }

    fun updateSearchQuery(query: String) {
        aiSearchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = query,
                isAiSearchActive = false,
                aiExpandedKeywords = emptyList(),
                isExpandingTheme = false
            )
        }
        scheduleSearch()
    }

    fun selectLibraryFilter(libraryId: String?) {
        aiSearchJob?.cancel()
        _uiState.update {
            it.copy(
                selectedLibraryId = libraryId,
                isExpandingTheme = false
            )
        }
        scheduleSearch(immediate = true)
    }

    private fun scheduleSearch(immediate: Boolean = false) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            if (!immediate) delay(160)
            val q = _uiState.value.searchQuery
            val lib = _uiState.value.selectedLibraryId
            runCatching {
                withContext(Dispatchers.IO) {
                    database.searchIconsDetailed(query = q, libraryId = lib, limit = 100)
                }
            }.onSuccess { outcome ->
                _uiState.update {
                    it.copy(
                        searchResults = outcome.results,
                        offlineRelatedTerms = outcome.matchedRelatedTerms,
                        usedBroadMatch = outcome.usedBroadMatch,
                        isSearching = false,
                        isAiSearchActive = false,
                        aiExpandedKeywords = emptyList()
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        statusMessage = "Search failed: ${err.message}"
                    )
                }
            }
        }
    }

    fun selectIcon(icon: IndexedIcon) {
        selectJob?.cancel()
        _uiState.update {
            it.copy(
                selectedIcon = icon,
                selectedPreviewBitmap = null,
                isFetchingIcon = true,
                aiReview = null,
                statusMessage = null
            )
        }
        selectJob = viewModelScope.launch {
            runCatching {
                val svgFile = fetcher.fetchOrGetCachedSvg(icon)
                val bmp = withContext(Dispatchers.Default) {
                    fetcher.renderSvgFileToBitmap(svgFile, sizePx = 512, whiteBackground = true)
                }
                val refreshed = withContext(Dispatchers.IO) {
                    database.getIconById(icon.iconId) ?: icon
                }
                val cachedList = withContext(Dispatchers.IO) { database.listCachedIcons() }
                Triple(refreshed, bmp, cachedList) to svgFile
            }.onSuccess { (triple, svgFile) ->
                val (refreshed, bmp, cachedList) = triple
                val existingAi = refreshed.cached?.takeIf { it.aiReviewed }?.let { c ->
                    IconAiReviewResult(
                        thermalScore = 85,
                        matchesConcept = true,
                        safetyFlag = "OK",
                        issues = emptyList(),
                        recommendedStyle = c.aiRecommendedStyle ?: "SOLID",
                        recommendedInvert = c.aiRecommendedInvert,
                        recommendedMinWidthInches = 1.0f,
                        generatedTags = c.aiTags?.split(' ')?.filter { it.isNotBlank() } ?: emptyList(),
                        summary = c.aiDescription ?: "Cached AI printability review."
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedIcon = refreshed,
                        selectedPreviewBitmap = bmp,
                        isFetchingIcon = false,
                        aiReview = existingAi,
                        cachedIcons = cachedList
                    )
                }
                if (existingAi == null && _uiState.value.aiSettings.autoInspectOnFetch) {
                    runAiInspectionIfActive(refreshed, svgFile)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingIcon = false,
                        statusMessage = err.message ?: "Failed to fetch icon"
                    )
                }
            }
        }
    }

    fun clearSelectedIcon() {
        _uiState.update { it.copy(selectedIcon = null, selectedPreviewBitmap = null, aiReview = null) }
    }

    fun togglePinned(iconId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            database.togglePinned(iconId)
            val refreshed = database.getIconById(iconId)
            val cached = database.listCachedIcons()
            _uiState.update { st ->
                st.copy(
                    selectedIcon = if (st.selectedIcon?.iconId == iconId) refreshed else st.selectedIcon,
                    cachedIcons = cached
                )
            }
        }
    }

    fun clearUnpinnedCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = database.clearUnpinnedCache()
            val cached = database.listCachedIcons()
            _uiState.update {
                it.copy(
                    cachedIcons = cached,
                    statusMessage = "Cleared $removed unpinned cached icon(s)"
                )
            }
        }
    }

    fun importZipPack(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Importing SVG pack...") }
            runCatching {
                fetcher.importZipPack(getApplication<Application>().contentResolver, uri)
            }.onSuccess { count ->
                val total = withContext(Dispatchers.IO) { database.totalIconCount() }
                val libs = withContext(Dispatchers.IO) { database.listLibraries() }
                val cached = withContext(Dispatchers.IO) { database.listCachedIcons() }
                _uiState.update {
                    it.copy(
                        totalIndexedIcons = total,
                        libraries = libs,
                        cachedIcons = cached,
                        statusMessage = "Imported $count sanitized SVG(s) into Local Pack"
                    )
                }
                scheduleSearch(immediate = true)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "ZIP import failed") }
            }
        }
    }

    fun inspectSelectedIconWithAi() {
        val icon = _uiState.value.selectedIcon ?: return
        val svgPath = icon.cached?.localSvgPath ?: return
        val svgFile = File(svgPath)
        if (!svgFile.exists()) return
        viewModelScope.launch {
            runAiInspectionIfActive(icon, svgFile, forceRun = true)
        }
    }

    private suspend fun runAiInspectionIfActive(
        icon: IndexedIcon,
        svgFile: File,
        forceRun: Boolean = false
    ) {
        val backend = activeAiBackend() ?: run {
            if (forceRun) {
                _uiState.update {
                    it.copy(statusMessage = "AI backend is Off or no model/endpoint is ready in the Local AI tab.")
                }
            }
            return
        }
        if (!backend.isReady()) {
            if (forceRun) {
                _uiState.update {
                    it.copy(statusMessage = "${backend.displayName} is not ready yet. Check the Local AI tab.")
                }
            }
            return
        }
        _uiState.update { it.copy(isInspectingAi = true) }
        runCatching {
            val sanitizedSvg = withContext(Dispatchers.IO) { svgFile.readText(Charsets.UTF_8) }
            val pngBytes = withContext(Dispatchers.Default) {
                fetcher.renderSvgFileToPngBytes(svgFile, sizePx = 384, whiteBackground = true)
            }
            val res = backend.reviewIcon(
                IconReviewRequest(
                    iconId = icon.iconId,
                    displayName = icon.displayName,
                    sourceLibrary = icon.libraryId,
                    tags = icon.tags,
                    sanitizedSvg = sanitizedSvg,
                    previewPngBytes = pngBytes
                )
            )
            withContext(Dispatchers.IO) { database.saveAiReview(icon.iconId, res) }
            val refreshed = withContext(Dispatchers.IO) { database.getIconById(icon.iconId) ?: icon }
            res to refreshed
        }.onSuccess { (res, refreshed) ->
            _uiState.update {
                it.copy(
                    isInspectingAi = false,
                    aiReview = res,
                    selectedIcon = refreshed
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isInspectingAi = false,
                    statusMessage = "AI inspection skipped: ${err.message}"
                )
            }
        }
    }

    fun expandSearchWithAi(
        explicitQuery: String? = null,
        autoTriggered: Boolean = false
    ) {
        val raw = (explicitQuery ?: _uiState.value.searchQuery).trim()
        if (raw.isBlank()) return
        searchJob?.cancel()
        aiSearchJob?.cancel()
        aiSearchJob = viewModelScope.launch {
            val backend = activeAiBackend()
            if (backend == null || !backend.isReady()) {
                if (!autoTriggered) {
                    _uiState.update {
                        it.copy(
                            statusMessage = "Regular keyword search works offline without AI. To enable AI Search, configure LiteRT-LM or a LAN server in the Local AI tab."
                        )
                    }
                }
                return@launch
            }
            _uiState.update { it.copy(isExpandingTheme = true, isSearching = true) }
            runCatching {
                val keywords = backend.expandThemeSearch(raw)
                val lib = _uiState.value.selectedLibraryId
                val isSimpleQuery = IconSearchQueryHelper.planContextSeed(raw).strategy == SeedSearchStrategy.REGULAR_KEYWORD
                val merged = withContext(Dispatchers.IO) {
                    val groups = mutableListOf<List<IndexedIcon>>()
                    if (isSimpleQuery) {
                        val exactOutcome = database.searchIconsDetailed(raw, lib, limit = 16)
                        if (exactOutcome.results.isNotEmpty() &&
                            !exactOutcome.usedBroadMatch &&
                            exactOutcome.matchedRelatedTerms.isEmpty()
                        ) {
                            groups.add(exactOutcome.results)
                        }
                    }
                    var keywordGroupsWithHits = 0
                    for (kw in keywords) {
                        val hits = database.searchForKeywordWithFallback(kw, lib, limit = 12)
                        if (hits.isNotEmpty()) {
                            groups.add(hits)
                            keywordGroupsWithHits++
                        }
                    }
                    if (keywordGroupsWithHits < 2) {
                        val fallback = database.searchIconsDetailed(raw, lib, limit = 30).results
                        if (fallback.isNotEmpty()) {
                            groups.add(fallback)
                        }
                    }
                    IconSearchQueryHelper.interleaveIconGroups(groups, limit = 80)
                }
                keywords to merged
            }.onSuccess { (keywords, merged) ->
                _uiState.update {
                    it.copy(
                        isExpandingTheme = false,
                        isSearching = false,
                        searchResults = if (merged.isNotEmpty()) merged else it.searchResults,
                        isAiSearchActive = keywords.isNotEmpty(),
                        aiExpandedKeywords = keywords,
                        offlineRelatedTerms = emptyList(),
                        usedBroadMatch = false,
                        statusMessage = if (keywords.isNotEmpty()) {
                            "AI theme keywords: ${keywords.joinToString(", ")}"
                        } else {
                            "No additional AI keywords found"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExpandingTheme = false,
                        isSearching = false,
                        statusMessage = "AI theme search failed: ${err.message}"
                    )
                }
            }
        }
    }

    private fun activeAiBackend(): IconAiBackend? = when (_uiState.value.aiSettings.mode) {
        AiBackendMode.OFF -> null
        AiBackendMode.LITERT_LM -> liteRtBackend
        AiBackendMode.LAN_ENDPOINT -> lanBackend
    }

    fun updateAiMode(mode: AiBackendMode) {
        updateAiSettings { it.copy(mode = mode) }
    }

    fun updateAutoInspect(enabled: Boolean) {
        updateAiSettings { it.copy(autoInspectOnFetch = enabled) }
    }

    fun selectModelFile(fileName: String) {
        updateAiSettings { it.copy(mode = AiBackendMode.LITERT_LM, selectedModelFileName = fileName) }
    }

    fun updateLanConfig(transform: (LanVisionConfig) -> LanVisionConfig) {
        updateAiSettings { it.copy(lanConfig = transform(it.lanConfig)) }
    }

    private fun updateAiSettings(transform: (AiSettingsState) -> AiSettingsState) {
        _uiState.update { current ->
            val next = transform(current.aiSettings)
            aiPrefs.save(next)
            current.copy(aiSettings = next)
        }
    }

    fun downloadPresetModel(preset: AiModelPreset) {
        if (_uiState.value.downloadingPresetId != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingPresetId = preset.id,
                    downloadProgressFraction = 0f,
                    statusMessage = "Downloading ${preset.displayName}..."
                )
            }
            runCatching {
                modelManager.downloadPreset(preset) { downloaded, total ->
                    val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    _uiState.update { it.copy(downloadProgressFraction = frac) }
                }
            }.onSuccess { installed ->
                val list = modelManager.listInstalledModels()
                updateAiSettings {
                    it.copy(mode = AiBackendMode.LITERT_LM, selectedModelFileName = installed.fileName)
                }
                _uiState.update {
                    it.copy(
                        downloadingPresetId = null,
                        downloadProgressFraction = 1f,
                        installedModels = list,
                        statusMessage = "Ready: ${installed.fileName}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        downloadingPresetId = null,
                        statusMessage = "Model download failed: ${err.message}"
                    )
                }
            }
        }
    }

    fun importLocalModel(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Copying .litertlm model...") }
            runCatching {
                modelManager.importLocalModel(getApplication<Application>().contentResolver, uri)
            }.onSuccess { installed ->
                val list = modelManager.listInstalledModels()
                updateAiSettings {
                    it.copy(mode = AiBackendMode.LITERT_LM, selectedModelFileName = installed.fileName)
                }
                _uiState.update {
                    it.copy(
                        installedModels = list,
                        statusMessage = "Loaded model: ${installed.fileName}"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Model import failed") }
            }
        }
    }

    fun deleteModel(fileName: String) {
        modelManager.deleteModel(fileName)
        val list = modelManager.listInstalledModels()
        if (_uiState.value.aiSettings.selectedModelFileName == fileName) {
            updateAiSettings { it.copy(selectedModelFileName = list.firstOrNull()?.fileName) }
        }
        _uiState.update { it.copy(installedModels = list, statusMessage = "Deleted $fileName") }
    }
}
