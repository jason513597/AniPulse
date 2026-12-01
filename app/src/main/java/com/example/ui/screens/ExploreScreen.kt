package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AnimeCalendarItem
import com.example.domain.model.AnimeEraFilter
import com.example.domain.model.AnimeSpecFilter
import com.example.domain.model.ArchiveCategory
import com.example.domain.model.ArchiveSortOrder
import com.example.domain.model.ExploreSourceMode
import com.example.domain.model.FeedSortOrder
import com.example.domain.model.TorrentResource
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.IntentActions
import com.example.ui.components.NoBtClientDialog
import com.example.ui.components.ResourceDetailSheet
import com.example.ui.components.TorrentResourceCard
import com.example.ui.viewmodel.ExploreTab
import com.example.ui.viewmodel.ExploreViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onSearchInFeeds: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val sourceMode by viewModel.sourceMode.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val realtimeSortOrder by viewModel.realtimeSortOrder.collectAsStateWithLifecycle()
    val eraFilter by viewModel.eraFilter.collectAsStateWithLifecycle()
    val specFilter by viewModel.specFilter.collectAsStateWithLifecycle()
    val searchState by viewModel.searchResults.collectAsStateWithLifecycle()
    val canLoadMoreBt by viewModel.canLoadMoreBt.collectAsStateWithLifecycle()
    val isLoadingMoreBt by viewModel.isLoadingMoreBt.collectAsStateWithLifecycle()
    val fallbackNotice by viewModel.fallbackNotice.collectAsStateWithLifecycle()
    val bangumiMode by viewModel.bangumiMode.collectAsStateWithLifecycle()
    val bangumiQuery by viewModel.bangumiQuery.collectAsStateWithLifecycle()
    val bangumiSubjectsState by viewModel.bangumiSubjectsState.collectAsStateWithLifecycle()
    val canLoadMoreBangumi by viewModel.canLoadMoreBangumi.collectAsStateWithLifecycle()
    val isLoadingMoreBangumi by viewModel.isLoadingMoreBangumi.collectAsStateWithLifecycle()
    val calendarState by viewModel.calendarState.collectAsStateWithLifecycle()
    val selectedWeekday by viewModel.selectedWeekday.collectAsStateWithLifecycle()
    val bookmarkedHashes by viewModel.bookmarkedHashes.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetail.collectAsStateWithLifecycle()
    val isDetailLoading by viewModel.isDetailLoading.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteClientConfig.collectAsStateWithLifecycle()

    var fallbackMagnetResource by remember { mutableStateOf<TorrentResource?>(null) }
    var selectedCalendarAnime by remember { mutableStateOf<AnimeCalendarItem?>(null) }
    var showAiSheet by remember { mutableStateOf(false) }

    val realtimeTags = remember { listOf("1080p", "HEVC", "BDRip", "SubsPlease", "ANi", "FLAC") }
    val archiveTags = remember { listOf("anime", "ghibli", "1979", "ova", "soundtrack", "manga") }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            imageVector = Icons.Filled.MovieFilter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "AniPulse 番劇探索",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "即時新番 BT、經典老番與 AI 選片分析",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { showAiSheet = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_ai_assistant_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AI 助手")
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ExploreTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ExploreTab.entries.size
                            ),
                            icon = {
                                Icon(
                                    imageVector = if (tab == ExploreTab.SEARCH) Icons.Filled.Search else Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier.testTag("explore_tab_${tab.name}")
                        ) {
                            Text(tab.label, maxLines = 1)
                        }
                    }
                }

                if (activeTab == ExploreTab.SEARCH) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ExploreSourceMode.entries) { mode ->
                            FilterChip(
                                selected = sourceMode == mode,
                                onClick = { viewModel.selectSourceMode(mode) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (mode == ExploreSourceMode.REALTIME_BT) {
                                            Icons.Filled.Bolt
                                        } else {
                                            Icons.Filled.History
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("source_mode_${mode.name}")
                            )
                        }
                        item {
                            SuggestionChip(
                                onClick = { viewModel.browseOldestArchive() },
                                label = { Text("1989 以前最舊老番") },
                                modifier = Modifier.testTag("quick_oldest_anime_chip")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = viewModel::updateQuery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explore_search_input"),
                        placeholder = {
                            Text(
                                if (sourceMode == ExploreSourceMode.REALTIME_BT) {
                                    "搜尋最新番劇（英文/羅馬音/字幕組，留空看今日最新）..."
                                } else {
                                    stringResource(R.string.explore_search_hint)
                                }
                            )
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "搜尋")
                        },
                        trailingIcon = {
                            Row {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            viewModel.updateQuery("")
                                            if (sourceMode == ExploreSourceMode.REALTIME_BT) {
                                                viewModel.performSearch()
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = "清除搜尋")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.performSearch()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("explore_search_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = "執行搜尋",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.performSearch()
                            }
                        )
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        items(AnimeSpecFilter.entries) { spec ->
                            FilterChip(
                                selected = specFilter == spec,
                                onClick = { viewModel.selectSpecFilter(spec) },
                                label = { Text(spec.label) },
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .testTag("spec_chip_${spec.name}")
                            )
                        }
                    }

                    if (sourceMode == ExploreSourceMode.REALTIME_BT) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            items(FeedSortOrder.entries) { rtOrder ->
                                FilterChip(
                                    selected = realtimeSortOrder == rtOrder,
                                    onClick = { viewModel.selectRealtimeSortOrder(rtOrder) },
                                    label = { Text(rtOrder.label) },
                                    modifier = Modifier.heightIn(min = 44.dp)
                                )
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            items(ArchiveCategory.entries) { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = { viewModel.selectCategory(category) },
                                    label = { Text(category.displayName) },
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("category_chip_${category.name}")
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            items(ArchiveSortOrder.entries) { order ->
                                FilterChip(
                                    selected = sortOrder == order,
                                    onClick = { viewModel.selectSortOrder(order) },
                                    label = { Text(order.label) },
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("sort_chip_${order.name}")
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            items(AnimeEraFilter.entries) { era ->
                                FilterChip(
                                    selected = eraFilter == era,
                                    onClick = { viewModel.selectEraFilter(era) },
                                    label = { Text(era.label) },
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("era_chip_${era.name}")
                                )
                            }
                        }
                    }

                    val tags = if (sourceMode == ExploreSourceMode.REALTIME_BT) realtimeTags else archiveTags
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        items(tags) { tag ->
                            SuggestionChip(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.quickSearch(tag)
                                },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        if (activeTab == ExploreTab.SEARCH) {
            fallbackNotice?.let { notice ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 660.dp
                when (val state = searchState) {
                    UiState.Idle, UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = if (sourceMode == ExploreSourceMode.REALTIME_BT) {
                                        "正在抓取即時最新動漫 BT 種子..."
                                    } else {
                                        "正在依「${sortOrder.label} / ${eraFilter.label}」檢索動畫典藏庫..."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is UiState.Error -> {
                        ErrorStatePanel(
                            message = state.message,
                            onRetry = viewModel::performSearch
                        )
                    }
                    is UiState.Success -> {
                        if (state.data.isEmpty()) {
                            EmptyStatePanel(
                                title = "找不到符合的動漫 BT 資源",
                                subtitle = if (specFilter != AnimeSpecFilter.ALL) {
                                    "目前規格篩選「${specFilter.label}」無結果，可切回「全部規格」或載入更多分頁。"
                                } else {
                                    "建議：找最新新番請用「即時最新 BT」；找老番請點選「1989 以前最舊老番」並改用英文關鍵字。"
                                },
                                actionLabel = if (specFilter != AnimeSpecFilter.ALL) "重設規格篩選" else "看最新動漫 BT",
                                onAction = {
                                    if (specFilter != AnimeSpecFilter.ALL) {
                                        viewModel.selectSpecFilter(AnimeSpecFilter.ALL)
                                    } else {
                                        viewModel.quickSearch("", ExploreSourceMode.REALTIME_BT)
                                    }
                                }
                            )
                        } else if (isWide) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.data, key = { it.infoHash + it.title }) { item ->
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
                                        onToggleBookmark = { viewModel.toggleBookmark(item, onShowSnackbar) }
                                    )
                                }
                                if (canLoadMoreBt) {
                                    item(span = { GridItemSpan(2) }) {
                                        LoadMoreButton(isLoadingMoreBt, viewModel::loadMoreSearchResults)
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.data, key = { it.infoHash + it.title }) { item ->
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
                                        onToggleBookmark = { viewModel.toggleBookmark(item, onShowSnackbar) }
                                    )
                                }
                                if (canLoadMoreBt) {
                                    item {
                                        LoadMoreButton(isLoadingMoreBt, viewModel::loadMoreSearchResults)
                                    }
                                }
                                item { Spacer(Modifier.height(16.dp)) }
                            }
                        }
                    }
                }
            }
        } else {
            BangumiCatalogSection(
                bangumiMode = bangumiMode,
                bangumiQuery = bangumiQuery,
                calendarState = calendarState,
                subjectsState = bangumiSubjectsState,
                selectedWeekday = selectedWeekday,
                canLoadMore = canLoadMoreBangumi,
                isLoadingMore = isLoadingMoreBangumi,
                onLoadMore = viewModel::loadMoreBangumiSubjects,
                onSelectMode = viewModel::selectBangumiMode,
                onUpdateQuery = viewModel::updateBangumiQuery,
                onSearchSubjects = viewModel::searchBangumi,
                onSelectWeekday = viewModel::selectWeekday,
                onRetryCalendar = viewModel::loadCalendar,
                onSelectAnime = { selectedCalendarAnime = it },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    if (showAiSheet) {
        val currentCandidates = (searchState as? UiState.Success)?.data.orEmpty()
        AnimeAiAssistantSheet(
            aiState = aiState,
            hasCurrentCandidates = currentCandidates.isNotEmpty(),
            onCompareCurrent = viewModel::askAiCompareCurrentResults,
            onAskRecommendation = viewModel::askAiRecommendation,
            onClear = viewModel::clearAiState,
            onDismiss = { showAiSheet = false }
        )
    }

    selectedCalendarAnime?.let { anime ->
        val searchKeyword = anime.titleOriginal.ifBlank { anime.displayTitle }
        AlertDialog(
            onDismissRequest = { selectedCalendarAnime = null },
            title = { Text(anime.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (anime.titleOriginal.isNotBlank() && anime.titleOriginal != anime.displayTitle) {
                        Text("原名：${anime.titleOriginal}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (anime.airDate.isNotBlank()) {
                        Text("播出 / 公開日期：${anime.airDate}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = "選擇要檢索此番劇的 BT 來源：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedCalendarAnime = null
                                onSearchInFeeds(anime.displayTitle)
                            }
                        ) {
                            Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("搜訂閱源")
                        }
                        OutlinedButton(
                            onClick = {
                                selectedCalendarAnime = null
                                viewModel.quickSearch(searchKeyword, ExploreSourceMode.ARCHIVE_LIBRARY)
                            }
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("搜典藏庫")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedCalendarAnime = null
                        viewModel.quickSearch(searchKeyword, ExploreSourceMode.REALTIME_BT)
                    },
                    modifier = Modifier.testTag("calendar_search_realtime_button")
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("搜即時 BT")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedCalendarAnime = null }) {
                    Text("關閉")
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
private fun LoadMoreButton(
    isLoading: Boolean,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("explore_load_more_button")
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("正在載入下一頁...")
        } else {
            Text("載入更多 BT 資源")
        }
    }
}
