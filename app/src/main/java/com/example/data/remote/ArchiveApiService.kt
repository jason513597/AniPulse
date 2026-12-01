package com.example.data.remote

import com.example.domain.model.AnimeEraFilter
import com.example.domain.model.ArchiveCategory
import com.example.domain.model.ArchiveSortOrder
import com.example.domain.model.TorrentFileEntry
import com.example.domain.model.TorrentResource
import com.example.domain.parser.MagnetUriParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class ArchiveApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun search(
        query: String,
        category: ArchiveCategory,
        sortOrder: ArchiveSortOrder = ArchiveSortOrder.NEWEST_UPLOAD,
        eraFilter: AnimeEraFilter = AnimeEraFilter.ALL,
        page: Int = 1,
        rows: Int = 30
    ): Result<List<TorrentResource>> = withContext(Dispatchers.IO) {
        try {
            val cleanQuery = query
                .replace(Regex("""[+\-&|!(){}\[\]^"~*?:\\/]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            val fullQuery = buildString {
                if (cleanQuery.isNotBlank()) {
                    append("($cleanQuery) AND ")
                }
                append(category.archiveQueryFilter)
                val startYear = eraFilter.startYear
                val endYear = eraFilter.endYear
                if (startYear != null && endYear != null) {
                    append(" AND year:[$startYear TO $endYear]")
                } else if (sortOrder == ArchiveSortOrder.NEWEST_YEAR || sortOrder == ArchiveSortOrder.OLDEST_YEAR) {
                    append(" AND year:[1900 TO 2030]")
                }
                append(" AND format:BitTorrent")
            }

            val url = "https://archive.org/advancedsearch.php".toHttpUrl().newBuilder()
                .addQueryParameter("q", fullQuery)
                .addQueryParameter("fl[]", "identifier")
                .addQueryParameter("fl[]", "title")
                .addQueryParameter("fl[]", "description")
                .addQueryParameter("fl[]", "mediatype")
                .addQueryParameter("fl[]", "item_size")
                .addQueryParameter("fl[]", "downloads")
                .addQueryParameter("fl[]", "btih")
                .addQueryParameter("fl[]", "publicdate")
                .addQueryParameter("fl[]", "date")
                .addQueryParameter("fl[]", "year")
                .addQueryParameter("fl[]", "creator")
                .addQueryParameter("sort[]", sortOrder.archiveSortParam)
                .addQueryParameter("rows", rows.toString())
                .addQueryParameter("page", page.toString())
                .addQueryParameter("output", "json")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "AniPulse-Android/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Internet Archive 回應錯誤 (HTTP ${response.code})")
                    )
                }
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()

                val results = mutableListOf<TorrentResource>()
                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val identifier = doc.optStringOrFirst("identifier") ?: continue
                    val title = doc.optStringOrFirst("title") ?: identifier
                    val rawBtih = doc.optStringOrFirst("btih")
                    val normalizedHash = rawBtih?.let { MagnetUriParser.normalizeBtih(it) }
                        ?: MagnetUriParser.sanitizeFirestoreId("ia_$identifier")

                    val trackers = listOf(
                        "http://bt1.archive.org:6969/announce",
                        "http://bt2.archive.org:6969/announce",
                        "udp://tracker.opentrackr.org:1337/announce"
                    )
                    val torrentUrl = "https://archive.org/download/$identifier/${identifier}_archive.torrent"
                    val sizeBytes = doc.optLongValue("item_size")
                    val magnetUri = MagnetUriParser.buildMagnetUri(
                        infoHashHex = normalizedHash,
                        displayName = title,
                        trackers = trackers,
                        sizeBytes = sizeBytes
                    )

                    val mediaType = doc.optStringOrFirst("mediatype").orEmpty()
                    val mappedCategory = when (mediaType.lowercase()) {
                        "movies" -> "動畫影像"
                        "audio" -> "動漫音樂 OST"
                        "texts" -> "設定集 / 漫畫"
                        else -> "動漫典藏"
                    }

                    val yearStr = doc.optStringOrFirst("year")?.take(4).orEmpty()
                    val rawDate = doc.optStringOrFirst("date").orEmpty().take(10)
                    val publicDate = doc.optStringOrFirst("publicdate").orEmpty().take(10)
                    val displayDate = when {
                        rawDate.isNotBlank() && publicDate.isNotBlank() && !rawDate.startsWith(publicDate.take(4)) ->
                            "$rawDate (收錄 $publicDate)"
                        rawDate.isNotBlank() -> rawDate
                        yearStr.isNotBlank() && publicDate.isNotBlank() ->
                            "$yearStr 年 (收錄 $publicDate)"
                        yearStr.isNotBlank() -> "$yearStr 年"
                        else -> publicDate
                    }
                    val ts = parseIsoDateMillis(publicDate.ifBlank { rawDate })

                    results.add(
                        TorrentResource(
                            infoHash = normalizedHash,
                            title = title,
                            magnetUri = magnetUri,
                            torrentUrl = torrentUrl,
                            archiveIdentifier = identifier,
                            sizeBytes = sizeBytes,
                            category = mappedCategory,
                            sourceName = "Archive 動畫庫",
                            description = doc.optStringOrFirst("description").orEmpty().take(360),
                            creator = doc.optStringOrFirst("creator").orEmpty(),
                            publishedDate = displayDate,
                            publishedTimestampMillis = ts,
                            downloadsCount = doc.optLongValue("downloads"),
                            trackers = trackers,
                            tag = "追番中"
                        )
                    )
                }
                Result.success(results)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchItemMetadata(
        identifier: String,
        fallbackResource: TorrentResource
    ): Result<TorrentResource> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://archive.org/metadata/$identifier")
                .header("User-Agent", "AniPulse-Android/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("無法取得詳細檔案清單 (HTTP ${response.code})")
                    )
                }
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val filesArr = root.optJSONArray("files") ?: JSONArray()
                val metadataObj = root.optJSONObject("metadata")

                val fileList = mutableListOf<TorrentFileEntry>()
                var torrentFileUrl = fallbackResource.torrentUrl
                var totalBytes = 0L

                for (i in 0 until filesArr.length()) {
                    val f = filesArr.optJSONObject(i) ?: continue
                    val name = f.optString("name")
                    if (name.isBlank()) continue
                    if (name.endsWith("_archive.torrent", ignoreCase = true)) {
                        torrentFileUrl = "https://archive.org/download/$identifier/$name"
                    }
                    val size = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
                    if (!name.endsWith(".xml", ignoreCase = true) &&
                        !name.endsWith(".sqlite", ignoreCase = true) &&
                        !name.endsWith(".torrent", ignoreCase = true)
                    ) {
                        fileList.add(TorrentFileEntry(path = name, sizeBytes = size))
                        totalBytes += size
                    }
                }

                val btih = metadataObj?.optStringOrFirst("btih")?.let { MagnetUriParser.normalizeBtih(it) }
                val finalHash = btih ?: fallbackResource.infoHash
                val finalSize = if (totalBytes > 0L) totalBytes else fallbackResource.sizeBytes
                val finalMagnet = if (btih != null) {
                    MagnetUriParser.buildMagnetUri(
                        infoHashHex = finalHash,
                        displayName = fallbackResource.title,
                        trackers = fallbackResource.trackers,
                        sizeBytes = finalSize
                    )
                } else {
                    fallbackResource.magnetUri
                }

                Result.success(
                    fallbackResource.copy(
                        infoHash = finalHash,
                        magnetUri = finalMagnet,
                        torrentUrl = torrentFileUrl,
                        sizeBytes = finalSize,
                        fileCount = fileList.size,
                        files = fileList.take(100)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun JSONObject.optStringOrFirst(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        return when (value) {
            is String -> value.takeIf { it.isNotBlank() }
            is JSONArray -> (0 until value.length())
                .mapNotNull { value.optString(it).takeIf { s -> s.isNotBlank() } }
                .firstOrNull()
            else -> value?.toString()?.takeIf { it.isNotBlank() }
        }
    }

    private fun JSONObject.optLongValue(key: String): Long {
        if (!has(key) || isNull(key)) return 0L
        return when (val value = opt(key)) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    private fun parseIsoDateMillis(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return 0L
        val patterns = listOf("yyyy-MM-dd", "yyyy-MM", "yyyy")
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = true
                }
                val d = fmt.parse(cleaned)
                if (d != null) return d.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }
}
