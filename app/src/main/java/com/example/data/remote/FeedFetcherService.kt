package com.example.data.remote

import android.util.Xml
import com.example.domain.model.ByteFormatter
import com.example.domain.model.FeedType
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.parser.MagnetUriParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class FeedFetcherService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    suspend fun fetchRealtimeAnimeBt(
        query: String = "",
        newestFirst: Boolean = true,
        page: Int = 1
    ): Result<List<TorrentResource>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val safePage = page.coerceAtLeast(1)
        val moeResult = fetchBangumiMoe(clean, sourceName = "萌番組 Bangumi.moe", page = safePage)
        if (moeResult.isSuccess && (moeResult.getOrDefault(emptyList()).isNotEmpty() || safePage > 1)) {
            val items = moeResult.getOrDefault(emptyList())
            val sorted = if (newestFirst) {
                items.sortedByDescending { it.publishedTimestampMillis }
            } else {
                items.sortedBy { it.publishedTimestampMillis }
            }
            return@withContext Result.success(sorted)
        }

        if (safePage > 1) {
            return@withContext Result.success(emptyList())
        }

        val mikanFeed = SubscriptionFeed(
            id = "realtime_mikan_fallback",
            name = "蜜柑計劃 Mikan",
            url = "https://mikanani.me/RSS/Classic",
            feedType = FeedType.RSS
        )
        val mikanResult = fetchFeed(mikanFeed, clean)
        if (mikanResult.isSuccess) {
            val items = mikanResult.getOrDefault(emptyList())
            val sorted = if (newestFirst) {
                items.sortedByDescending { it.publishedTimestampMillis }
            } else {
                items.sortedBy { it.publishedTimestampMillis }
            }
            return@withContext Result.success(sorted)
        }

        val errorMsg = moeResult.exceptionOrNull()?.localizedMessage
            ?: mikanResult.exceptionOrNull()?.localizedMessage
            ?: "即時字幕組站點暫時無法連線"
        Result.failure(IllegalStateException(errorMsg))
    }

    private fun fetchBangumiMoe(
        query: String,
        sourceName: String,
        page: Int = 1
    ): Result<List<TorrentResource>> {
        return try {
            val safePage = page.coerceAtLeast(1)
            val request = if (query.isBlank()) {
                val endpoint = if (safePage == 1) {
                    "https://bangumi.moe/api/torrent/latest"
                } else {
                    "https://bangumi.moe/api/torrent/page/$safePage"
                }
                Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "AniPulse/1.0 (Android)")
                    .header("Accept", "application/json")
                    .build()
            } else {
                val payload = JSONObject()
                    .put("query", query)
                    .put("p", safePage)
                    .toString()
                Request.Builder()
                    .url("https://bangumi.moe/api/v2/torrent/search")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", "AniPulse/1.0 (Android)")
                    .header("Accept", "application/json")
                    .build()
            }

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Bangumi.moe 回應錯誤 (HTTP ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty()
                if (looksLikeHtmlPage(body)) {
                    return Result.failure(IllegalStateException("Bangumi.moe 回傳網頁驗證頁"))
                }
                val items = parseBangumiMoeJson(body, sourceName)
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchFeed(
        feed: SubscriptionFeed,
        searchQuery: String = ""
    ): Result<List<TorrentResource>> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = feed.url.trim().toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("無效的訂閱源網址：${feed.url}"))

            val cleanQuery = searchQuery.trim()
            val isBangumiMoeApi = baseUrl.host.contains("bangumi.moe", ignoreCase = true) &&
                baseUrl.encodedPath.contains("/api/", ignoreCase = true)

            if (isBangumiMoeApi) {
                return@withContext fetchBangumiMoe(cleanQuery, sourceName = feed.name)
                    .map { list -> list.filter { feed.matchesKeywordRules(it) } }
            }

            val isAnimeToshoJson = baseUrl.host.contains("animetosho.org", ignoreCase = true) &&
                baseUrl.encodedPath.contains("/json", ignoreCase = true)
            val supportsRssQuery = baseUrl.host.contains("animetosho.org", ignoreCase = true) ||
                baseUrl.host.contains("nyaa.", ignoreCase = true)

            val finalUrl = when {
                feed.feedType == FeedType.TORZNAB -> {
                    baseUrl.newBuilder().apply {
                        if (!feed.apiKey.isNullOrBlank()) {
                            setQueryParameter("apikey", feed.apiKey.trim())
                        }
                        if (cleanQuery.isNotBlank()) {
                            setQueryParameter("t", "search")
                            setQueryParameter("q", cleanQuery)
                        } else if (baseUrl.queryParameter("t").isNullOrBlank()) {
                            setQueryParameter("t", "search")
                        }
                    }.build()
                }
                cleanQuery.isNotBlank() && supportsRssQuery -> {
                    baseUrl.newBuilder()
                        .setQueryParameter("q", cleanQuery)
                        .build()
                }
                else -> baseUrl
            }

            val request = Request.Builder()
                .url(finalUrl)
                .header("User-Agent", "AniPulse/1.0 (Android)")
                .header("Accept", "application/rss+xml, application/xml, text/xml, application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("${feed.name} 回應錯誤 (HTTP ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.success(emptyList())
                }
                if (looksLikeHtmlPage(body)) {
                    return@withContext Result.failure(
                        IllegalStateException("${feed.name} 受到 Cloudflare 或網頁驗證攔截，請確認來源網址")
                    )
                }

                if (isAnimeToshoJson || body.trimStart().startsWith("[")) {
                    val items = parseAnimeToshoJson(body, sourceName = feed.name)
                        .filter { feed.matchesKeywordRules(it) }
                    return@withContext Result.success(items)
                }
                if (body.trimStart().startsWith("{")) {
                    val items = parseBangumiMoeJson(body, sourceName = feed.name)
                        .filter { feed.matchesKeywordRules(it) }
                    return@withContext Result.success(items)
                }

                val parsed = parseRssOrAtomXml(body, feed)
                    .filter { feed.matchesKeywordRules(it) }
                val filtered = if (cleanQuery.isNotBlank() && feed.feedType == FeedType.RSS && !supportsRssQuery) {
                    val q = cleanQuery.lowercase()
                    parsed.filter {
                        it.title.lowercase().contains(q) ||
                            it.description.lowercase().contains(q)
                    }
                } else {
                    parsed
                }
                Result.success(filtered)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseBangumiMoeJson(jsonStr: String, sourceName: String): List<TorrentResource> {
        val root = JSONObject(jsonStr)
        if (root.has("success") && !root.optBoolean("success", true)) {
            throw IllegalStateException(root.safeOptString("message").ifBlank { "Bangumi.moe API 暫時限流" })
        }
        val arr = root.optJSONArray("torrents") ?: JSONArray()
        val items = mutableListOf<TorrentResource>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.safeOptString("title").trim()
            if (title.isBlank()) continue

            val rawMagnet = obj.safeOptString("magnet").takeIf { it.startsWith("magnet:", true) }
            val rawHash = obj.safeOptString("info_hash").ifBlank { obj.safeOptString("infoHash") }
                .takeIf { it.isNotBlank() }
            val parsedMagnet = rawMagnet?.let { MagnetUriParser.parse(it).getOrNull() }
            val finalHash = parsedMagnet?.infoHashHex
                ?: rawHash?.let { MagnetUriParser.normalizeBtih(it) }
                ?: MagnetUriParser.sanitizeFirestoreId("moe_${obj.safeOptString("_id").ifBlank { title.hashCode().toString() }}")

            val rawSize = when (val sizeVal = obj.opt("size")) {
                is Number -> sizeVal.toLong()
                is String -> sizeVal.toLongOrNull() ?: ByteFormatter.parseHumanSizeToBytes(sizeVal)
                else -> 0L
            }
            val totalSize = rawSize.takeIf { it > 0L } ?: parsedMagnet?.totalSizeBytes ?: 0L

            val finalMagnet = parsedMagnet?.magnetUri ?: MagnetUriParser.buildMagnetUri(
                infoHashHex = finalHash,
                displayName = title,
                trackers = MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                sizeBytes = totalSize
            )

            val publishTime = obj.safeOptString("publish_time")
            val tsMillis = parsePubDateMillis(publishTime)
            val displayDate = if (tsMillis > 0L) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(tsMillis))
            } else {
                publishTime.take(16)
            }

            val intro = stripHtmlTags(obj.safeOptString("introduction")).take(300)
            val idStr = obj.safeOptString("_id")
            val torrentUrl = if (idStr.isNotBlank()) {
                "https://bangumi.moe/download/torrent/$idStr/$finalHash.torrent"
            } else null

            items.add(
                TorrentResource(
                    infoHash = finalHash,
                    title = title,
                    magnetUri = finalMagnet,
                    torrentUrl = torrentUrl,
                    sizeBytes = totalSize,
                    category = "動漫新番",
                    sourceName = sourceName,
                    description = intro,
                    publishedDate = displayDate,
                    publishedTimestampMillis = tsMillis,
                    trackers = parsedMagnet?.trackers ?: MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                    tag = "追番中"
                )
            )
        }
        return items
    }

    private fun JSONObject.safeOptString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key).orEmpty()
    }

    private fun parseAnimeToshoJson(jsonStr: String, sourceName: String): List<TorrentResource> {
        val arr = JSONArray(jsonStr)
        val items = mutableListOf<TorrentResource>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue

            val rawHash = obj.optString("info_hash").takeIf { it.isNotBlank() }
            val rawMagnet = obj.optString("magnet_uri").takeIf { it.startsWith("magnet:", true) }
            val parsedMagnet = rawMagnet?.let { MagnetUriParser.parse(it).getOrNull() }
            val finalHash = parsedMagnet?.infoHashHex
                ?: rawHash?.let { MagnetUriParser.normalizeBtih(it) }
                ?: MagnetUriParser.sanitizeFirestoreId("tosho_${obj.optLong("id", title.hashCode().toLong())}")

            val totalSize = obj.optLong("total_size", 0L).takeIf { it > 0L }
                ?: parsedMagnet?.totalSizeBytes
                ?: 0L
            val finalMagnet = parsedMagnet?.magnetUri ?: MagnetUriParser.buildMagnetUri(
                infoHashHex = finalHash,
                displayName = title,
                trackers = MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                sizeBytes = totalSize
            )

            val tsSeconds = obj.optLong("timestamp", 0L)
            val tsMillis = if (tsSeconds > 0L) tsSeconds * 1000L else parsePubDateMillis(obj.optString("pubDate"))
            val formattedDate = if (tsMillis > 0L) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(tsMillis))
            } else {
                obj.optString("pubDate").take(16)
            }

            val seeders = if (obj.has("seeders") && !obj.isNull("seeders")) obj.optInt("seeders") else null
            val leechers = if (obj.has("leechers") && !obj.isNull("leechers")) obj.optInt("leechers") else null
            val completed = obj.optLong("completed", 0L)
            val torrentUrl = obj.optString("torrent_url").takeIf { it.startsWith("http", true) }
            val numFiles = obj.optInt("num_files", 0)

            items.add(
                TorrentResource(
                    infoHash = finalHash,
                    title = title,
                    magnetUri = finalMagnet,
                    torrentUrl = torrentUrl,
                    sizeBytes = totalSize,
                    category = obj.optString("category").ifBlank { "動漫新番" },
                    sourceName = sourceName,
                    description = "",
                    publishedDate = formattedDate,
                    publishedTimestampMillis = tsMillis,
                    downloadsCount = completed,
                    seeders = seeders,
                    peers = leechers,
                    fileCount = numFiles,
                    trackers = parsedMagnet?.trackers ?: MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                    tag = "追番中"
                )
            )
        }
        return items
    }

    private fun parseRssOrAtomXml(xml: String, feed: SubscriptionFeed): List<TorrentResource> {
        val items = mutableListOf<TorrentResource>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var insideItem = false
        var title = ""
        var link = ""
        var description = ""
        var pubDate = ""
        var enclosureUrl: String? = null
        var enclosureLength = 0L
        var magnetUri: String? = null
        var infoHash: String? = null
        var seeders: Int? = null
        var peers: Int? = null
        var downloadsCount = 0L
        var category = "動漫訂閱"
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name.orEmpty().lowercase()
                    currentTag = tagName
                    if (tagName == "item" || tagName == "entry") {
                        insideItem = true
                        title = ""
                        link = ""
                        description = ""
                        pubDate = ""
                        enclosureUrl = null
                        enclosureLength = 0L
                        magnetUri = null
                        infoHash = null
                        seeders = null
                        peers = null
                        downloadsCount = 0L
                        category = "動漫訂閱"
                    } else if (insideItem) {
                        when {
                            tagName == "enclosure" -> {
                                val urlAttr = parser.getAttributeValue(null, "url")
                                val lenAttr = parser.getAttributeValue(null, "length")?.toLongOrNull() ?: 0L
                                if (!urlAttr.isNullOrBlank()) {
                                    if (urlAttr.startsWith("magnet:", ignoreCase = true)) {
                                        magnetUri = urlAttr
                                    } else {
                                        enclosureUrl = urlAttr
                                    }
                                }
                                if (lenAttr > 0L) enclosureLength = lenAttr
                            }
                            tagName == "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                if (!href.isNullOrBlank()) {
                                    if (href.startsWith("magnet:", ignoreCase = true)) {
                                        magnetUri = href
                                    } else if (link.isBlank()) {
                                        link = href
                                    }
                                }
                            }
                            tagName.endsWith("attr") -> {
                                val attrName = parser.getAttributeValue(null, "name")?.lowercase()
                                val attrVal = parser.getAttributeValue(null, "value").orEmpty()
                                when (attrName) {
                                    "magneturl" -> if (attrVal.startsWith("magnet:", true)) magnetUri = attrVal
                                    "infohash" -> infoHash = MagnetUriParser.normalizeBtih(attrVal)
                                    "size" -> attrVal.toLongOrNull()?.let { if (it > 0) enclosureLength = it }
                                    "seeders" -> seeders = attrVal.toIntOrNull()
                                    "peers" -> peers = attrVal.toIntOrNull()
                                }
                            }
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideItem) {
                        val text = parser.text.orEmpty().trim()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> title += text
                                "link" -> if (link.isBlank()) link = text
                                "description", "summary", "content" -> description += text
                                "pubdate", "published", "updated" -> if (pubDate.isBlank()) pubDate = text
                                "category", "nyaa:category" -> category = text
                                "size", "torrent:contentlength", "contentlength" -> {
                                    text.toLongOrNull()?.let { if (it > 0) enclosureLength = it }
                                }
                                "nyaa:size" -> {
                                    val parsedBytes = ByteFormatter.parseHumanSizeToBytes(text)
                                    if (parsedBytes > 0L) enclosureLength = parsedBytes
                                }
                                "nyaa:seeders" -> seeders = text.toIntOrNull()
                                "nyaa:leechers" -> peers = text.toIntOrNull()
                                "nyaa:downloads" -> downloadsCount = text.toLongOrNull() ?: 0L
                                "torrent:magneturi", "magneturi" -> {
                                    if (text.startsWith("magnet:", ignoreCase = true)) magnetUri = text
                                }
                                "torrent:infohash", "infohash", "nyaa:infohash" -> {
                                    infoHash = MagnetUriParser.normalizeBtih(text)
                                }
                                "guid" -> {
                                    if (text.startsWith("magnet:", ignoreCase = true) && magnetUri == null) {
                                        magnetUri = text
                                    }
                                }
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tagName = parser.name.orEmpty().lowercase()
                    if (insideItem && (tagName == "item" || tagName == "entry")) {
                        insideItem = false
                        val resolvedTorrentUrl = enclosureUrl
                            ?: link.takeIf { it.endsWith(".torrent", ignoreCase = true) }
                            ?: extractArchiveTorrentUrl(link)

                        if (magnetUri == null && link.startsWith("magnet:", ignoreCase = true)) {
                            magnetUri = link
                        }

                        val parsedMagnet = magnetUri?.let { MagnetUriParser.parse(it).getOrNull() }
                        val finalHash = parsedMagnet?.infoHashHex
                            ?: infoHash
                            ?: MagnetUriParser.sanitizeFirestoreId("feed_${feed.id}_${title.hashCode()}")

                        val finalMagnet = parsedMagnet?.magnetUri ?: MagnetUriParser.buildMagnetUri(
                            infoHashHex = finalHash,
                            displayName = title.ifBlank { "Anime Resource" },
                            trackers = MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                            sizeBytes = enclosureLength
                        )

                        val archiveId = extractArchiveIdentifier(link)
                        val tsMillis = parsePubDateMillis(pubDate)
                        val displayDate = if (tsMillis > 0L) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(tsMillis))
                        } else {
                            pubDate.take(16)
                        }

                        if (title.isNotBlank()) {
                            items.add(
                                TorrentResource(
                                    infoHash = finalHash,
                                    title = title.trim(),
                                    magnetUri = finalMagnet,
                                    torrentUrl = resolvedTorrentUrl,
                                    archiveIdentifier = archiveId,
                                    sizeBytes = parsedMagnet?.totalSizeBytes?.takeIf { it > 0 } ?: enclosureLength,
                                    category = category.take(40),
                                    sourceName = feed.name,
                                    description = stripHtmlTags(description).take(320),
                                    publishedDate = displayDate,
                                    publishedTimestampMillis = tsMillis,
                                    downloadsCount = downloadsCount,
                                    seeders = seeders,
                                    peers = peers,
                                    trackers = parsedMagnet?.trackers ?: MagnetUriParser.DEFAULT_PUBLIC_TRACKERS,
                                    tag = "追番中"
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items
    }

    private fun looksLikeHtmlPage(body: String): Boolean {
        val sample = body.trimStart().take(128).lowercase()
        return sample.startsWith("<!doctype") || sample.startsWith("<html")
    }

    private fun parsePubDateMillis(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = true
                }
                val date = fmt.parse(cleaned)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun extractArchiveIdentifier(link: String): String? {
        val marker = "archive.org/details/"
        val idx = link.indexOf(marker, ignoreCase = true)
        if (idx < 0) return null
        return link.substring(idx + marker.length).substringBefore("/").substringBefore("?").takeIf { it.isNotBlank() }
    }

    private fun extractArchiveTorrentUrl(link: String): String? {
        val id = extractArchiveIdentifier(link) ?: return null
        return "https://archive.org/download/$id/${id}_archive.torrent"
    }

    private fun stripHtmlTags(html: String): String {
        return html.replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
