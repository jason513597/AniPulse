package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchRadarWorker
import com.example.data.repository.DiscoveryRepository
import com.example.domain.model.FeedSortOrder
import com.example.domain.model.FeedType
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.example.domain.model.WatchRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FeedsViewModel(
    private val repository: DiscoveryRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    val feeds: StateFlow<List<SubscriptionFeed>> = repository.feedsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val watchRules: StateFlow<List<WatchRule>> = repository.watchRulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val watchRadarEnabled: StateFlow<Boolean> = prefsRepo.watchRadarEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val remoteClientConfig: StateFlow<RemoteClientConfig> = prefsRepo.remoteClientConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RemoteClientConfig())

    val bookmarkedHashes: StateFlow<Set<String>> = repository.bookmarkedHashesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val _feedItemsState = MutableStateFlow<UiState<List<TorrentResource>>>(UiState.Loading)
    val feedItemsState: StateFlow<UiState<List<TorrentResource>>> = _feedItemsState.asStateFlow()

    private val _filterQuery = MutableStateFlow("")
    val filterQuery: StateFlow<String> = _filterQuery.asStateFlow()

    private val _selectedSourceFilter = MutableStateFlow<String?>(null)
    val selectedSourceFilter: StateFlow<String?> = _selectedSourceFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(FeedSortOrder.NEWEST)
    val sortOrder: StateFlow<FeedSortOrder> = _sortOrder.asStateFlow()

    private val _failedFeedsNotice = MutableStateFlow<List<String>>(emptyList())
    val failedFeedsNotice: StateFlow<List<String>> = _failedFeedsNotice.asStateFlow()

    private val _selectedDetail = MutableStateFlow<TorrentResource?>(null)
    val selectedDetail: StateFlow<TorrentResource?> = _selectedDetail.asStateFlow()

    private val _isDetailLoading = MutableStateFlow(false)
    val isDetailLoading: StateFlow<Boolean> = _isDetailLoading.asStateFlow()

    private val _isScanningRadar = MutableStateFlow(false)
    val isScanningRadar: StateFlow<Boolean> = _isScanningRadar.asStateFlow()

    private val _lastScanSummary = MutableStateFlow<String?>(null)
    val lastScanSummary: StateFlow<String?> = _lastScanSummary.asStateFlow()

    init {
        refreshAllFeeds()
    }

    fun updateFilterQuery(q: String) {
        _filterQuery.value = q
    }

    fun searchAcrossFeeds(keyword: String) {
        _filterQuery.value = keyword
        refreshAllFeeds()
    }

    fun selectSourceFilter(sourceName: String?) {
        _selectedSourceFilter.value = sourceName
    }

    fun selectSortOrder(order: FeedSortOrder) {
        _sortOrder.value = order
    }

    fun refreshAllFeeds() {
        _feedItemsState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val aggregate = repository.refreshEnabledFeeds(_filterQuery.value)
                _failedFeedsNotice.value = aggregate.failedFeedNames
                if (aggregate.items.isEmpty() && aggregate.failedFeedNames.isNotEmpty()) {
                    _feedItemsState.value = UiState.Error(
                        "無法連線至訂閱源：${aggregate.failedFeedNames.joinToString("、")}"
                    )
                } else {
                    _feedItemsState.value = UiState.Success(aggregate.items)
                }
            } catch (e: Exception) {
                _feedItemsState.value = UiState.Error(e.localizedMessage ?: "訂閱更新失敗")
            }
        }
    }

    fun addFeed(
        name: String,
        url: String,
        feedType: FeedType,
        apiKey: String?,
        includeKeywords: String,
        excludeKeywords: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.addCustomFeed(name, url, feedType, apiKey, includeKeywords, excludeKeywords)
            onResult(res)
            if (res.isSuccess) {
                refreshAllFeeds()
            }
        }
    }

    fun updateFeed(
        existing: SubscriptionFeed,
        name: String,
        url: String,
        feedType: FeedType,
        apiKey: String?,
        includeKeywords: String,
        excludeKeywords: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateFeed(existing, name, url, feedType, apiKey, includeKeywords, excludeKeywords)
            onResult(res)
            if (res.isSuccess) {
                refreshAllFeeds()
            }
        }
    }

    fun toggleFeed(feed: SubscriptionFeed, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleFeedEnabled(feed, enabled)
            refreshAllFeeds()
        }
    }

    fun deleteFeed(feed: SubscriptionFeed) {
        viewModelScope.launch {
            repository.deleteFeed(feed)
            refreshAllFeeds()
        }
    }

    fun addWatchRule(keyword: String, preferredSpec: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.addWatchRule(keyword, preferredSpec)
            onResult(res)
        }
    }

    fun toggleWatchRule(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleWatchRule(id, enabled)
        }
    }

    fun deleteWatchRule(id: String) {
        viewModelScope.launch {
            repository.deleteWatchRule(id)
        }
    }

    fun setWatchRadarPeriodic(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWatchRadarEnabled(enabled)
            if (enabled) {
                WatchRadarWorker.schedule(context.applicationContext)
            } else {
                WatchRadarWorker.cancel(context.applicationContext)
            }
        }
    }

    fun scanWatchRulesNow(context: Context) {
        if (_isScanningRadar.value) return
        _isScanningRadar.value = true
        viewModelScope.launch {
            val res = repository.runWatchRadarScan(context.applicationContext)
            _lastScanSummary.value = res.fold(
                onSuccess = { summary ->
                    if (summary.rulesChecked == 0) {
                        "尚未建立啟用中的追番雷達規則"
                    } else if (summary.newMatches.isEmpty()) {
                        "已掃描 ${summary.rulesChecked} 條規則，暫無新更新集數"
                    } else {
                        "命中 ${summary.newMatches.size} 個新更新：${summary.newMatches.joinToString("、") { it.first.keyword }}"
                    }
                },
                onFailure = { err -> "掃描失敗：${err.localizedMessage ?: "請稍後再試"}" }
            )
            _isScanningRadar.value = false
        }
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
                onFailure = { err -> onFeedback(err.localizedMessage ?: "推送失敗") }
            )
        }
    }
}
