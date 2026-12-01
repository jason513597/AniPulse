package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.DiscoveryRepository
import com.example.domain.model.ParseHistoryItem
import com.example.domain.model.ParsedTorrentDetails
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.example.domain.parser.AnimeReleaseParser
import com.example.domain.parser.BencodeParser
import com.example.domain.parser.MagnetUriParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ParserViewModel(
    private val repository: DiscoveryRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _magnetInput = MutableStateFlow("")
    val magnetInput: StateFlow<String> = _magnetInput.asStateFlow()

    private val _parsedState = MutableStateFlow<UiState<ParsedTorrentDetails>>(UiState.Idle)
    val parsedState: StateFlow<UiState<ParsedTorrentDetails>> = _parsedState.asStateFlow()

    private val _customTag = MutableStateFlow("追番中")
    val customTag: StateFlow<String> = _customTag.asStateFlow()

    private val _customNotes = MutableStateFlow("")
    val customNotes: StateFlow<String> = _customNotes.asStateFlow()

    val parseHistory: StateFlow<List<ParseHistoryItem>> = repository.parseHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val remoteClientConfig: StateFlow<RemoteClientConfig> = prefsRepo.remoteClientConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RemoteClientConfig())

    fun updateMagnetInput(input: String) {
        _magnetInput.value = input
    }

    fun updateCustomTag(tag: String) {
        _customTag.value = tag
    }

    fun updateCustomNotes(notes: String) {
        _customNotes.value = notes
    }

    fun parseMagnetUri() {
        val raw = _magnetInput.value.trim()
        if (raw.isBlank()) {
            _parsedState.value = UiState.Error("請先輸入或貼上動漫 magnet:? 連結")
            return
        }
        _parsedState.value = UiState.Loading
        val result = MagnetUriParser.parse(raw)
        _parsedState.value = result.fold(
            onSuccess = { details ->
                viewModelScope.launch { repository.recordParseHistory(details) }
                UiState.Success(details)
            },
            onFailure = { UiState.Error(it.message ?: "磁力連結解析失敗") }
        )
    }

    fun parseTorrentBytes(bytes: ByteArray, fileName: String?) {
        _parsedState.value = UiState.Loading
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                BencodeParser.parseTorrentBytes(bytes)
            }
            _parsedState.value = result.fold(
                onSuccess = { details ->
                    _magnetInput.value = details.magnetUri
                    repository.recordParseHistory(details)
                    UiState.Success(details)
                },
                onFailure = { err ->
                    val prefix = if (!fileName.isNullOrBlank()) "[$fileName] " else ""
                    UiState.Error("$prefix${err.message ?: "種子解析失敗"}")
                }
            )
        }
    }

    fun handleIncomingUri(context: Context, uri: Uri, onFeedback: (String) -> Unit) {
        val rawStr = uri.toString()
        if (uri.scheme.equals("magnet", ignoreCase = true) || rawStr.startsWith("magnet:", ignoreCase = true)) {
            _magnetInput.value = rawStr
            parseMagnetUri()
            onFeedback("已從系統連結載入 Magnet 並解析")
            return
        }
        viewModelScope.launch {
            try {
                val fileName = withContext(Dispatchers.IO) {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
                    }
                }
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val raw = stream.readBytes()
                        if (raw.size > 15 * 1024 * 1024) {
                            throw IllegalArgumentException("種子檔案過大（超過 15 MB 上限）")
                        }
                        raw
                    } ?: throw IllegalStateException("無法讀取種子檔案")
                }
                parseTorrentBytes(bytes, fileName)
                onFeedback("已從外部檔案載入 .torrent 並解析")
            } catch (e: Exception) {
                onFeedback(e.localizedMessage ?: "無法開啟外部種子檔案")
            }
        }
    }

    fun loadFromHistory(item: ParseHistoryItem) {
        _magnetInput.value = item.magnetUri
        parseMagnetUri()
    }

    fun clearParseHistory() {
        viewModelScope.launch {
            repository.clearParseHistory()
        }
    }

    fun addTracker(trackerUrl: String) {
        val details = (_parsedState.value as? UiState.Success)?.data ?: return
        val clean = trackerUrl.trim()
        if (clean.isBlank()) return
        if (details.trackers.any { it.equals(clean, ignoreCase = true) }) return
        updateTrackers(details, details.trackers + clean)
    }

    fun removeTracker(trackerUrl: String) {
        val details = (_parsedState.value as? UiState.Success)?.data ?: return
        updateTrackers(details, details.trackers.filterNot { it == trackerUrl })
    }

    fun appendRecommendedTrackers() {
        val details = (_parsedState.value as? UiState.Success)?.data ?: return
        val merged = (details.trackers + MagnetUriParser.DEFAULT_PUBLIC_TRACKERS).distinct()
        updateTrackers(details, merged)
    }

    private fun updateTrackers(details: ParsedTorrentDetails, newTrackers: List<String>) {
        val rebuiltMagnet = MagnetUriParser.buildMagnetUri(
            infoHashHex = details.infoHashHex,
            displayName = details.name,
            trackers = newTrackers,
            sizeBytes = details.totalSizeBytes
        )
        val updated = details.copy(
            trackers = newTrackers,
            magnetUri = rebuiltMagnet
        )
        _magnetInput.value = rebuiltMagnet
        _parsedState.value = UiState.Success(updated)
    }

    fun clearParsed() {
        _magnetInput.value = ""
        _customNotes.value = ""
        _parsedState.value = UiState.Idle
    }

    fun saveParsedToLibrary(details: ParsedTorrentDetails, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val specs = AnimeReleaseParser.parseTitle(details.name)
            val inferredCategory = when {
                specs.source == "BDRip" -> "BD 典藏"
                specs.codec == "FLAC" -> "動漫音樂 OST"
                details.files.size > 1 -> "全集 / 合集"
                else -> "單話番劇"
            }
            val resource = TorrentResource(
                infoHash = details.infoHashHex,
                title = details.name,
                magnetUri = details.magnetUri,
                sizeBytes = details.totalSizeBytes,
                category = inferredCategory,
                sourceName = specs.group ?: if (details.files.isNotEmpty()) "本機種子解析" else "Magnet 解析",
                description = details.comment.orEmpty(),
                fileCount = details.files.size,
                files = details.files,
                trackers = details.trackers,
                tag = _customTag.value.ifBlank { "追番中" },
                notes = _customNotes.value.takeIf { it.isNotBlank() }
            )
            val res = repository.saveBookmark(resource)
            onFeedback(if (res.isSuccess) "已加入追番庫" else "已存至本機（雲端同步失敗）")
        }
    }

    fun pushToRemoteDownloader(details: ParsedTorrentDetails, onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.pushToRemoteDownloader(remoteClientConfig.value, details.magnetUri)
            res.fold(
                onSuccess = { msg -> onFeedback(msg) },
                onFailure = { err -> onFeedback(err.localizedMessage ?: "推送失敗") }
            )
        }
    }
}
