package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ByteFormatter
import com.example.domain.model.ParsedTorrentDetails
import com.example.domain.parser.AnimeReleaseParser
import com.example.ui.components.MetaBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FileTypeFilter(val label: String) {
    ALL("全部"),
    VIDEO("影片"),
    SUBTITLE("字幕"),
    AUDIO("音訊")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParsedDetailsCard(
    details: ParsedTorrentDetails,
    tagOptions: List<String>,
    selectedTag: String,
    notes: String,
    remoteConfigured: Boolean,
    onSelectTag: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onAddTracker: (String) -> Unit,
    onRemoveTracker: (String) -> Unit,
    onAppendRecommendedTrackers: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onCopyMagnet: () -> Unit,
    onOpenExternal: () -> Unit,
    onPushRemote: () -> Unit
) {
    var trackersExpanded by remember { mutableStateOf(false) }
    var newTrackerInput by remember { mutableStateOf("") }
    var fileQuery by remember { mutableStateOf("") }
    var fileTypeFilter by remember { mutableStateOf(FileTypeFilter.ALL) }

    val animeSpecs = remember(details.name) { AnimeReleaseParser.parseTitle(details.name) }
    val specBadges = remember(animeSpecs) { animeSpecs.toBadgeList() }

    val filteredFiles = remember(details.files, fileQuery, fileTypeFilter) {
        val q = fileQuery.trim().lowercase()
        details.files.filter { entry ->
            val lowerPath = entry.path.lowercase()
            val matchQuery = q.isBlank() || lowerPath.contains(q)
            val matchType = when (fileTypeFilter) {
                FileTypeFilter.ALL -> true
                FileTypeFilter.VIDEO -> lowerPath.endsWith(".mkv") || lowerPath.endsWith(".mp4") ||
                    lowerPath.endsWith(".avi") || lowerPath.endsWith(".ts") || lowerPath.endsWith(".m2ts")
                FileTypeFilter.SUBTITLE -> lowerPath.endsWith(".ass") || lowerPath.endsWith(".ssa") ||
                    lowerPath.endsWith(".srt") || lowerPath.endsWith(".sup")
                FileTypeFilter.AUDIO -> lowerPath.endsWith(".flac") || lowerPath.endsWith(".mp3") ||
                    lowerPath.endsWith(".aac") || lowerPath.endsWith(".mka") || lowerPath.endsWith(".wav")
            }
            matchQuery && matchType
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = details.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaBadge(
                    text = if (details.totalSizeBytes > 0L) ByteFormatter.formatBytes(details.totalSizeBytes) else "大小未標記",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    isMono = true
                )
                MetaBadge(
                    text = if (details.isPrivate) "Private 私有種子" else "Public 公開 DHT",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                specBadges.forEach { badge ->
                    MetaBadge(
                        text = badge,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                        isMono = true
                    )
                }
                if (details.pieceCount > 0) {
                    MetaBadge(
                        text = "${details.pieceCount} 區塊 (${ByteFormatter.formatBytes(details.pieceLength)})",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        isMono = true
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "SHA-1 INFOHASH",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = details.infoHashHex,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (!details.createdBy.isNullOrBlank() || details.creationDateMillis != null || !details.comment.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    details.createdBy?.let {
                        Text("建立工具：$it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    details.creationDateMillis?.let { millis ->
                        val dateText = remember(millis) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
                        }
                        Text("建立時間：$dateText", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    details.comment?.let {
                        Text("備註說明：$it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            TextButton(
                onClick = { trackersExpanded = !trackersExpanded },
                modifier = Modifier.fillMaxWidth().testTag("toggle_trackers_editor")
            ) {
                Text("Tracker 編輯器 (${details.trackers.size})", modifier = Modifier.weight(1f))
                Icon(
                    if (trackersExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(visible = trackersExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTrackerInput,
                            onValueChange = { newTrackerInput = it },
                            placeholder = { Text("udp:// 或 https:// tracker...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                onAddTracker(newTrackerInput)
                                newTrackerInput = ""
                            },
                            enabled = newTrackerInput.isNotBlank(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "新增 Tracker", modifier = Modifier.size(18.dp))
                        }
                    }
                    OutlinedButton(
                        onClick = onAppendRecommendedTrackers,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) {
                        Text("一鍵補全預設公開 Tracker")
                    }
                    details.trackers.forEach { tracker ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tracker,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            IconButton(
                                onClick = { onRemoveTracker(tracker) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "移除 Tracker",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (details.files.isNotEmpty()) {
                Text(
                    text = "完整檔案瀏覽 (${filteredFiles.size} / ${details.files.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = fileQuery,
                    onValueChange = { fileQuery = it },
                    placeholder = { Text("搜尋集數或檔名（如 01、OP、.ass）...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("parser_file_search_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FileTypeFilter.entries) { filter ->
                        FilterChip(
                            selected = fileTypeFilter == filter,
                            onClick = { fileTypeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredFiles) { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = file.path,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = ByteFormatter.formatBytes(file.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("追番分類標籤與備註", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tagOptions) { tag ->
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { onSelectTag(tag) },
                        label = { Text(tag) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = onUpdateNotes,
                label = { Text("觀看進度／備註（選填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveToLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("parser_save_library_button")
                ) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("加入追番庫")
                }
                FilledTonalButton(
                    onClick = onOpenExternal,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("parser_open_external_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("下載器開啟")
                }
            }

            if (remoteConfigured) {
                FilledTonalButton(
                    onClick = onPushRemote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("parser_push_remote_button")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("推送至遠端下載器 (NAS / PC)")
                }
            }

            OutlinedButton(
                onClick = onCopyMagnet,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("parser_copy_magnet_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("複製標準化 Magnet 連結")
            }
        }
    }
}
