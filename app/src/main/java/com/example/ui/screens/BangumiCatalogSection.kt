package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.AnimeCalendarDay
import com.example.domain.model.AnimeCalendarItem
import com.example.domain.model.BangumiBrowseMode
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.MetaBadge
import java.util.Locale

@Composable
fun BangumiCatalogSection(
    bangumiMode: BangumiBrowseMode,
    bangumiQuery: String,
    calendarState: UiState<List<AnimeCalendarDay>>,
    subjectsState: UiState<List<AnimeCalendarItem>>,
    selectedWeekday: Int,
    canLoadMore: Boolean,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    onSelectMode: (BangumiBrowseMode) -> Unit,
    onUpdateQuery: (String) -> Unit,
    onSearchSubjects: () -> Unit,
    onSelectWeekday: (Int) -> Unit,
    onRetryCalendar: () -> Unit,
    onSelectAnime: (AnimeCalendarItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BangumiBrowseMode.entries) { mode ->
                    FilterChip(
                        selected = bangumiMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("bangumi_mode_${mode.name}")
                    )
                }
            }

            if (bangumiMode != BangumiBrowseMode.WEEKLY) {
                OutlinedTextField(
                    value = bangumiQuery,
                    onValueChange = onUpdateQuery,
                    placeholder = {
                        Text(
                            when (bangumiMode) {
                                BangumiBrowseMode.NEWEST -> "過濾最新番劇（留空看本季/近年新番）..."
                                BangumiBrowseMode.OLDEST -> "過濾經典老番（留空看 1989 以前經典）..."
                                else -> "輸入番劇中文/日文名稱搜尋全部年代..."
                            }
                        )
                    },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        Row {
                            if (bangumiQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        onUpdateQuery("")
                                        onSearchSubjects()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Clear, contentDescription = "清除")
                                }
                            }
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onSearchSubjects()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bangumi_search_button")
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = "搜尋番劇",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            onSearchSubjects()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bangumi_search_input")
                )
            }
        }

        if (bangumiMode == BangumiBrowseMode.WEEKLY) {
            when (calendarState) {
                UiState.Idle, UiState.Loading -> {
                    LoadingBox("正在載入 Bangumi 本季每日新番放送表...")
                }
                is UiState.Error -> {
                    ErrorStatePanel(
                        message = calendarState.message,
                        onRetry = onRetryCalendar,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is UiState.Success -> {
                    val days = calendarState.data
                    val activeDay = days.firstOrNull { it.weekdayId == selectedWeekday } ?: days.firstOrNull()
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(days, key = { it.weekdayId }) { day ->
                                FilterChip(
                                    selected = day.weekdayId == (activeDay?.weekdayId ?: selectedWeekday),
                                    onClick = { onSelectWeekday(day.weekdayId) },
                                    label = { Text("${day.labelCn} (${day.items.size})") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("weekday_chip_${day.weekdayId}")
                                )
                            }
                        }

                        val itemsList = activeDay?.items.orEmpty()
                        if (itemsList.isEmpty()) {
                            EmptyStatePanel(
                                icon = Icons.Filled.CalendarMonth,
                                title = "今日暫無放送番劇資料",
                                subtitle = "請選擇其他星期或切換至「最新動漫」/「最舊經典」檢視。"
                            )
                        } else {
                            AnimePosterGrid(
                                items = itemsList,
                                canLoadMore = false,
                                isLoadingMore = false,
                                onLoadMore = {},
                                onSelectAnime = onSelectAnime,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        }
                    }
                }
            }
        } else {
            when (subjectsState) {
                UiState.Idle, UiState.Loading -> {
                    LoadingBox(
                        when (bangumiMode) {
                            BangumiBrowseMode.NEWEST -> "正在載入最新動漫作品..."
                            BangumiBrowseMode.OLDEST -> "正在載入 1989 以前最舊經典老番..."
                            else -> "正在搜尋 Bangumi 全部年代動漫..."
                        }
                    )
                }
                is UiState.Error -> {
                    ErrorStatePanel(
                        message = subjectsState.message,
                        onRetry = onSearchSubjects,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is UiState.Success -> {
                    if (subjectsState.data.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Filled.CalendarMonth,
                            title = "找不到符合條件的動漫條目",
                            subtitle = "請嘗試更換中文/日文關鍵字或切換年代模式。",
                            actionLabel = "重新載入",
                            onAction = onSearchSubjects
                        )
                    } else {
                        AnimePosterGrid(
                            items = subjectsState.data,
                            canLoadMore = canLoadMore,
                            isLoadingMore = isLoadingMore,
                            onLoadMore = onLoadMore,
                            onSelectAnime = onSelectAnime,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingBox(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator()
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AnimePosterGrid(
    items: List<AnimeCalendarItem>,
    canLoadMore: Boolean,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    onSelectAnime: (AnimeCalendarItem) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val cols = if (maxWidth >= 660.dp) 3 else 2
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items, key = { it.id }) { anime ->
                AnimeCalendarCard(
                    anime = anime,
                    onClick = { onSelectAnime(anime) }
                )
            }
            if (canLoadMore) {
                item(span = { GridItemSpan(cols) }) {
                    FilledTonalButton(
                        onClick = onLoadMore,
                        enabled = !isLoadingMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("bangumi_load_more_button")
                    ) {
                        if (isLoadingMore) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("正在載入更多動漫...")
                        } else {
                            Text("載入更多動漫條目")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimeCalendarCard(
    anime: AnimeCalendarItem,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("calendar_anime_${anime.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (!anime.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = anime.imageUrl,
                        contentDescription = anime.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                val topBadge = anime.ratingScore?.let {
                    String.format(Locale.US, "★ %.1f", it)
                } ?: anime.watchingCount.takeIf { it > 0 }?.let { "$it 在看" }

                if (topBadge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        MetaBadge(
                            text = topBadge,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            contentColor = MaterialTheme.colorScheme.primary,
                            isMono = true
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = anime.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (anime.airDate.isNotBlank()) {
                    Text(
                        text = anime.airDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
