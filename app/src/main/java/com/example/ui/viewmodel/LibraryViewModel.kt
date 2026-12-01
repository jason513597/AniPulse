package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.CloudSyncRepository
import com.example.data.repository.DiscoveryRepository
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.RemoteDownloadTask
import com.example.domain.model.ThemeMode
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: DiscoveryRepository,
    private val cloudSync: CloudSyncRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val currentUserId: String?
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = prefsRepo.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.DARK_TECH)

    val remoteClientConfig: StateFlow<RemoteClientConfig> = prefsRepo.remoteClientConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RemoteClientConfig())

    private val _selectedTag = MutableStateFlow("全部")
    val selectedTag: StateFlow<String> = _selectedTag.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedHashes = MutableStateFlow<Set<String>>(emptySet())
    val selectedHashes: StateFlow<Set<String>> = _selectedHashes.asStateFlow()

    private val _remoteTasksState = MutableStateFlow<UiState<List<RemoteDownloadTask>>>(UiState.Idle)
    val remoteTasksState: StateFlow<UiState<List<RemoteDownloadTask>>> = _remoteTasksState.asStateFlow()

    private val _isTestingRemote = MutableStateFlow(false)
    val isTestingRemote: StateFlow<Boolean> = _isTestingRemote.asStateFlow()

    val localBookmarks: StateFlow<List<TorrentResource>> = combine(
        repository.bookmarksFlow,
        _selectedTag,
        _searchQuery
    ) { all, tag, q ->
        val query = q.trim().lowercase()
        all.filter { item ->
            val tagOk = tag == "全部" || item.tag == tag
            val queryOk = query.isBlank() ||
                item.title.lowercase().contains(query) ||
                item.infoHash.lowercase().contains(query) ||
                item.notes.orEmpty().lowercase().contains(query)
            tagOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Cloud bookmarks stream is strictly instantiated ONLY when signed in with non-blank uid
    val cloudBookmarksState: StateFlow<UiState<List<TorrentResource>>> =
        if (!currentUserId.isNullOrBlank()) {
            cloudSync.observeBookmarks(currentUserId)
                .onEach { cloudList -> repository.mergeCloudBookmarksIntoLocal(cloudList) }
                .map<List<TorrentResource>, UiState<List<TorrentResource>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("LibraryVM", "Error observing cloud bookmarks", rootError)
                    emit(UiState.Error(rootError.localizedMessage ?: "雲端書籤同步失敗"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Idle)
        }

    init {
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                cloudSync.observeFeeds(currentUserId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w("LibraryVM", "Error observing cloud feeds", firestoreError ?: error)
                    }
                    .collect { cloudFeeds ->
                        repository.mergeCloudFeedsIntoLocal(cloudFeeds)
                    }
            }
        }
    }

    fun selectTag(tag: String) {
        _selectedTag.value = tag
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun toggleSelectionMode() {
        val next = !_isSelectionMode.value
        _isSelectionMode.value = next
        if (!next) {
            _selectedHashes.value = emptySet()
        }
    }

    fun toggleSelectItem(infoHash: String) {
        val normalized = infoHash.lowercase()
        val current = _selectedHashes.value
        _selectedHashes.value = if (normalized in current) current - normalized else current + normalized
    }

    fun selectAllDisplayed() {
        _selectedHashes.value = localBookmarks.value.map { it.infoHash.lowercase() }.toSet()
    }

    fun clearSelection() {
        _selectedHashes.value = emptySet()
    }

    fun batchUpdateTag(tag: String, onFeedback: (String) -> Unit) {
        val hashes = _selectedHashes.value
        if (hashes.isEmpty()) return
        viewModelScope.launch {
            repository.batchUpdateTag(hashes, tag)
            _isSelectionMode.value = false
            _selectedHashes.value = emptySet()
            onFeedback("已批次變更 ${hashes.size} 筆標籤為 #$tag")
        }
    }

    fun batchDeleteSelected(onFeedback: (String) -> Unit) {
        val hashes = _selectedHashes.value
        if (hashes.isEmpty()) return
        viewModelScope.launch {
            repository.batchDeleteBookmarks(hashes)
            _isSelectionMode.value = false
            _selectedHashes.value = emptySet()
            onFeedback("已批次移除 ${hashes.size} 筆收藏")
        }
    }

    fun exportSelectedMagnetsText(): String {
        val selected = _selectedHashes.value
        return localBookmarks.value
            .filter { it.infoHash.lowercase() in selected }
            .joinToString("\n") { it.magnetUri }
    }

    fun updateTagAndNotes(
        infoHash: String,
        tag: String,
        notes: String?,
        episodeCurrent: Int = 0,
        episodeTotal: Int = 0,
        onFeedback: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateBookmarkMeta(
                infoHash = infoHash,
                tag = tag.ifBlank { "追番中" },
                notes = notes,
                episodeCurrent = episodeCurrent,
                episodeTotal = episodeTotal
            )
            onFeedback(if (res.isSuccess) "已更新標籤與追番進度" else "本機已更新（雲端同步失敗）")
        }
    }

    fun adjustEpisodeProgress(resource: TorrentResource, delta: Int) {
        val next = (resource.episodeCurrent + delta).coerceAtLeast(0)
            .let { if (resource.episodeTotal > 0) it.coerceAtMost(resource.episodeTotal) else it }
        viewModelScope.launch {
            repository.updateEpisodeCurrent(resource.infoHash, next)
        }
    }

    fun removeBookmark(infoHash: String, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.removeBookmark(infoHash)
            onFeedback(if (res.isSuccess) "已移除收藏資源" else "本機已移除（雲端同步失敗）")
        }
    }

    fun saveRemoteConfig(config: RemoteClientConfig, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            prefsRepo.saveRemoteClientConfig(config)
            onFeedback("已儲存遠端下載器設定（僅存於本機）")
            if (config.isConfigured) {
                refreshRemoteTasks(config)
            }
        }
    }

    fun testRemoteConnection(config: RemoteClientConfig, onResult: (Result<String>) -> Unit) {
        _isTestingRemote.value = true
        viewModelScope.launch {
            val res = repository.testRemoteDownloader(config)
            _isTestingRemote.value = false
            onResult(res)
            if (res.isSuccess) {
                prefsRepo.saveRemoteClientConfig(config)
                refreshRemoteTasks(config)
            }
        }
    }

    fun refreshRemoteTasks(config: RemoteClientConfig = remoteClientConfig.value) {
        if (!config.isConfigured) {
            _remoteTasksState.value = UiState.Idle
            return
        }
        _remoteTasksState.value = UiState.Loading
        viewModelScope.launch {
            val res = repository.fetchRemoteDownloaderTasks(config)
            _remoteTasksState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "無法讀取遠端下載佇列") }
            )
        }
    }

    fun pushToRemoteDownloader(resource: TorrentResource, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val config = remoteClientConfig.value
            val target = resource.magnetUri.ifBlank { resource.torrentUrl.orEmpty() }
            val res = repository.pushToRemoteDownloader(config, target)
            res.fold(
                onSuccess = { msg ->
                    onFeedback(msg)
                    refreshRemoteTasks(config)
                },
                onFailure = { err -> onFeedback(err.localizedMessage ?: "推送失敗") }
            )
        }
    }

    fun syncNow(onFeedback: (String) -> Unit) {
        if (currentUserId.isNullOrBlank()) {
            onFeedback("請先登入 Google 帳號")
            return
        }
        _isSyncing.value = true
        viewModelScope.launch {
            val res = repository.pushLocalDataToCloud()
            _isSyncing.value = false
            res.fold(
                onSuccess = { count -> onFeedback("已完成同步（上傳 $count 筆項目）") },
                onFailure = { err -> onFeedback("同步失敗：${err.localizedMessage ?: "請稍後再試"}") }
            )
        }
    }
}
