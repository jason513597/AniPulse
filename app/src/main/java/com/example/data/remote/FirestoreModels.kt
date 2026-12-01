package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.FeedType
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CloudBookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val infoHash: String = "",
    val title: String = "",
    val magnetUri: String = "",
    val torrentUrl: String? = null,
    val sizeBytes: Long = 0L,
    val category: String = "",
    val sourceName: String = "",
    val tag: String = "",
    val notes: String? = null,
    val fileCount: Long = 0L,
    val trackers: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toDomain(): TorrentResource {
        val updatedMillis = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val createdMillis = createdAt?.toDate()?.time ?: updatedMillis
        return TorrentResource(
            infoHash = infoHash.ifBlank { id },
            title = title,
            magnetUri = magnetUri,
            torrentUrl = torrentUrl,
            sizeBytes = sizeBytes,
            category = category.ifBlank { "公開資源" },
            sourceName = sourceName.ifBlank { "雲端同步" },
            fileCount = fileCount.toInt(),
            trackers = trackers,
            tag = tag.ifBlank { "待下載" },
            notes = notes,
            addedAt = createdMillis,
            updatedAt = updatedMillis
        )
    }

    companion object {
        fun toCreateMap(uid: String, resource: TorrentResource): Map<String, Any> {
            val raw = mutableMapOf<String, Any?>(
                "userId" to uid,
                "infoHash" to resource.infoHash.lowercase().take(128),
                "title" to resource.title.take(300).ifBlank { "Untitled" },
                "magnetUri" to resource.magnetUri.take(4000),
                "torrentUrl" to resource.torrentUrl?.take(1000)?.takeIf { it.isNotBlank() },
                "sizeBytes" to resource.sizeBytes.coerceAtLeast(0L),
                "category" to resource.category.take(60).ifBlank { "公開資源" },
                "sourceName" to resource.sourceName.take(100).ifBlank { "Local" },
                "tag" to resource.tag.take(50).ifBlank { "待下載" },
                "notes" to resource.notes?.take(1000)?.takeIf { it.isNotBlank() },
                "fileCount" to resource.fileCount.coerceAtLeast(0),
                "trackers" to resource.trackers.filter { it.isNotBlank() }.take(30),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return raw.filterValues { it != null } as Map<String, Any>
        }

        fun toUpdateMap(resource: TorrentResource): Map<String, Any> {
            val raw = mutableMapOf<String, Any?>(
                "title" to resource.title.take(300).ifBlank { "Untitled" },
                "magnetUri" to resource.magnetUri.take(4000),
                "torrentUrl" to resource.torrentUrl?.take(1000)?.takeIf { it.isNotBlank() },
                "sizeBytes" to resource.sizeBytes.coerceAtLeast(0L),
                "category" to resource.category.take(60).ifBlank { "公開資源" },
                "sourceName" to resource.sourceName.take(100).ifBlank { "Local" },
                "tag" to resource.tag.take(50).ifBlank { "待下載" },
                "notes" to resource.notes?.take(1000)?.takeIf { it.isNotBlank() },
                "fileCount" to resource.fileCount.coerceAtLeast(0),
                "trackers" to resource.trackers.filter { it.isNotBlank() }.take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return raw.filterValues { it != null } as Map<String, Any>
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudFeed(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val feedType: String = "RSS",
    val enabled: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toDomain(): SubscriptionFeed {
        val updatedMillis = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val parsedType = enumValues<FeedType>().firstOrNull { it.name == feedType } ?: FeedType.RSS
        return SubscriptionFeed(
            id = id,
            name = name,
            url = url,
            feedType = parsedType,
            enabled = enabled,
            isBuiltIn = false,
            updatedAt = updatedMillis
        )
    }

    companion object {
        fun toCreateMap(uid: String, feed: SubscriptionFeed): Map<String, Any> {
            return mapOf(
                "userId" to uid,
                "name" to feed.name.take(120).ifBlank { "Custom Feed" },
                "url" to feed.url.take(1000),
                "feedType" to feed.feedType.name,
                "enabled" to feed.enabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}
