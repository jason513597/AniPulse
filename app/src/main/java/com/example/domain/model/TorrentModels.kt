package com.example.domain.model

import com.example.domain.parser.AnimeReleaseParser
import java.util.Locale

enum class ThemeMode(val label: String) {
    DARK_TECH("深色科技"),
    LIGHT_CLEAN("簡約明亮"),
    SYSTEM("跟隨系統")
}

enum class ArchiveCategory(
    val displayName: String,
    val archiveQueryFilter: String
) {
    ALL_ANIME("全部動畫", "(collection:(animationandcartoons OR anime) OR subject:(anime OR animation))"),
    ANIME_SERIES("動畫番劇", "(collection:anime OR subject:anime)"),
    ANIME_MOVIES("劇場版與短片", "mediatype:movies AND (collection:animationandcartoons OR subject:anime)"),
    ANIME_OST("動漫原聲 OST", "mediatype:audio AND (subject:anime OR title:(anime OR soundtrack OR ost))"),
    MANGA_ARTBOOKS("設定集與漫畫", "mediatype:texts AND (subject:anime OR subject:manga)")
}

enum class ExploreSourceMode(val label: String) {
    REALTIME_BT("即時最新 BT"),
    ARCHIVE_LIBRARY("公開典藏庫（含老番）")
}

enum class ArchiveSortOrder(
    val label: String,
    val archiveSortParam: String
) {
    NEWEST_UPLOAD("最新上架", "publicdate desc"),
    NEWEST_YEAR("年份新→舊", "year desc"),
    OLDEST_YEAR("最舊經典", "year asc"),
    OLDEST_UPLOAD("最早收錄", "publicdate asc"),
    MOST_DOWNLOADED("最多下載", "downloads desc")
}

enum class AnimeEraFilter(
    val label: String,
    val startYear: Int?,
    val endYear: Int?
) {
    ALL("不限年代", null, null),
    RECENT("最新 (2024–2026)", 2024, 2026),
    TWENTY_TENS("2010–2023", 2010, 2023),
    CLASSIC_90_00("1990–2009", 1990, 2009),
    RETRO_PRE_1990("1989 以前老番", 1900, 1989)
}

enum class AnimeSpecFilter(val label: String) {
    ALL("全部規格"),
    RES_1080P("1080P"),
    RES_2160P("2160P/4K"),
    SUB_CHT("繁體中文"),
    SOURCE_BD("BDRip"),
    CODEC_HEVC("HEVC");

    fun matches(title: String): Boolean {
        if (this == ALL) return true
        val specs = AnimeReleaseParser.parseTitle(title)
        val upper = title.uppercase()
        return when (this) {
            ALL -> true
            RES_1080P -> specs.resolution == "1080P"
            RES_2160P -> specs.resolution == "2160P"
            SUB_CHT -> specs.subtitle?.contains("繁") == true || upper.contains("CHT") || upper.contains("BIG5")
            SOURCE_BD -> specs.source == "BDRip"
            CODEC_HEVC -> specs.codec?.startsWith("HEVC") == true
        }
    }
}

enum class BangumiBrowseMode(val label: String) {
    WEEKLY("本季放送表"),
    NEWEST("最新動漫"),
    OLDEST("最舊經典"),
    SEARCH("關鍵字找番")
}

enum class FeedSortOrder(val label: String) {
    NEWEST("最新發布"),
    OLDEST("最早發布"),
    MOST_SEEDERS("做種最多"),
    LARGEST("檔案最大")
}

enum class FeedType(val label: String) {
    RSS("RSS (Mikan / Nyaa / Tosho)"),
    TORZNAB("Torznab (Jackett / Prowlarr)")
}

enum class RemoteClientType(val label: String) {
    NONE("未設定"),
    QBITTORRENT("qBittorrent WebUI"),
    ARIA2("Aria2 JSON-RPC")
}

data class RemoteClientConfig(
    val clientType: RemoteClientType = RemoteClientType.NONE,
    val baseUrl: String = "",
    val username: String = "",
    val passwordOrToken: String = "",
    val defaultSavePath: String = ""
) {
    val isConfigured: Boolean
        get() = clientType != RemoteClientType.NONE && baseUrl.isNotBlank()
}

data class RemoteDownloadTask(
    val id: String,
    val name: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val downloadSpeedBytes: Long,
    val progressPercent: Float,
    val state: String
)

data class AnimeReleaseSpecs(
    val group: String? = null,
    val resolution: String? = null,
    val source: String? = null,
    val codec: String? = null,
    val subtitle: String? = null,
    val episode: String? = null
) {
    fun toBadgeList(): List<String> = listOfNotNull(
        group,
        episode,
        resolution,
        source,
        codec,
        subtitle
    )
}

data class AnimeCalendarItem(
    val id: Int,
    val titleCn: String,
    val titleOriginal: String,
    val airDate: String,
    val weekdayId: Int,
    val imageUrl: String?,
    val watchingCount: Int,
    val ratingScore: Double? = null
) {
    val displayTitle: String
        get() = titleCn.ifBlank { titleOriginal }
}

data class AnimeCalendarDay(
    val weekdayId: Int,
    val labelCn: String,
    val labelJa: String,
    val items: List<AnimeCalendarItem>
)

data class TorrentFileEntry(
    val path: String,
    val sizeBytes: Long
)

data class TorrentResource(
    val infoHash: String,
    val title: String,
    val magnetUri: String,
    val torrentUrl: String? = null,
    val archiveIdentifier: String? = null,
    val sizeBytes: Long = 0L,
    val category: String = "動漫資源",
    val sourceName: String = "Internet Archive",
    val description: String = "",
    val creator: String = "",
    val publishedDate: String = "",
    val publishedTimestampMillis: Long = 0L,
    val downloadsCount: Long = 0L,
    val seeders: Int? = null,
    val peers: Int? = null,
    val fileCount: Int = 0,
    val files: List<TorrentFileEntry> = emptyList(),
    val trackers: List<String> = emptyList(),
    val tag: String = "追番中",
    val notes: String? = null,
    val episodeCurrent: Int = 0,
    val episodeTotal: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ParsedTorrentDetails(
    val infoHashHex: String,
    val name: String,
    val totalSizeBytes: Long,
    val pieceLength: Long,
    val pieceCount: Int,
    val comment: String?,
    val createdBy: String?,
    val creationDateMillis: Long?,
    val isPrivate: Boolean,
    val trackers: List<String>,
    val files: List<TorrentFileEntry>,
    val magnetUri: String
)

data class ParseHistoryItem(
    val infoHash: String,
    val title: String,
    val magnetUri: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val parsedAt: Long
)

data class WatchRule(
    val id: String,
    val keyword: String,
    val preferredSpec: String = "",
    val enabled: Boolean = true,
    val lastMatchedTitle: String? = null,
    val lastMatchedHash: String? = null,
    val lastCheckedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun matches(resource: TorrentResource): Boolean {
        val cleanKeyword = keyword.trim().lowercase()
        if (cleanKeyword.isBlank()) return false
        val haystack = "${resource.title} ${resource.description}".lowercase()
        val keywords = cleanKeyword.split(Regex("""[,，\s]+""")).filter { it.isNotBlank() }
        if (!keywords.all { haystack.contains(it) }) return false

        val spec = preferredSpec.trim().lowercase()
        if (spec.isNotBlank()) {
            val specs = AnimeReleaseParser.parseTitle(resource.title)
            val specHaystack = "${resource.title} ${specs.toBadgeList().joinToString(" ")}".lowercase()
            val specTokens = spec.split(Regex("""[,，\s]+""")).filter { it.isNotBlank() }
            if (!specTokens.all { specHaystack.contains(it) }) return false
        }
        return true
    }
}

data class SubscriptionFeed(
    val id: String,
    val name: String,
    val url: String,
    val feedType: FeedType,
    val apiKey: String? = null,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val includeKeywords: String = "",
    val excludeKeywords: String = "",
    val lastFetchedAt: Long = 0L,
    val itemCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun matchesKeywordRules(resource: TorrentResource): Boolean {
        val haystack = "${resource.title} ${resource.description}".lowercase()
        val includes = includeKeywords
            .split(Regex("""[,，\n]+"""))
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        if (includes.isNotEmpty() && includes.none { haystack.contains(it) }) {
            return false
        }
        val excludes = excludeKeywords
            .split(Regex("""[,，\n]+"""))
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        if (excludes.any { haystack.contains(it) }) {
            return false
        }
        return true
    }
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object AnimeLibraryTags {
    val ALL_TAGS = listOf("全部", "追番中", "待下載", "BD 典藏", "劇場版", "OST 原聲帶", "已完結")
    val EDITABLE_TAGS = ALL_TAGS.filter { it != "全部" }
}

object ByteFormatter {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return if (unitIndex == 0) {
            "${bytes} B"
        } else {
            String.format(Locale.US, "%.2f %s", value, units[unitIndex])
        }
    }

    fun formatCompactCount(count: Long): String {
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }

    fun parseHumanSizeToBytes(rawSize: String): Long {
        val match = Regex("""([\d.]+)\s*(KiB|MiB|GiB|TiB|KB|MB|GB|TB|B)""", RegexOption.IGNORE_CASE)
            .find(rawSize.trim()) ?: return 0L
        val num = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = match.groupValues[2].uppercase()
        val multiplier = when (unit) {
            "KIB", "KB" -> 1024.0
            "MIB", "MB" -> 1024.0 * 1024.0
            "GIB", "GB" -> 1024.0 * 1024.0 * 1024.0
            "TIB", "TB" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            else -> 1.0
        }
        return (num * multiplier).toLong()
    }
}
