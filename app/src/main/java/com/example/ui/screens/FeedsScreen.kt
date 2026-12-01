package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.FeedSortOrder
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.IntentActions
import com.example.ui.components.NoBtClientDialog
import com.example.ui.components.ResourceDetailSheet
import com.example.ui.components.TorrentResourceCard
import com.example.ui.viewmodel.FeedsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedsScreen(
    viewModel: FeedsViewModel,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val feeds by viewModel.feeds.collectAsStateWithLifecycle()
    val watchRules by viewModel.watchRules.collectAsStateWithLifecycle()
    val watchRadarEnabled by viewModel.watchRadarEnabled.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteClientConfig.collectAsStateWithLifecycle()
    val feedItemsState by viewModel.feedItemsState.collectAsStateWithLifecycle()
    val bookmarkedHashes by viewModel.bookmarkedHashes.collectAsStateWithLifecycle()
    val filterQuery by viewModel.filterQuery.collectAsStateWithLifecycle()
    val selectedSource by viewModel.selectedSourceFilter.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val failedNotices by viewModel.failedFeedsNotice.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetail.collectAsStateWithLifecycle()
    val isDetailLoading by viewModel.isDetailLoading.collectAsStateWithLifecycle()
    val isScanningRadar by viewModel.isScanningRadar.collectAsStateWithLifecycle()
    val lastScanSummary by viewModel.lastScanSummary.collectAsStateWithLifecycle()

    var showManageSheet by remember { mutableStateOf(false) }
    var showWatchRadarSheet by remember { mutableStateOf(false) }
    var showFeedEditor by remember { mutableStateOf(false) }
    var editingFeed by remember { mutableStateOf<SubscriptionFeed?>(null) }
    var fallbackMagnetResource by remember { mutableStateOf<TorrentResource?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                        imageVector = Icons.Filled.RssFeed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "動漫 RSS / Torznab 訂閱",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "已啟用 ${feeds.count { it.enabled }} / ${feeds.size} 來源 • 雷達規則 ${watchRules.count { it.enabled }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { showWatchRadarSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_watch_radar_button")
                    ) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = "追番雷達通知",
                            tint = if (watchRadarEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showManageSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("manage_feeds_button")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "管理訂閱源")
                    }
                    IconButton(
                        onClick = viewModel::refreshAllFeeds,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_feeds_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "重新整理訂閱")
                    }
                }
            }

            OutlinedTextField(
                value = filterQuery,
                onValueChange = viewModel::updateFilterQuery,
                placeholder = { Text("依番劇名稱、字幕組過濾或搜尋訂閱源...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    viewModel.updateFilterQuery("")
                                    viewModel.refreshAllFeeds()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "清除過濾")
                            }
                        }
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.refreshAllFeeds()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("feeds_search_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = "搜尋訂閱", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.refreshAllFeeds()
                    }
                ),
                modifier = Modifier.fillMaxWidth().testTag("feeds_filter_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        editingFeed = null
                        showFeedEditor = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_feed_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新增訂閱源")
                }
                OutlinedButton(
                    onClick = { showWatchRadarSheet = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("watch_radar_chip_button")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("追番雷達 (${watchRules.size})")
                }
            }

            val enabledSources = remember(feeds) { feeds.filter { it.enabled }.map { it.name } }
            if (enabledSources.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedSource == null,
                            onClick = { viewModel.selectSourceFilter(null) },
                            label = { Text("全部來源") },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                    items(enabledSources) { sourceName ->
                        FilterChip(
                            selected = selectedSource == sourceName,
                            onClick = { viewModel.selectSourceFilter(sourceName) },
                            label = { Text(sourceName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FeedSortOrder.entries) { order ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { viewModel.selectSortOrder(order) },
                        label = { Text(order.label) },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("feed_sort_${order.name}")
                    )
                }
            }

            if (failedNotices.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "部分訂閱源暫時無法連線：${failedNotices.joinToString("、")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val state = feedItemsState) {
                UiState.Idle, UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text("正在抓取動漫 RSS / Torznab 最新種子...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is UiState.Error -> {
                    ErrorStatePanel(
                        message = state.message,
                        onRetry = viewModel::refreshAllFeeds
                    )
                }
                is UiState.Success -> {
                    val displayed = remember(state.data, selectedSource, sortOrder) {
                        val filtered = if (selectedSource == null) state.data
                        else state.data.filter { it.sourceName == selectedSource }
                        when (sortOrder) {
                            FeedSortOrder.NEWEST -> filtered.sortedByDescending { it.publishedTimestampMillis }
                            FeedSortOrder.OLDEST -> filtered.sortedWith(
                                compareByDescending<TorrentResource> { it.publishedTimestampMillis > 0L }
                                    .thenBy { it.publishedTimestampMillis }
                            )
                            FeedSortOrder.MOST_SEEDERS -> filtered.sortedByDescending { it.seeders ?: -1 }
                            FeedSortOrder.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
                        }
                    }
                    if (displayed.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Filled.RssFeed,
                            title = "目前沒有符合條件的動漫訂閱項目",
                            subtitle = "請確認訂閱源已啟用、清空過濾關鍵字，或新增您的 Mikan / Nyaa / Torznab 訂閱網址。",
                            actionLabel = "新增動漫訂閱源",
                            onAction = {
                                editingFeed = null
                                showFeedEditor = true
                            }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayed, key = { "${it.sourceName}_${it.infoHash}_${it.title}" }) { item ->
                                TorrentResourceCard(
                                    resource = item,
                                    isBookmarked = bookmarkedHashes.contains(item.infoHash.lowercase()),
                                    onCardClick = { viewModel.openResourceDetail(item) },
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
                                        viewModel.toggleBookmark(item, onShowSnackbar)
                                    }
                                )
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showManageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showManageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("管理動漫訂閱來源", style = MaterialTheme.typography.titleLarge)
                    TextButton(
                        onClick = {
                            editingFeed = null
                            showFeedEditor = true
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增")
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(feeds, key = { it.id }) { feed ->
                        FeedManageRow(
                            feed = feed,
                            onEdit = {
                                editingFeed = feed
                                showFeedEditor = true
                            },
                            onToggle = { enabled -> viewModel.toggleFeed(feed, enabled) },
                            onDelete = { viewModel.deleteFeed(feed) }
                        )
                    }
                }
            }
        }
    }

    if (showWatchRadarSheet) {
        WatchRadarSheet(
            rules = watchRules,
            periodicEnabled = watchRadarEnabled,
            isScanning = isScanningRadar,
            lastScanSummary = lastScanSummary,
            onTogglePeriodic = { enabled -> viewModel.setWatchRadarPeriodic(context, enabled) },
            onScanNow = { viewModel.scanWatchRulesNow(context) },
            onAddRule = { kw, spec ->
                viewModel.addWatchRule(kw, spec) { res ->
                    res.fold(
                        onSuccess = { onShowSnackbar("已新增追番雷達規則") },
                        onFailure = { err -> onShowSnackbar(err.localizedMessage ?: "新增失敗") }
                    )
                }
            },
            onToggleRule = viewModel::toggleWatchRule,
            onDeleteRule = viewModel::deleteWatchRule,
            onShowSnackbar = onShowSnackbar,
            onDismiss = { showWatchRadarSheet = false }
        )
    }

    if (showFeedEditor) {
        FeedEditorDialog(
            editingFeed = editingFeed,
            onDismiss = { showFeedEditor = false },
            onConfirm = { name, url, type, apiKey, includeKw, excludeKw ->
                val target = editingFeed
                if (target == null) {
                    viewModel.addFeed(name, url, type, apiKey, includeKw, excludeKw) { res ->
                        res.fold(
                            onSuccess = {
                                showFeedEditor = false
                                onShowSnackbar("已新增動漫訂閱源並開始更新")
                            },
                            onFailure = { err ->
                                onShowSnackbar(err.localizedMessage ?: "新增失敗")
                            }
                        )
                    }
                } else {
                    viewModel.updateFeed(target, name, url, type, apiKey, includeKw, excludeKw) { res ->
                        res.fold(
                            onSuccess = {
                                showFeedEditor = false
                                onShowSnackbar("已更新訂閱源與關鍵字規則")
                            },
                            onFailure = { err ->
                                onShowSnackbar(err.localizedMessage ?: "更新失敗")
                            }
                        )
                    }
                }
            }
        )
    }

    selectedDetail?.let { detail ->
        ResourceDetailSheet(
            resource = detail,
            isBookmarked = bookmarkedHashes.contains(detail.infoHash.lowercase()),
            isLoadingFiles = isDetailLoading,
            onDismiss = viewModel::dismissDetail,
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
                viewModel.toggleBookmark(detail, onShowSnackbar)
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

@Composable
private fun FeedManageRow(
    feed: SubscriptionFeed,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val fetchStatText = remember(feed.lastFetchedAt, feed.itemCount) {
        if (feed.lastFetchedAt > 0L) {
            val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(feed.lastFetchedAt))
            "上次更新 $timeStr • ${feed.itemCount} 筆"
        } else {
            "尚未抓取"
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(feed.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${feed.feedType.label} • $fetchStatText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (feed.includeKeywords.isNotBlank() || feed.excludeKeywords.isNotBlank()) {
                    Text(
                        text = buildString {
                            if (feed.includeKeywords.isNotBlank()) append("必含: ${feed.includeKeywords} ")
                            if (feed.excludeKeywords.isNotBlank()) append("排除: ${feed.excludeKeywords}")
                        }.trim(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "編輯訂閱與過濾規則")
                }
                Switch(
                    checked = feed.enabled,
                    onCheckedChange = onToggle
                )
                if (!feed.isBuiltIn) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "刪除訂閱源",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
