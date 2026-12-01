package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AnimeAiAssistantRepository
import com.example.data.repository.DiscoveryRepository
import com.example.domain.model.AnimeCalendarDay
import com.example.domain.model.AnimeCalendarItem
import com.example.domain.model.AnimeEraFilter
import com.example.domain.model.AnimeSpecFilter
import com.example.domain.model.ArchiveCategory
import com.example.domain.model.ArchiveSortOrder
import com.example.domain.model.BangumiBrowseMode
import com.example.domain.model.ExploreSourceMode
import com.example.domain.model.FeedSortOrder
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ExploreTab(val label: String) {
    SEARCH("動漫 BT 搜尋"),
    CALENDAR("新番與經典圖鑑")
}

sealed interface AiAssistantUiState {
    data object Idle : AiAssistantUiState
    data object Loading : AiAssistantUiState
    data class Streaming(val text: String) : AiAssistantUiState
    data class Success(val text: String) : AiAssistantUiState
    data class Error(val message: String) : AiAssistantUiState
}

class ExploreViewModel(
    private val repository: DiscoveryRepository,
    private val aiRepository: AnimeAiAssistantRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _activeTab = MutableStateFlow(ExploreTab.SEARCH)
    val activeTab: StateFlow<ExploreTab> = _activeTab.asStateFlow()

    private val _sourceMode = MutableStateFlow(ExploreSourceMode.REALTIME_BT)
    val sourceMode: StateFlow<ExploreSourceMode> = _sourceMode.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _selectedCategory = MutableStateFlow(ArchiveCategory.ALL_ANIME)
    val selectedCategory: StateFlow<ArchiveCategory> = _selectedCategory.asStateFlow()

    private val _sortOrder = MutableStateFlow(ArchiveSortOrder.NEWEST_UPLOAD)
    val sortOrder: StateFlow<ArchiveSortOrder> = _sortOrder.asStateFlow()

    private val _realtimeSortOrder = MutableStateFlow(FeedSortOrder.NEWEST)
    val realtimeSortOrder: StateFlow<FeedSortOrder> = _realtimeSortOrder.asStateFlow()

    private val _eraFilter = MutableStateFlow(AnimeEraFilter.ALL)
    val eraFilter: StateFlow<AnimeEraFilter> = _eraFilter.asStateFlow()

    private val _specFilter = MutableStateFlow(AnimeSpecFilter.ALL)
    val specFilter: StateFlow<AnimeSpecFilter> = _specFilter.asStateFlow()

    private val _rawSearchResults = MutableStateFlow<UiState<List<TorrentResource>>>(UiState.Loading)

    val searchResults: StateFlow<UiState<List<TorrentResource>>> = combine(
        _rawSearchResults,
        _specFilter,
        _realtimeSortOrder,
        _sourceMode
    ) { state, spec, rtSort, mode ->
        when (state) {
            is UiState.Success -> {
                val specFiltered = if (spec == AnimeSpecFilter.ALL) {
                    state.data
                } else {
                    state.data.filter { spec.matches(it.title) }
                }
                val finalSorted = if (mode == ExploreSourceMode.REALTIME_BT) {
                    when (rtSort) {
                        FeedSortOrder.NEWEST -> specFiltered.sortedByDescending { it.publishedTimestampMillis }
                        FeedSortOrder.OLDEST -> specFiltered.sortedWith(
                            compareByDescending<TorrentResource> { it.publishedTimestampMillis > 0L }
                                .thenBy { it.publishedTimestampMillis }
                        )
                        FeedSortOrder.MOST_SEEDERS -> specFiltered.sortedByDescending { it.seeders ?: -1 }
                        FeedSortOrder.LARGEST -> specFiltered.sortedByDescending { it.sizeBytes }
                    }
                } else {
                    specFiltered
                }
                UiState.Success(finalSorted)
            }
            else -> state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _currentBtPage = MutableStateFlow(1)
    private val _canLoadMoreBt = MutableStateFlow(true)
    val canLoadMoreBt: StateFlow<Boolean> = _canLoadMoreBt.asStateFlow()

    private val _isLoadingMoreBt = MutableStateFlow(false)
    val isLoadingMoreBt: StateFlow<Boolean> = _isLoadingMoreBt.asStateFlow()

    private val _fallbackNotice = MutableStateFlow<String?>(null)
    val fallbackNotice: StateFlow<String?> = _fallbackNotice.asStateFlow()

    private val _bangumiMode = MutableStateFlow(BangumiBrowseMode.WEEKLY)
    val bangumiMode: StateFlow<BangumiBrowseMode> = _bangumiMode.asStateFlow()

    private val _bangumiQuery = MutableStateFlow("")
    val bangumiQuery: StateFlow<String> = _bangumiQuery.asStateFlow()

    private val _bangumiSubjectsState = MutableStateFlow<UiState<List<AnimeCalendarItem>>>(UiState.Idle)
    val bangumiSubjectsState: StateFlow<UiState<List<AnimeCalendarItem>>> = _bangumiSubjectsState.asStateFlow()

    private val _bangumiOffset = MutableStateFlow(0)
    private val _canLoadMoreBangumi = MutableStateFlow(true)
    val canLoadMoreBangumi: StateFlow<Boolean> = _canLoadMoreBangumi.asStateFlow()

    private val _isLoadingMoreBangumi = MutableStateFlow(false)
    val isLoadingMoreBangumi: StateFlow<Boolean> = _isLoadingMoreBangumi.asStateFlow()

    private val _calendarState = MutableStateFlow<UiState<List<AnimeCalendarDay>>>(UiState.Loading)
    val calendarState: StateFlow<UiState<List<AnimeCalendarDay>>> = _calendarState.asStateFlow()

    private val _selectedWeekday = MutableStateFlow(todayBangumiWeekday())
    val selectedWeekday: StateFlow<Int> = _selectedWeekday.asStateFlow()

    private val _selectedDetail = MutableStateFlow<TorrentResource?>(null)
    val selectedDetail: StateFlow<TorrentResource?> = _selectedDetail.asStateFlow()

    private val _isDetailLoading = MutableStateFlow(false)
    val isDetailLoading: StateFlow<Boolean> = _isDetailLoading.asStateFlow()

    private val _aiState = MutableStateFlow<AiAssistantUiState>(AiAssistantUiState.Idle)
    val aiState: StateFlow<AiAssistantUiState> = _aiState.asStateFlow()

    private var aiJob: Job? = null

    val bookmarkedHashes: StateFlow<Set<String>> = repository.bookmarkedHashesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val remoteClientConfig: StateFlow<RemoteClientConfig> = prefsRepo.remoteClientConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RemoteClientConfig())

    init {
        performSearch()
        loadCalendar()
    }

    fun selectTab(tab: ExploreTab) {
        _activeTab.value = tab
    }

    fun selectSourceMode(mode: ExploreSourceMode) {
        _sourceMode.value = mode
        if (mode == ExploreSourceMode.ARCHIVE_LIBRARY && _query.value.isBlank()) {
            _query.value = "anime"
        }
        performSearch()
    }

    fun selectSortOrder(order: ArchiveSortOrder) {
        _sortOrder.value = order
        performSearch()
    }

    fun selectRealtimeSortOrder(order: FeedSortOrder) {
        _realtimeSortOrder.value = order
    }

    fun selectSpecFilter(spec: AnimeSpecFilter) {
        _specFilter.value = spec
    }

    fun selectEraFilter(era: AnimeEraFilter) {
        _eraFilter.value = era
        if (_sourceMode.value != ExploreSourceMode.ARCHIVE_LIBRARY && era != AnimeEraFilter.ALL) {
            _sourceMode.value = ExploreSourceMode.ARCHIVE_LIBRARY
            if (era == AnimeEraFilter.RETRO_PRE_1990 || era == AnimeEraFilter.CLASSIC_90_00) {
                _sortOrder.value = ArchiveSortOrder.OLDEST_YEAR
            }
        }
        performSearch()
    }

    fun browseOldestArchive() {
        _activeTab.value = ExploreTab.SEARCH
        _sourceMode.value = ExploreSourceMode.ARCHIVE_LIBRARY
        _sortOrder.value = ArchiveSortOrder.OLDEST_YEAR
        _eraFilter.value = AnimeEraFilter.RETRO_PRE_1990
        if (_query.value.isBlank()) _query.value = "anime"
        performSearch()
    }

    fun selectBangumiMode(mode: BangumiBrowseMode) {
        _bangumiMode.value = mode
        when (mode) {
            BangumiBrowseMode.WEEKLY -> {
                if (_calendarState.value !is UiState.Success) loadCalendar()
            }
            BangumiBrowseMode.NEWEST -> loadBangumiSubjects(
                keyword = _bangumiQuery.value,
                era = AnimeEraFilter.RECENT,
                newestFirst = true
            )
            BangumiBrowseMode.OLDEST -> loadBangumiSubjects(
                keyword = _bangumiQuery.value,
                era = AnimeEraFilter.RETRO_PRE_1990,
                newestFirst = false
            )
            BangumiBrowseMode.SEARCH -> loadBangumiSubjects(
                keyword = _bangumiQuery.value,
                era = AnimeEraFilter.ALL,
                newestFirst = null
            )
        }
    }

    fun updateBangumiQuery(newQuery: String) {
        _bangumiQuery.value = newQuery
    }

    fun searchBangumi() {
        val era = when (_bangumiMode.value) {
            BangumiBrowseMode.NEWEST -> AnimeEraFilter.RECENT
            BangumiBrowseMode.OLDEST -> AnimeEraFilter.RETRO_PRE_1990
            else -> {
                _bangumiMode.value = BangumiBrowseMode.SEARCH
                AnimeEraFilter.ALL
            }
        }
        val newestFirst = when (_bangumiMode.value) {
            BangumiBrowseMode.NEWEST -> true
            BangumiBrowseMode.OLDEST -> false
            else -> null
        }
        loadBangumiSubjects(_bangumiQuery.value, era, newestFirst)
    }

    private fun loadBangumiSubjects(
        keyword: String,
        era: AnimeEraFilter,
        newestFirst: Boolean?
    ) {
        _bangumiOffset.value = 0
        _canLoadMoreBangumi.value = true
        _bangumiSubjectsState.value = UiState.Loading
        viewModelScope.launch {
            val res = repository.searchBangumiSubjects(keyword, era, newestFirst, offset = 0)
            _bangumiSubjectsState.value = res.fold(
                onSuccess = { list ->
                    _canLoadMoreBangumi.value = list.size >= 25
                    UiState.Success(list)
                },
                onFailure = { UiState.Error(it.localizedMessage ?: "無法取得 Bangumi 番劇圖鑑") }
            )
        }
    }

    fun loadMoreBangumiSubjects() {
        val current = (_bangumiSubjectsState.value as? UiState.Success)?.data ?: return
        if (_isLoadingMoreBangumi.value || !_canLoadMoreBangumi.value) return

        val nextOffset = _bangumiOffset.value + 30
        val era = when (_bangumiMode.value) {
            BangumiBrowseMode.NEWEST -> AnimeEraFilter.RECENT
            BangumiBrowseMode.OLDEST -> AnimeEraFilter.RETRO_PRE_1990
            else -> AnimeEraFilter.ALL
        }
        val newestFirst = when (_bangumiMode.value) {
            BangumiBrowseMode.NEWEST -> true
            BangumiBrowseMode.OLDEST -> false
            else -> null
        }

        _isLoadingMoreBangumi.value = true
        viewModelScope.launch {
            val res = repository.searchBangumiSubjects(_bangumiQuery.value, era, newestFirst, offset = nextOffset)
            res.onSuccess { extra ->
                _bangumiOffset.value = nextOffset
                _canLoadMoreBangumi.value = extra.size >= 25
                val merged = (current + extra).distinctBy { it.id }
                _bangumiSubjectsState.value = UiState.Success(merged)
            }
            _isLoadingMoreBangumi.value = false
        }
    }

    fun selectWeekday(weekdayId: Int) {
        _selectedWeekday.value = weekdayId
    }

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun selectCategory(category: ArchiveCategory) {
        _selectedCategory.value = category
        performSearch()
    }

    fun quickSearch(keyword: String, mode: ExploreSourceMode = _sourceMode.value) {
        _activeTab.value = ExploreTab.SEARCH
        _sourceMode.value = mode
        _query.value = keyword
        performSearch()
    }

    fun loadCalendar() {
        _calendarState.value = UiState.Loading
        viewModelScope.launch {
            val result = repository.fetchAnimeCalendar()
            _calendarState.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "無法取得每日新番放送表") }
            )
        }
    }

    fun performSearch() {
        val currentQuery = _query.value
        val mode = _sourceMode.value
        val category = _selectedCategory.value
        val sort = _sortOrder.value
        val era = _eraFilter.value

        _currentBtPage.value = 1
        _canLoadMoreBt.value = true
        _fallbackNotice.value = null
        _rawSearchResults.value = UiState.Loading

        viewModelScope.launch {
            if (mode == ExploreSourceMode.REALTIME_BT) {
                val newestFirst = _realtimeSortOrder.value != FeedSortOrder.OLDEST
                val realtimeRes = repository.searchRealtimeBt(currentQuery, newestFirst = newestFirst, page = 1)
                if (realtimeRes.isSuccess) {
                    val list = realtimeRes.getOrDefault(emptyList())
                    _canLoadMoreBt.value = list.size >= 15
                    _rawSearchResults.value = UiState.Success(list)
                    return@launch
                }

                val fallbackQuery = currentQuery.ifBlank { "anime" }
                val archiveFallback = repository.searchArchive(
                    query = fallbackQuery,
                    category = category,
                    sortOrder = ArchiveSortOrder.NEWEST_UPLOAD,
                    eraFilter = AnimeEraFilter.ALL,
                    page = 1
                )
                if (archiveFallback.isSuccess) {
                    val list = archiveFallback.getOrDefault(emptyList())
                    _canLoadMoreBt.value = list.size >= 25
                    _fallbackNotice.value = "即時字幕組站點暫時無法連線，已自動顯示公開典藏庫最新上架資源"
                    _rawSearchResults.value = UiState.Success(list)
                } else {
                    val primaryErr = realtimeRes.exceptionOrNull()?.localizedMessage
                    val fallbackErr = archiveFallback.exceptionOrNull()?.localizedMessage
                    _rawSearchResults.value = UiState.Error(
                        listOfNotNull(primaryErr, fallbackErr).distinct().joinToString("\n").ifBlank {
                            "無法連線至動漫資源伺服器，請確認模擬器或裝置網路連線"
                        }
                    )
                }
            } else {
                val result = repository.searchArchive(
                    query = currentQuery,
                    category = category,
                    sortOrder = sort,
                    eraFilter = era,
                    page = 1
                )
                _rawSearchResults.value = result.fold(
                    onSuccess = { list ->
                        _canLoadMoreBt.value = list.size >= 25
                        UiState.Success(list)
                    },
                    onFailure = { UiState.Error(it.localizedMessage ?: "搜尋失敗，請檢查網路連線") }
                )
            }
        }
    }

    fun loadMoreSearchResults() {
        val current = (_rawSearchResults.value as? UiState.Success)?.data ?: return
        if (_isLoadingMoreBt.value || !_canLoadMoreBt.value) return

        val nextPage = _currentBtPage.value + 1
        val currentQuery = _query.value
        val mode = _sourceMode.value
        val category = _selectedCategory.value
        val sort = _sortOrder.value
        val era = _eraFilter.value

        _isLoadingMoreBt.value = true
        viewModelScope.launch {
            val res = if (mode == ExploreSourceMode.REALTIME_BT && _fallbackNotice.value == null) {
                repository.searchRealtimeBt(
                    query = currentQuery,
                    newestFirst = _realtimeSortOrder.value != FeedSortOrder.OLDEST,
                    page = nextPage
                )
            } else {
                repository.searchArchive(
                    query = currentQuery.ifBlank { "anime" },
                    category = category,
                    sortOrder = sort,
                    eraFilter = era,
                    page = nextPage
                )
            }
            res.onSuccess { extra ->
                _currentBtPage.value = nextPage
                _canLoadMoreBt.value = extra.size >= 10
                val merged = (current + extra).distinctBy { "${it.infoHash}_${it.title}" }
                _rawSearchResults.value = UiState.Success(merged)
            }
            _isLoadingMoreBt.value = false
        }
    }

    fun askAiCompareCurrentResults() {
        val current = (searchResults.value as? UiState.Success)?.data.orEmpty()
        if (current.isEmpty()) {
            _aiState.value = AiAssistantUiState.Error("目前列表尚無候選種子，請先搜尋或載入動漫資源後再進行 AI 版本比對。")
            return
        }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _aiState.value = AiAssistantUiState.Loading
            try {
                var finalText = ""
                aiRepository.streamReleaseComparison(_query.value, current).collect { partial ->
                    finalText = partial
                    _aiState.value = AiAssistantUiState.Streaming(partial)
                }
                _aiState.value = AiAssistantUiState.Success(finalText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ExploreVM", "AI release comparison failed", e)
                _aiState.value = AiAssistantUiState.Error(e.localizedMessage ?: "AI 版本分析失敗，請稍後再試")
            }
        }
    }

    fun askAiRecommendation(userRequest: String) {
        val clean = userRequest.trim()
        if (clean.isBlank()) {
            _aiState.value = AiAssistantUiState.Error("請輸入想找的動畫類型、年代或問題")
            return
        }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _aiState.value = AiAssistantUiState.Loading
            try {
                val libraryTitles = repository.bookmarksFlow.first().map { it.title }
                var finalText = ""
                aiRepository.streamAnimeRecommendation(clean, libraryTitles).collect { partial ->
                    finalText = partial
                    _aiState.value = AiAssistantUiState.Streaming(partial)
                }
                _aiState.value = AiAssistantUiState.Success(finalText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ExploreVM", "AI recommendation failed", e)
                _aiState.value = AiAssistantUiState.Error(e.localizedMessage ?: "AI 選片推薦失敗，請稍後再試")
            }
        }
    }

    fun clearAiState() {
        aiJob?.cancel()
        _aiState.value = AiAssistantUiState.Idle
    }

    fun openResourceDetail(resource: TorrentResource) {
        _selectedDetail.value = resource
        if (resource.archiveIdentifier != null && resource.files.isEmpty()) {
            _isDetailLoading.value = true
            viewModelScope.launch {
                val res = repository.fetchResourceDetails(resource)
                res.onSuccess { enriched ->
                    if (_selectedDetail.value?.infoHash == resource.infoHash) {
                        _selectedDetail.value = enriched
                    }
                }
                _isDetailLoading.value = false
            }
        }
    }

    fun dismissDetail() {
        _selectedDetail.value = null
        _isDetailLoading.value = false
    }

    fun toggleBookmark(resource: TorrentResource, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val isSaved = bookmarkedHashes.value.contains(resource.infoHash.lowercase())
            if (isSaved) {
                repository.removeBookmark(resource.infoHash)
                onFeedback("已移出追番庫")
            } else {
                val res = repository.saveBookmark(resource)
                onFeedback(if (res.isSuccess) "已加入追番庫" else "已儲存至本機（雲端同步失敗）")
            }
        }
    }

    fun pushToRemoteDownloader(resource: TorrentResource, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val config = remoteClientConfig.value
            val target = resource.magnetUri.ifBlank { resource.torrentUrl.orEmpty() }
            val res = repository.pushToRemoteDownloader(config, target)
            res.fold(
                onSuccess = { msg -> onFeedback(msg) },
                onFailure = { err -> onFeedback(err.localizedMessage ?: "推送至遠端下載器失敗") }
            )
        }
    }

    private fun todayBangumiWeekday(): Int {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }
}
