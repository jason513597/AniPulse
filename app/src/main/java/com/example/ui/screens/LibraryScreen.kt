package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AnimeLibraryTags
import com.example.domain.model.ThemeMode
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.IntentActions
import com.example.ui.components.MetaBadge
import com.example.ui.components.NoBtClientDialog
import com.example.ui.components.ResourceDetailSheet
import com.example.ui.components.TorrentResourceCard
import com.example.ui.viewmodel.LibraryViewModel
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    currentUser: FirebaseUser?,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteClientConfig.collectAsStateWithLifecycle()
    val remoteTasksState by viewModel.remoteTasksState.collectAsStateWithLifecycle()
    val isTestingRemote by viewModel.isTestingRemote.collectAsStateWithLifecycle()
    val bookmarks by viewModel.localBookmarks.collectAsStateWithLifecycle()
    val cloudState by viewModel.cloudBookmarksState.collectAsStateWithLifecycle()
    val selectedTag by viewModel.selectedTag.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedHashes by viewModel.selectedHashes.collectAsStateWithLifecycle()

    var isSigningIn by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<TorrentResource?>(null) }
    var detailBookmark by remember { mutableStateOf<TorrentResource?>(null) }
    var fallbackMagnetResource by remember { mutableStateOf<TorrentResource?>(null) }
    var showRemoteSheet by remember { mutableStateOf(false) }
    var showBatchTagDialog by remember { mutableStateOf(false) }

    val tags = remember { AnimeLibraryTags.ALL_TAGS }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "個人追番庫與設定",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "進度追蹤 • 遠端 NAS 推播 • Google Firestore 同步",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilledTonalButton(
                    onClick = viewModel::toggleSelectionMode,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_batch_mode_button")
                ) {
                    Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSelectionMode) "完成" else "批次")
                }
            }
        }

        if (!isSelectionMode) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("遠端 BT 下載器 (qBittorrent / Aria2)", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = if (remoteConfig.isConfigured) {
                                "已連線設定：${remoteConfig.clientType.label} (${remoteConfig.baseUrl})"
                            } else {
                                "可設定家中 NAS 或電腦的 qBittorrent WebUI / Aria2 RPC，將磁力連結一鍵推送遠端下載。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { showRemoteSheet = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_remote_downloader_button")
                        ) {
                            Text(if (remoteConfig.isConfigured) "管理遠端設定與即時下載佇列" else "設定遠端下載器")
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("視覺外觀模式", style = MaterialTheme.typography.titleMedium)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("theme_mode_${mode.name}")
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (currentUser != null) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                                contentDescription = null,
                                tint = if (currentUser != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (currentUser != null) "Google 追番雲端同步已啟用" else "選配：雲端備份與跨裝置同步",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        if (currentUser == null) {
                            Text(
                                text = "目前所有動漫磁力收藏與自訂訂閱源皆安全儲存在本機（免登入即可使用）。登入 Google 帳號後即可跨裝置同步追番庫與訂閱來源。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    isSigningIn = true
                                    GoogleAuthHelper.onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            onShowSnackbar("已登入 Google 帳號，開始同步追番資料")
                                        },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            onShowSnackbar(msg)
                                        },
                                        onAuthCancelled = { isSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(stringResource(R.string.auth_sign_in_google))
                                }
                            }
                        } else {
                            Text(
                                text = "${currentUser.displayName ?: "Google 使用者"} (${currentUser.email.orEmpty()})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val syncStatusText = when (val cs = cloudState) {
                                is UiState.Success -> "雲端已同步 ${cs.data.size} 筆追番收藏"
                                is UiState.Error -> "雲端狀態異常：${cs.message}"
                                UiState.Loading -> "正在連結 Firestore 即時同步..."
                                UiState.Idle -> "雲端待命"
                            }
                            MetaBadge(
                                text = syncStatusText,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { viewModel.syncNow(onShowSnackbar) },
                                    enabled = !isSyncing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("sync_now_button")
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.sync_now))
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        GoogleAuthHelper.signOut(credentialManager, scope) {
                                            onShowSnackbar("已登出雲端帳號（本機追番資料保留）")
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("google_sign_out_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("登出")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "已選取 ${selectedHashes.size} / ${bookmarks.size} 筆",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (selectedHashes.size == bookmarks.size) viewModel.clearSelection()
                                    else viewModel.selectAllDisplayed()
                                }
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (selectedHashes.size == bookmarks.size) "全不選" else "全選")
                            }
                            FilledTonalButton(
                                onClick = { showBatchTagDialog = true },
                                enabled = selectedHashes.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("改標籤")
                            }
                            FilledTonalButton(
                                onClick = {
                                    val exported = viewModel.exportSelectedMagnetsText()
                                    if (exported.isNotBlank()) {
                                        IntentActions.copyToClipboard(context, "AniPulse Magnets", exported)
                                        onShowSnackbar("已複製 ${selectedHashes.size} 筆磁力連結")
                                    }
                                },
                                enabled = selectedHashes.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("匯出磁力")
                            }
                            OutlinedButton(
                                onClick = { viewModel.batchDeleteSelected(onShowSnackbar) },
                                enabled = selectedHashes.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("刪除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text("搜尋追番名稱、字幕組、InfoHash 或備註...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tags) { tag ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = { viewModel.selectTag(tag) },
                            label = { Text(tag) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (bookmarks.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Bookmarks,
                    title = "追番庫目前沒有符合項目",
                    subtitle = "您可以從「番劇探索」、「動漫訂閱」或「種子解析」將動漫磁力資源加入收藏。"
                )
            }
        } else {
            items(bookmarks, key = { it.infoHash }) { item ->
                val isSelected = selectedHashes.contains(item.infoHash.lowercase())
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            MetaBadge(
                                text = "#${item.tag}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val epLabel = when {
                                item.episodeTotal > 0 -> "第 ${item.episodeCurrent}/${item.episodeTotal} 話"
                                item.episodeCurrent > 0 -> "已看至第 ${item.episodeCurrent} 話"
                                else -> null
                            }
                            if (epLabel != null) {
                                MetaBadge(
                                    text = epLabel,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    isMono = true
                                )
                            }
                            if (!item.notes.isNullOrBlank()) {
                                Text(
                                    text = item.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isSelectionMode) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.adjustEpisodeProgress(item, -1) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "進度減 1 話", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.adjustEpisodeProgress(item, +1) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "進度加 1 話", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { editingBookmark = item },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "編輯標籤與集數", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (item.episodeTotal > 0) {
                        LinearProgressIndicator(
                            progress = { (item.episodeCurrent.toFloat() / item.episodeTotal.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        )
                    }

                    TorrentResourceCard(
                        resource = item,
                        isBookmarked = true,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onCardClick = {
                            if (isSelectionMode) viewModel.toggleSelectItem(item.infoHash)
                            else detailBookmark = item
                        },
                        onCopyMagnet = {
                            IntentActions.copyToClipboard(context, item.title, item.magnetUri)
                            onShowSnackbar("已複製磁力連結")
                        },
                        onOpenExternal = {
                            IntentActions.openMagnetInExternalClient(context, item.magnetUri) {
                                fallbackMagnetResource = item
                            }
                        },
                        onToggleBookmark = {
                            viewModel.removeBookmark(item.infoHash, onShowSnackbar)
                        }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showRemoteSheet) {
        RemoteDownloaderSheet(
            currentConfig = remoteConfig,
            tasksState = remoteTasksState,
            isTesting = isTestingRemote,
            onSaveConfig = { cfg -> viewModel.saveRemoteConfig(cfg, onShowSnackbar) },
            onTestConnection = { cfg ->
                viewModel.testRemoteConnection(cfg) { res ->
                    res.fold(
                        onSuccess = { msg -> onShowSnackbar(msg) },
                        onFailure = { err -> onShowSnackbar(err.localizedMessage ?: "遠端連線失敗") }
                    )
                }
            },
            onRefreshTasks = { viewModel.refreshRemoteTasks() },
            onDismiss = { showRemoteSheet = false }
        )
    }

    if (showBatchTagDialog) {
        AlertDialog(
            onDismissRequest = { showBatchTagDialog = false },
            title = { Text("批次變更追番標籤") },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimeLibraryTags.EDITABLE_TAGS.forEach { tag ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                showBatchTagDialog = false
                                viewModel.batchUpdateTag(tag, onShowSnackbar)
                            },
                            label = { Text(tag) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchTagDialog = false }) { Text("關閉") }
            }
        )
    }

    editingBookmark?.let { target ->
        EditBookmarkMetaDialog(
            resource = target,
            tagOptions = AnimeLibraryTags.EDITABLE_TAGS,
            onDismiss = { editingBookmark = null },
            onConfirm = { newTag, newNotes, curEp, totalEp ->
                viewModel.updateTagAndNotes(target.infoHash, newTag, newNotes, curEp, totalEp, onShowSnackbar)
                editingBookmark = null
            }
        )
    }

    detailBookmark?.let { detail ->
        ResourceDetailSheet(
            resource = detail,
            isBookmarked = true,
            isLoadingFiles = false,
            onDismiss = { detailBookmark = null },
            onCopyMagnet = {
                IntentActions.copyToClipboard(context, detail.title, detail.magnetUri)
                onShowSnackbar("已複製磁力連結")
            },
            onOpenExternal = {
                IntentActions.openMagnetInExternalClient(context, detail.magnetUri) {
                    fallbackMagnetResource = detail
                }
            },
            onDownloadTorrent = { url ->
                IntentActions.openUrlInBrowser(context, url, onShowSnackbar)
            },
            onShare = {
                IntentActions.shareText(context, detail.title, detail.magnetUri)
            },
            onToggleBookmark = {
                viewModel.removeBookmark(detail.infoHash, onShowSnackbar)
                detailBookmark = null
            },
            onPushRemote = if (remoteConfig.isConfigured) {
                { viewModel.pushToRemoteDownloader(detail, onShowSnackbar) }
            } else null
        )
    }

    fallbackMagnetResource?.let { res ->
        NoBtClientDialog(
            onCopyMagnet = {
                IntentActions.copyToClipboard(context, res.title, res.magnetUri)
                onShowSnackbar("已複製磁力連結")
            },
            onShare = {
                IntentActions.shareText(context, res.title, res.magnetUri)
            },
            onDismiss = { fallbackMagnetResource = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditBookmarkMetaDialog(
    resource: TorrentResource,
    tagOptions: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (tag: String, notes: String?, episodeCurrent: Int, episodeTotal: Int) -> Unit
) {
    var selectedTag by remember { mutableStateOf(resource.tag) }
    var notes by remember { mutableStateOf(resource.notes.orEmpty()) }
    var curEpText by remember { mutableStateOf(if (resource.episodeCurrent > 0) resource.episodeCurrent.toString() else "") }
    var totalEpText by remember { mutableStateOf(if (resource.episodeTotal > 0) resource.episodeTotal.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("編輯追番標籤與進度") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = resource.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tagOptions.forEach { tag ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = { selectedTag = tag },
                            label = { Text(tag) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = curEpText,
                        onValueChange = { if (it.all(Char::isDigit)) curEpText = it },
                        label = { Text("目前集數") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = totalEpText,
                        onValueChange = { if (it.all(Char::isDigit)) totalEpText = it },
                        label = { Text("總集數") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("備註 / 觀看心得（選填）") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedTag,
                        notes.takeIf { it.isNotBlank() },
                        curEpText.toIntOrNull() ?: 0,
                        totalEpText.toIntOrNull() ?: 0
                    )
                }
            ) {
                Text("儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
