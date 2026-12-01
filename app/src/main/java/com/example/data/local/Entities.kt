package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.FeedType
import com.example.domain.model.ParseHistoryItem
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentFileEntry
import com.example.domain.model.TorrentResource
import com.example.domain.model.WatchRule
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val infoHash: String,
    val title: String,
    val magnetUri: String,
    val torrentUrl: String?,
    val archiveIdentifier: String?,
    val sizeBytes: Long,
    val category: String,
    val sourceName: String,
    val description: String,
    val fileCount: Int,
    val trackers: List<String>,
    val tag: String,
    val notes: String?,
    val addedAt: Long,
    val updatedAt: Long,
    val syncedWithCloud: Boolean = false,
    val publishedDate: String = "",
    val seeders: Int? = null,
    val peers: Int? = null,
    val filesJson: String = "[]",
    val episodeCurrent: Int = 0,
    val episodeTotal: Int = 0
) {
    fun toDomain(): TorrentResource = TorrentResource(
        infoHash = infoHash,
        title = title,
        magnetUri = magnetUri,
        torrentUrl = torrentUrl,
        archiveIdentifier = archiveIdentifier,
        sizeBytes = sizeBytes,
        category = category,
        sourceName = sourceName,
        description = description,
        publishedDate = publishedDate,
        seeders = seeders,
        peers = peers,
        fileCount = fileCount,
        files = decodeFilesJson(filesJson),
        trackers = trackers,
        tag = tag,
        notes = notes,
        episodeCurrent = episodeCurrent,
        episodeTotal = episodeTotal,
        addedAt = addedAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(resource: TorrentResource, syncedWithCloud: Boolean = false): BookmarkEntity {
            return BookmarkEntity(
                infoHash = resource.infoHash.lowercase(),
                title = resource.title,
                magnetUri = resource.magnetUri,
                torrentUrl = resource.torrentUrl,
                archiveIdentifier = resource.archiveIdentifier,
                sizeBytes = resource.sizeBytes,
                category = resource.category,
                sourceName = resource.sourceName,
                description = resource.description,
                fileCount = resource.fileCount,
                trackers = resource.trackers,
                tag = resource.tag,
                notes = resource.notes,
                addedAt = resource.addedAt,
                updatedAt = resource.updatedAt,
                syncedWithCloud = syncedWithCloud,
                publishedDate = resource.publishedDate,
                seeders = resource.seeders,
                peers = resource.peers,
                filesJson = encodeFilesJson(resource.files),
                episodeCurrent = resource.episodeCurrent,
                episodeTotal = resource.episodeTotal
            )
        }

        fun encodeFilesJson(files: List<TorrentFileEntry>): String {
            if (files.isEmpty()) return "[]"
            val arr = JSONArray()
            files.take(200).forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("path", entry.path)
                        put("sizeBytes", entry.sizeBytes)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeFilesJson(raw: String): List<TorrentFileEntry> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            return try {
                val arr = JSONArray(raw)
                val out = mutableListOf<TorrentFileEntry>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("path")
                    if (path.isNotBlank()) {
                        out.add(TorrentFileEntry(path = path, sizeBytes = obj.optLong("sizeBytes", 0L)))
                    }
                }
                out
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

@Entity(tableName = "feeds")
data class FeedEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val feedType: String,
    val apiKey: String?,
    val enabled: Boolean,
    val isBuiltIn: Boolean,
    val lastFetchedAt: Long,
    val itemCount: Int,
    val updatedAt: Long,
    val includeKeywords: String = "",
    val excludeKeywords: String = ""
) {
    fun toDomain(): SubscriptionFeed = SubscriptionFeed(
        id = id,
        name = name,
        url = url,
        feedType = enumValues<FeedType>().firstOrNull { it.name == feedType } ?: FeedType.RSS,
        apiKey = apiKey,
        enabled = enabled,
        isBuiltIn = isBuiltIn,
        includeKeywords = includeKeywords,
        excludeKeywords = excludeKeywords,
        lastFetchedAt = lastFetchedAt,
        itemCount = itemCount,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(feed: SubscriptionFeed): FeedEntity = FeedEntity(
            id = feed.id,
            name = feed.name,
            url = feed.url,
            feedType = feed.feedType.name,
            apiKey = feed.apiKey,
            enabled = feed.enabled,
            isBuiltIn = feed.isBuiltIn,
            lastFetchedAt = feed.lastFetchedAt,
            itemCount = feed.itemCount,
            updatedAt = feed.updatedAt,
            includeKeywords = feed.includeKeywords,
            excludeKeywords = feed.excludeKeywords
        )
    }
}

@Entity(tableName = "parse_history")
data class ParseHistoryEntity(
    @PrimaryKey val infoHash: String,
    val title: String,
    val magnetUri: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val parsedAt: Long
) {
    fun toDomain(): ParseHistoryItem = ParseHistoryItem(
        infoHash = infoHash,
        title = title,
        magnetUri = magnetUri,
        totalSizeBytes = totalSizeBytes,
        fileCount = fileCount,
        parsedAt = parsedAt
    )
}

@Entity(tableName = "watch_rules")
data class WatchRuleEntity(
    @PrimaryKey val id: String,
    val keyword: String,
    val preferredSpec: String,
    val enabled: Boolean,
    val lastMatchedTitle: String?,
    val lastMatchedHash: String?,
    val lastCheckedAt: Long,
    val createdAt: Long
) {
    fun toDomain(): WatchRule = WatchRule(
        id = id,
        keyword = keyword,
        preferredSpec = preferredSpec,
        enabled = enabled,
        lastMatchedTitle = lastMatchedTitle,
        lastMatchedHash = lastMatchedHash,
        lastCheckedAt = lastCheckedAt,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(rule: WatchRule): WatchRuleEntity = WatchRuleEntity(
            id = rule.id,
            keyword = rule.keyword,
            preferredSpec = rule.preferredSpec,
            enabled = rule.enabled,
            lastMatchedTitle = rule.lastMatchedTitle,
            lastMatchedHash = rule.lastMatchedHash,
            lastCheckedAt = rule.lastCheckedAt,
            createdAt = rule.createdAt
        )
    }
}
