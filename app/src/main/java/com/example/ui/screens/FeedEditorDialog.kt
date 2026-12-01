package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.FeedType
import com.example.domain.model.SubscriptionFeed

@Composable
fun FeedEditorDialog(
    editingFeed: SubscriptionFeed?,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        url: String,
        type: FeedType,
        apiKey: String?,
        includeKeywords: String,
        excludeKeywords: String
    ) -> Unit
) {
    val isBuiltInEdit = editingFeed?.isBuiltIn == true
    var name by remember(editingFeed) { mutableStateOf(editingFeed?.name.orEmpty()) }
    var url by remember(editingFeed) { mutableStateOf(editingFeed?.url.orEmpty()) }
    var feedType by remember(editingFeed) { mutableStateOf(editingFeed?.feedType ?: FeedType.RSS) }
    var apiKey by remember(editingFeed) { mutableStateOf(editingFeed?.apiKey.orEmpty()) }
    var includeKeywords by remember(editingFeed) { mutableStateOf(editingFeed?.includeKeywords.orEmpty()) }
    var excludeKeywords by remember(editingFeed) { mutableStateOf(editingFeed?.excludeKeywords.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (editingFeed == null) stringResource(R.string.feeds_add_title)
                else "編輯訂閱源與關鍵字過濾"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isBuiltInEdit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeedType.entries.forEach { type ->
                            FilterChip(
                                selected = feedType == type,
                                onClick = { feedType = type },
                                label = { Text(if (type == FeedType.RSS) "RSS" else "Torznab") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Text(
                        text = if (feedType == FeedType.RSS) {
                            "支援萌番組 Bangumi.moe、Mikan、Archive 與自訂 RSS 2.0 / Atom（Nyaa 等受 Cloudflare 保護站點建議透過 Prowlarr Torznab 串接）。"
                        } else {
                            "支援自架 Jackett / Prowlarr Torznab API 端點，支援即時番劇關鍵字檢索。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (editingFeed == null && feedType == FeedType.RSS) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = url.contains("bangumi.moe", ignoreCase = true),
                                    onClick = {
                                        name = "萌番組 Bangumi.moe"
                                        url = "https://bangumi.moe/api/torrent/latest"
                                    },
                                    label = { Text("Bangumi.moe") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = url.contains("mikan", ignoreCase = true),
                                    onClick = {
                                        name = "Mikan 蜜柑計劃"
                                        url = "https://mikanani.me/RSS/Classic"
                                    },
                                    label = { Text("Mikan 首頁") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = url.contains("archive.org", ignoreCase = true),
                                    onClick = {
                                        name = "Archive 動畫 RSS"
                                        url = "https://archive.org/advancedsearch.php?q=(collection:(animationandcartoons+OR+anime))+AND+format:BitTorrent&sort[]=publicdate+desc&rows=30&output=rss"
                                    },
                                    label = { Text("Archive 動畫") }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    enabled = !isBuiltInEdit,
                    label = { Text("顯示名稱") },
                    placeholder = { Text("例如：我的追番 RSS / Prowlarr") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("feed_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    enabled = !isBuiltInEdit,
                    label = { Text("訂閱網址 (https://...)") },
                    placeholder = { Text("https://example.com/RSS/MyBangumi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("feed_url_input")
                )
                if (feedType == FeedType.TORZNAB && !isBuiltInEdit) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Torznab API Key (僅存本機，選填)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("feed_apikey_input")
                    )
                }
                OutlinedTextField(
                    value = includeKeywords,
                    onValueChange = { includeKeywords = it },
                    label = { Text("必含關鍵字（逗號分隔，選填）") },
                    placeholder = { Text("例如：1080p, 繁體, CHT") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("feed_include_input")
                )
                OutlinedTextField(
                    value = excludeKeywords,
                    onValueChange = { excludeKeywords = it },
                    label = { Text("排除關鍵字（逗號分隔，選填）") },
                    placeholder = { Text("例如：720p, RAW, 簡體") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("feed_exclude_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        url,
                        feedType,
                        apiKey.takeIf { it.isNotBlank() },
                        includeKeywords,
                        excludeKeywords
                    )
                },
                enabled = url.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_feed_button")
            ) {
                Text(if (editingFeed == null) "新增" else "儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
