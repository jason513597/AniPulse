package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AnimeLibraryTags
import com.example.domain.model.ByteFormatter
import com.example.domain.model.ParsedTorrentDetails
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.IntentActions
import com.example.ui.components.NoBtClientDialog
import com.example.ui.viewmodel.ParserViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ParserScreen(
    viewModel: ParserViewModel,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val magnetInput by viewModel.magnetInput.collectAsStateWithLifecycle()
    val parsedState by viewModel.parsedState.collectAsStateWithLifecycle()
    val customTag by viewModel.customTag.collectAsStateWithLifecycle()
    val customNotes by viewModel.customNotes.collectAsStateWithLifecycle()
    val parseHistory by viewModel.parseHistory.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteClientConfig.collectAsStateWithLifecycle()

    var showNoClientDialog by remember { mutableStateOf<ParsedTorrentDetails?>(null) }
    val tagOptions = remember { AnimeLibraryTags.EDITABLE_TAGS }

    val torrentFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = stream.readBytes()
                    if (raw.size > 15 * 1024 * 1024) {
                        throw IllegalArgumentException("種子檔案過大（超過 15 MB 上限）")
                    }
                    raw
                } ?: throw IllegalStateException("無法讀取選取的檔案")
                viewModel.parseTorrentBytes(bytes, fileName)
            } catch (e: Exception) {
                onShowSnackbar(e.localizedMessage ?: "讀取 .torrent 檔案失敗")
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "動漫種子與磁力解析台",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "支援外部 magnet/.torrent 開啟、Tracker 編輯與多集數檔案搜尋",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = magnetInput,
                        onValueChange = viewModel::updateMagnetInput,
                        label = { Text("動漫 Magnet 磁力連結") },
                        placeholder = { Text(stringResource(R.string.parser_magnet_hint)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parser_magnet_input"),
                        trailingIcon = {
                            if (magnetInput.isNotEmpty()) {
                                IconButton(
                                    onClick = viewModel::clearParsed,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Clear, contentDescription = "清除輸入")
                                }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = viewModel::parseMagnetUri,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("parse_magnet_button")
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("解析磁力")
                        }
                        OutlinedButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) {
                                    viewModel.updateMagnetInput(clip)
                                    viewModel.parseMagnetUri()
                                } else {
                                    onShowSnackbar("剪貼簿目前沒有文字內容")
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("paste_magnet_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("貼上解析")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FilledTonalButton(
                        onClick = {
                            torrentFileLauncher.launch(arrayOf("application/x-bittorrent", "*/*"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pick_torrent_file_button")
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.parser_pick_torrent))
                    }
                }
            }
        }

        when (val state = parsedState) {
            UiState.Idle -> {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.FileOpen,
                        title = "準備好解析任何動漫 BT 資源",
                        subtitle = "貼上磁力連結、從瀏覽器直接開啟 .torrent，或選取本機種子檔，即時解析字幕組規格與檔案清單。"
                    )
                }
            }
            UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    ErrorStatePanel(
                        message = state.message,
                        onRetry = {
                            if (magnetInput.isNotBlank()) viewModel.parseMagnetUri()
                        }
                    )
                }
            }
            is UiState.Success -> {
                val details = state.data
                item {
                    ParsedDetailsCard(
                        details = details,
                        tagOptions = tagOptions,
                        selectedTag = customTag,
                        notes = customNotes,
                        remoteConfigured = remoteConfig.isConfigured,
                        onSelectTag = viewModel::updateCustomTag,
                        onUpdateNotes = viewModel::updateCustomNotes,
                        onAddTracker = viewModel::addTracker,
                        onRemoveTracker = viewModel::removeTracker,
                        onAppendRecommendedTrackers = viewModel::appendRecommendedTrackers,
                        onSaveToLibrary = {
                            viewModel.saveParsedToLibrary(details, onShowSnackbar)
                        },
                        onCopyMagnet = {
                            IntentActions.copyToClipboard(context, details.name, details.magnetUri)
                            onShowSnackbar("已複製轉換後的 Magnet 連結")
                        },
                        onOpenExternal = {
                            IntentActions.openMagnetInExternalClient(context, details.magnetUri) {
                                showNoClientDialog = details
                            }
                        },
                        onPushRemote = {
                            viewModel.pushToRemoteDownloader(details, onShowSnackbar)
                        }
                    )
                }
            }
        }

        if (parseHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("最近解析紀錄 (${parseHistory.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = viewModel::clearParseHistory) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清除")
                    }
                }
            }
            items(parseHistory, key = { it.infoHash }) { item ->
                val dateLabel = remember(item.parsedAt) {
                    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.parsedAt))
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { viewModel.loadFromHistory(item) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$dateLabel • ${ByteFormatter.formatBytes(item.totalSizeBytes)} • ${item.infoHash.take(10).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    showNoClientDialog?.let { details ->
        NoBtClientDialog(
            onCopyMagnet = {
                IntentActions.copyToClipboard(context, details.name, details.magnetUri)
                onShowSnackbar("已複製磁力連結")
            },
            onShare = {
                IntentActions.shareText(context, details.name, details.magnetUri)
            },
            onDismiss = { showNoClientDialog = null }
        )
    }
}
