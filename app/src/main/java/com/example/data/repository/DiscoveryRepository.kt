package com.example.data.repository

import android.content.Context
import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.FeedDao
import com.example.data.local.FeedEntity
import com.example.data.local.NotificationHelper
import com.example.data.local.ParseHistoryDao
import com.example.data.local.ParseHistoryEntity
import com.example.data.local.WatchRuleDao
import com.example.data.local.WatchRuleEntity
import com.example.data.remote.ArchiveApiService
import com.example.data.remote.BangumiApiService
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.FeedFetcherService
import com.example.data.remote.RemoteDownloaderService
import com.example.domain.model.AnimeCalendarDay
import com.example.domain.model.AnimeCalendarItem
import com.example.domain.model.AnimeEraFilter
import com.example.domain.model.ArchiveCategory
import com.example.domain.model.ArchiveSortOrder
import com.example.domain.model.FeedType
import com.example.domain.model.ParseHistoryItem
import com.example.domain.model.ParsedTorrentDetails
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.RemoteDownloadTask
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.model.WatchRule
import com.example.domain.parser.MagnetUriParser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class FeedFetchAggregateResult(
    val items: List<TorrentResource>,
    val failedFeedNames: List<String>
)

data class WatchScanSummary(
    val rulesChecked: Int,
    val newMatches: List<Pair<WatchRule, TorrentResource>>
)

class DiscoveryRepository(
    private val archiveApi: ArchiveApiService,
    private val bangumiApi: BangumiApiService,
    private val feedFetcher: FeedFetcherService,
    private val remoteDownloader: RemoteDownloaderService,
    private val bookmarkDao: BookmarkDao,
    private val feedDao: FeedDao,
    private val parseHistoryDao: ParseHistoryDao,
    private val watchRuleDao: WatchRuleDao,
    private val cloudSync: CloudSyncRepository
) {
    val bookmarksFlow: Flow<List<TorrentResource>> =
        bookmarkDao.observeAllBookmarks().map { list -> list.map { it.toDomain() } }

    val bookmarkedHashesFlow: Flow<Set<String>> =
        bookmarkDao.observeBookmarkedHashes().map { list -> list.map { it.lowercase() }.toSet() }

    val feedsFlow: Flow<List<SubscriptionFeed>> =
        feedDao.observeAllFeeds().map { list -> list.map { it.toDomain() } }

    val parseHistoryFlow: Flow<List<ParseHistoryItem>> =
        parseHistoryDao.observeRecent().map { list -> list.map { it.toDomain() } }

    val watchRulesFlow: Flow<List<WatchRule>> =
        watchRuleDao.observeAllRules().map { list -> list.map { it.toDomain() } }

    suspend fun ensureDefaultFeedsSeeded() {
        val existing = feedDao.getAllFeedsOnce()
        val legacyIds = setOf(
            "builtin_fosstorrents",
            "builtin_ia_movies",
            "builtin_ia_audio",
            "builtin_anime_tosho",
            "builtin_anime_archive",
            "builtin_anime_cartoons",
            "builtin_anime_audio"
        )
        existing.filter { it.id in legacyIds }.forEach { feedDao.deleteById(it.id) }

        val existingIds = existing.map { it.id }.toSet()
        val now = System.currentTimeMillis()
        val toInsert = mutableListOf<SubscriptionFeed>()

        if ("builtin_anime_moe" !in existingIds) {
            toInsert.add(
                SubscriptionFeed(
                    id = "builtin_anime_moe",
                    name = "萌番組 Bangumi.moe 即時",
                    url = "https://bangumi.moe/api/torrent/latest",
                    feedType = FeedType.RSS,
                    enabled = true,
                    isBuiltIn = true,
                    updatedAt = now + 2000
                )
            )
        }
        if ("builtin_anime_mikan" !in existingIds) {
            toInsert.add(
                SubscriptionFeed(
                    id = "builtin_anime_mikan",
                    name = "蜜柑計劃 Mikan 新番",
                    url = "https://mikanani.me/RSS/Classic",
                    feedType = FeedType.RSS,
                    enabled = true,
                    isBuiltIn = true,
                    updatedAt = now + 1000
                )
            )
        }
        if ("builtin_anime_ia_search" !in existingIds) {
            toInsert.add(
                SubscriptionFeed(
                    id = "builtin_anime_ia_search",
                    name = "Archive 動畫典藏 (最新)",
                    url = "https://archive.org/advancedsearch.php?q=(collection:(animationandcartoons+OR+anime))+AND+format:BitTorrent&sort[]=publicdate+desc&rows=30&output=rss",
                    feedType = FeedType.RSS,
                    enabled = true,
                    isBuiltIn = true,
                    updatedAt = now
                )
            )
        }
        if ("builtin_anime_ia_ost" !in existingIds) {
            toInsert.add(
                SubscriptionFeed(
                    id = "builtin_anime_ia_ost",
                    name = "Archive 動漫音樂 OST",
                    url = "https://archive.org/advancedsearch.php?q=(subject:anime+AND+mediatype:audio)+AND+format:BitTorrent&sort[]=publicdate+desc&rows=25&output=rss",
                    feedType = FeedType.RSS,
                    enabled = false,
                    isBuiltIn = true,
                    updatedAt = now - 1000
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            feedDao.upsertAll(toInsert.map { FeedEntity.fromDomain(it) })
        }
    }

    suspend fun fetchAnimeCalendar(): Result<List<AnimeCalendarDay>> =
        bangumiApi.fetchWeeklyCalendar()

    suspend fun searchBangumiSubjects(
        keyword: String,
        era: AnimeEraFilter,
        newestFirst: Boolean? = null,
        offset: Int = 0
    ): Result<List<AnimeCalendarItem>> = bangumiApi.searchSubjects(keyword, era, newestFirst, offset)

    suspend fun searchRealtimeBt(
        query: String,
        newestFirst: Boolean = true,
        page: Int = 1
    ): Result<List<TorrentResource>> = feedFetcher.fetchRealtimeAnimeBt(query, newestFirst, page)

    suspend fun searchArchive(
        query: String,
        category: ArchiveCategory,
        sortOrder: ArchiveSortOrder = ArchiveSortOrder.NEWEST_UPLOAD,
        eraFilter: AnimeEraFilter = AnimeEraFilter.ALL,
        page: Int = 1
    ): Result<List<TorrentResource>> = archiveApi.search(
        query = query,
        category = category,
        sortOrder = sortOrder,
        eraFilter = eraFilter,
        page = page
    )

    suspend fun fetchResourceDetails(resource: TorrentResource): Result<TorrentResource> {
        val id = resource.archiveIdentifier
            ?: return Result.success(resource)
        return archiveApi.fetchItemMetadata(id, resource)
    }

    suspend fun refreshEnabledFeeds(query: String = ""): FeedFetchAggregateResult = coroutineScope {
        ensureDefaultFeedsSeeded()
        val enabledFeeds = feedDao.getAllFeedsOnce()
            .map { it.toDomain() }
            .filter { it.enabled }

        if (enabledFeeds.isEmpty()) {
            return@coroutineScope FeedFetchAggregateResult(emptyList(), emptyList())
        }

        val results = enabledFeeds.map { feed ->
            async {
                val res = feedFetcher.fetchFeed(feed, query)
                if (res.isSuccess) {
                    val items = res.getOrDefault(emptyList())
                    feedDao.updateFetchStats(feed.id, System.currentTimeMillis(), items.size)
                    feed to Result.success(items)
                } else {
                    feed to Result.failure<List<TorrentResource>>(
                        res.exceptionOrNull() ?: IllegalStateException("抓取失敗")
                    )
                }
            }
        }.awaitAll()

        val allItems = mutableListOf<TorrentResource>()
        val failedNames = mutableListOf<String>()
        for ((feed, result) in results) {
            if (result.isSuccess) {
                allItems.addAll(result.getOrDefault(emptyList()))
            } else {
                failedNames.add(feed.name)
            }
        }
        FeedFetchAggregateResult(
            items = allItems.distinctBy { "${it.sourceName}_${it.infoHash}_${it.title}" },
            failedFeedNames = failedNames
        )
    }

    suspend fun recordParseHistory(details: ParsedTorrentDetails) {
        parseHistoryDao.upsert(
            ParseHistoryEntity(
                infoHash = details.infoHashHex.lowercase(),
                title = details.name,
                magnetUri = details.magnetUri,
                totalSizeBytes = details.totalSizeBytes,
                fileCount = details.files.size,
                parsedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearParseHistory() {
        parseHistoryDao.clearAll()
    }

    suspend fun addWatchRule(keyword: String, preferredSpec: String): Result<Unit> {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isBlank()) {
            return Result.failure(IllegalArgumentException("請輸入追番雷達關鍵字"))
        }
        val rule = WatchRule(
            id = "rule_${System.currentTimeMillis()}_${cleanKeyword.hashCode()}",
            keyword = cleanKeyword,
            preferredSpec = preferredSpec.trim(),
            enabled = true,
            createdAt = System.currentTimeMillis()
        )
        watchRuleDao.upsert(WatchRuleEntity.fromDomain(rule))
        return Result.success(Unit)
    }

    suspend fun toggleWatchRule(id: String, enabled: Boolean) {
        watchRuleDao.setEnabled(id, enabled)
    }

    suspend fun deleteWatchRule(id: String) {
        watchRuleDao.deleteById(id)
    }

    suspend fun runWatchRadarScan(context: Context): Result<WatchScanSummary> {
        return try {
            val rules = watchRuleDao.getEnabledRulesOnce().map { it.toDomain() }
            if (rules.isEmpty()) {
                return Result.success(WatchScanSummary(0, emptyList()))
            }
            val aggregate = refreshEnabledFeeds("")
            val now = System.currentTimeMillis()
            val newMatches = mutableListOf<Pair<WatchRule, TorrentResource>>()

            for (rule in rules) {
                val match = aggregate.items.firstOrNull { rule.matches(it) }
                if (match != null && match.infoHash != rule.lastMatchedHash) {
                    watchRuleDao.updateMatchState(rule.id, match.title, match.infoHash, now)
                    newMatches.add(rule to match)
                    NotificationHelper.postWatchMatchNotification(
                        context = context,
                        ruleKeyword = rule.keyword,
                        matchedTitle = match.title,
                        magnetUri = match.magnetUri,
                        notificationId = rule.id.hashCode()
                    )
                } else {
                    watchRuleDao.updateMatchState(rule.id, rule.lastMatchedTitle, rule.lastMatchedHash, now)
                }
            }
            Result.success(WatchScanSummary(rules.size, newMatches))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveBookmark(
        resource: TorrentResource,
        tag: String = resource.tag,
        notes: String? = resource.notes
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val updated = resource.copy(
            infoHash = resource.infoHash.lowercase(),
            tag = tag.ifBlank { "追番中" },
            notes = notes?.takeIf { it.isNotBlank() },
            updatedAt = now
        )
        val isSignedIn = Firebase.auth.currentUser != null
        bookmarkDao.upsert(BookmarkEntity.fromDomain(updated, syncedWithCloud = false))
        if (isSignedIn) {
            val cloudRes = cloudSync.upsertBookmark(updated)
            if (cloudRes.isSuccess) {
                bookmarkDao.upsert(BookmarkEntity.fromDomain(updated, syncedWithCloud = true))
            }
            return cloudRes
        }
        return Result.success(Unit)
    }

    suspend fun updateBookmarkMeta(
        infoHash: String,
        tag: String,
        notes: String?,
        episodeCurrent: Int = 0,
        episodeTotal: Int = 0
    ): Result<Unit> {
        val normalized = infoHash.lowercase()
        val now = System.currentTimeMillis()
        bookmarkDao.updateTagNotesAndProgress(
            infoHash = normalized,
            tag = tag.ifBlank { "追番中" },
            notes = notes?.takeIf { it.isNotBlank() },
            episodeCurrent = episodeCurrent.coerceAtLeast(0),
            episodeTotal = episodeTotal.coerceAtLeast(0),
            updatedAt = now
        )
        if (Firebase.auth.currentUser != null) {
            return cloudSync.updateBookmarkTagAndNotes(normalized, tag, notes)
        }
        return Result.success(Unit)
    }

    suspend fun updateEpisodeCurrent(infoHash: String, nextEpisode: Int): Result<Unit> {
        val normalized = infoHash.lowercase()
        bookmarkDao.updateEpisodeCurrent(normalized, nextEpisode.coerceAtLeast(0), System.currentTimeMillis())
        return Result.success(Unit)
    }

    suspend fun batchUpdateTag(infoHashes: Set<String>, tag: String): Result<Unit> {
        if (infoHashes.isEmpty()) return Result.success(Unit)
        val normalizedList = infoHashes.map { it.lowercase() }
        val now = System.currentTimeMillis()
        bookmarkDao.updateTagBatch(normalizedList, tag, now)
        if (Firebase.auth.currentUser != null) {
            for (hash in normalizedList) {
                val local = bookmarkDao.getByInfoHash(hash) ?: continue
                cloudSync.updateBookmarkTagAndNotes(hash, tag, local.notes)
            }
        }
        return Result.success(Unit)
    }

    suspend fun batchDeleteBookmarks(infoHashes: Set<String>): Result<Unit> {
        if (infoHashes.isEmpty()) return Result.success(Unit)
        val normalizedList = infoHashes.map { it.lowercase() }
        bookmarkDao.deleteByHashes(normalizedList)
        if (Firebase.auth.currentUser != null) {
            for (hash in normalizedList) {
                cloudSync.deleteBookmark(hash)
            }
        }
        return Result.success(Unit)
    }

    suspend fun removeBookmark(infoHash: String): Result<Unit> {
        val normalized = infoHash.lowercase()
        bookmarkDao.deleteByInfoHash(normalized)
        if (Firebase.auth.currentUser != null) {
            return cloudSync.deleteBookmark(normalized)
        }
        return Result.success(Unit)
    }

    suspend fun addCustomFeed(
        name: String,
        url: String,
        feedType: FeedType,
        apiKey: String?,
        includeKeywords: String = "",
        excludeKeywords: String = ""
    ): Result<Unit> {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.startsWith("http://", true) && !trimmedUrl.startsWith("https://", true)) {
            return Result.failure(IllegalArgumentException("訂閱源網址必須以 http:// 或 https:// 開頭"))
        }
        val feedId = MagnetUriParser.sanitizeFirestoreId("feed_${System.currentTimeMillis()}")
        val feed = SubscriptionFeed(
            id = feedId,
            name = name.trim().ifBlank { "自訂動漫訂閱源" },
            url = trimmedUrl,
            feedType = feedType,
            apiKey = apiKey?.trim()?.takeIf { it.isNotBlank() },
            enabled = true,
            isBuiltIn = false,
            includeKeywords = includeKeywords.trim(),
            excludeKeywords = excludeKeywords.trim(),
            updatedAt = System.currentTimeMillis()
        )
        feedDao.upsert(FeedEntity.fromDomain(feed))
        if (Firebase.auth.currentUser != null) {
            return cloudSync.upsertFeed(feed)
        }
        return Result.success(Unit)
    }

    suspend fun updateFeed(
        existing: SubscriptionFeed,
        name: String,
        url: String,
        feedType: FeedType,
        apiKey: String?,
        includeKeywords: String,
        excludeKeywords: String
    ): Result<Unit> {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.startsWith("http://", true) && !trimmedUrl.startsWith("https://", true)) {
            return Result.failure(IllegalArgumentException("訂閱源網址必須以 http:// 或 https:// 開頭"))
        }
        val updated = existing.copy(
            name = if (existing.isBuiltIn) existing.name else name.trim().ifBlank { existing.name },
            url = if (existing.isBuiltIn) existing.url else trimmedUrl,
            feedType = if (existing.isBuiltIn) existing.feedType else feedType,
            apiKey = apiKey?.trim()?.takeIf { it.isNotBlank() },
            includeKeywords = includeKeywords.trim(),
            excludeKeywords = excludeKeywords.trim(),
            updatedAt = System.currentTimeMillis()
        )
        feedDao.upsert(FeedEntity.fromDomain(updated))
        if (Firebase.auth.currentUser != null && !updated.isBuiltIn) {
            return cloudSync.upsertFeed(updated)
        }
        return Result.success(Unit)
    }

    suspend fun toggleFeedEnabled(feed: SubscriptionFeed, enabled: Boolean): Result<Unit> {
        val now = System.currentTimeMillis()
        feedDao.setEnabled(feed.id, enabled, now)
        if (Firebase.auth.currentUser != null && !feed.isBuiltIn) {
            return cloudSync.upsertFeed(feed.copy(enabled = enabled, updatedAt = now))
        }
        return Result.success(Unit)
    }

    suspend fun deleteFeed(feed: SubscriptionFeed): Result<Unit> {
        feedDao.deleteById(feed.id)
        if (Firebase.auth.currentUser != null && !feed.isBuiltIn) {
            return cloudSync.deleteFeed(feed.id)
        }
        return Result.success(Unit)
    }

    suspend fun testRemoteDownloader(config: RemoteClientConfig): Result<String> =
        remoteDownloader.testConnection(config)

    suspend fun pushToRemoteDownloader(
        config: RemoteClientConfig,
        magnetOrUrl: String
    ): Result<String> = remoteDownloader.pushMagnet(config, magnetOrUrl)

    suspend fun fetchRemoteDownloaderTasks(config: RemoteClientConfig): Result<List<RemoteDownloadTask>> =
        remoteDownloader.fetchTasks(config)

    suspend fun mergeCloudBookmarksIntoLocal(cloudItems: List<TorrentResource>) {
        if (cloudItems.isEmpty()) return
        val localMap = bookmarkDao.getAllBookmarksOnce().associateBy { it.infoHash.lowercase() }
        val toSave = mutableListOf<BookmarkEntity>()
        for (remote in cloudItems) {
            val hash = remote.infoHash.lowercase()
            val local = localMap[hash]
            if (local == null) {
                toSave.add(BookmarkEntity.fromDomain(remote, syncedWithCloud = true))
            } else if (remote.updatedAt >= local.updatedAt) {
                val merged = remote.copy(
                    publishedDate = local.publishedDate,
                    seeders = local.seeders,
                    peers = local.peers,
                    files = BookmarkEntity.decodeFilesJson(local.filesJson),
                    episodeCurrent = local.episodeCurrent,
                    episodeTotal = local.episodeTotal
                )
                toSave.add(BookmarkEntity.fromDomain(merged, syncedWithCloud = true))
            }
        }
        if (toSave.isNotEmpty()) {
            bookmarkDao.upsertAll(toSave)
        }
    }

    suspend fun mergeCloudFeedsIntoLocal(cloudFeeds: List<SubscriptionFeed>) {
        if (cloudFeeds.isEmpty()) return
        val localMap = feedDao.getAllFeedsOnce().associateBy { it.id }
        val toSave = mutableListOf<FeedEntity>()
        for (remote in cloudFeeds) {
            val local = localMap[remote.id]
            if (local == null || remote.updatedAt >= local.updatedAt) {
                toSave.add(
                    FeedEntity.fromDomain(
                        remote.copy(
                            apiKey = local?.apiKey,
                            includeKeywords = local?.includeKeywords.orEmpty(),
                            excludeKeywords = local?.excludeKeywords.orEmpty()
                        )
                    )
                )
            }
        }
        if (toSave.isNotEmpty()) {
            feedDao.upsertAll(toSave)
        }
    }

    suspend fun pushLocalDataToCloud(): Result<Int> {
        if (Firebase.auth.currentUser == null) {
            return Result.failure(IllegalStateException("尚未登入 Google 帳號"))
        }
        var syncedCount = 0
        val localBookmarks = bookmarkDao.getAllBookmarksOnce()
        for (entity in localBookmarks) {
            val res = cloudSync.upsertBookmark(entity.toDomain())
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("書籤同步失敗"))
            }
            bookmarkDao.upsert(entity.copy(syncedWithCloud = true))
            syncedCount++
        }
        val customFeeds = feedDao.getAllFeedsOnce().map { it.toDomain() }.filter { !it.isBuiltIn }
        for (feed in customFeeds) {
            val res = cloudSync.upsertFeed(feed)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("訂閱源同步失敗"))
            }
            syncedCount++
        }
        return Result.success(syncedCount)
    }
}
