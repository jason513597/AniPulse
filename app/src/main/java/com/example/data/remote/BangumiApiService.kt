package com.example.data.remote

import com.example.domain.model.AnimeCalendarDay
import com.example.domain.model.AnimeCalendarItem
import com.example.domain.model.AnimeEraFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class BangumiApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchWeeklyCalendar(): Result<List<AnimeCalendarDay>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.bgm.tv/calendar")
                .header("User-Agent", "AniPulse-Android/1.0 (https://github.com/aistudio)")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Bangumi 新番表回應錯誤 (HTTP ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty()
                val array = JSONArray(body)
                val days = mutableListOf<AnimeCalendarDay>()

                for (i in 0 until array.length()) {
                    val dayObj = array.optJSONObject(i) ?: continue
                    val weekdayObj = dayObj.optJSONObject("weekday") ?: continue
                    val weekdayId = weekdayObj.optInt("id", i + 1)
                    val labelCn = toTraditionalWeekday(weekdayId, weekdayObj.optString("cn"))
                    val labelJa = weekdayObj.optString("ja")

                    val itemsArr = dayObj.optJSONArray("items") ?: JSONArray()
                    val items = mutableListOf<AnimeCalendarItem>()
                    for (j in 0 until itemsArr.length()) {
                        val itemObj = itemsArr.optJSONObject(j) ?: continue
                        val id = itemObj.optInt("id", 0)
                        val name = decodeBasicEntities(itemObj.safeOptString("name"))
                        val nameCn = decodeBasicEntities(itemObj.safeOptString("name_cn"))
                        val airDate = itemObj.safeOptString("air_date")
                        val imagesObj = itemObj.optJSONObject("images")
                        val rawImage = imagesObj?.safeOptString("common")?.takeIf { it.isNotBlank() }
                            ?: imagesObj?.safeOptString("large")?.takeIf { it.isNotBlank() }
                            ?: imagesObj?.safeOptString("medium")?.takeIf { it.isNotBlank() }
                        val imageUrl = rawImage?.let {
                            if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
                        }
                        val watching = itemObj.optJSONObject("collection")?.optInt("doing", 0) ?: 0
                        if (name.isNotBlank() || nameCn.isNotBlank()) {
                            items.add(
                                AnimeCalendarItem(
                                    id = id,
                                    titleCn = nameCn,
                                    titleOriginal = name,
                                    airDate = airDate,
                                    weekdayId = weekdayId,
                                    imageUrl = imageUrl,
                                    watchingCount = watching
                                )
                            )
                        }
                    }

                    days.add(
                        AnimeCalendarDay(
                            weekdayId = weekdayId,
                            labelCn = labelCn,
                            labelJa = labelJa,
                            items = items.sortedByDescending { it.watchingCount }
                        )
                    )
                }
                Result.success(days.sortedBy { it.weekdayId })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchSubjects(
        keyword: String,
        era: AnimeEraFilter,
        newestFirst: Boolean? = null,
        offset: Int = 0
    ): Result<List<AnimeCalendarItem>> = withContext(Dispatchers.IO) {
        try {
            val cleanKeyword = keyword.trim()
            val filterObj = JSONObject().apply {
                put("type", JSONArray().put(2))
                val airDateArr = JSONArray()
                era.startYear?.let { airDateArr.put(">=${it}-01-01") }
                era.endYear?.let { airDateArr.put("<=${it}-12-31") }
                if (airDateArr.length() > 0) {
                    put("air_date", airDateArr)
                }
            }
            val payload = JSONObject().apply {
                put("keyword", cleanKeyword)
                put("sort", if (cleanKeyword.isNotBlank()) "match" else "heat")
                put("filter", filterObj)
            }

            val safeOffset = offset.coerceAtLeast(0)
            val request = Request.Builder()
                .url("https://api.bgm.tv/v0/search/subjects?limit=30&offset=$safeOffset")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "AniPulse-Android/1.0 (https://github.com/aistudio)")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Bangumi 番劇搜尋回應錯誤 (HTTP ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val dataArr = root.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<AnimeCalendarItem>()

                for (i in 0 until dataArr.length()) {
                    val obj = dataArr.optJSONObject(i) ?: continue
                    val id = obj.optInt("id", 0)
                    val name = decodeBasicEntities(obj.safeOptString("name"))
                    val nameCn = decodeBasicEntities(obj.safeOptString("name_cn"))
                    val date = obj.safeOptString("date")
                    val imagesObj = obj.optJSONObject("images")
                    val rawImage = imagesObj?.safeOptString("common")?.takeIf { it.isNotBlank() }
                        ?: imagesObj?.safeOptString("large")?.takeIf { it.isNotBlank() }
                        ?: imagesObj?.safeOptString("medium")?.takeIf { it.isNotBlank() }
                    val imageUrl = rawImage?.let {
                        if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
                    }
                    val ratingObj = obj.optJSONObject("rating")
                    val score = ratingObj?.optDouble("score")?.takeIf { !it.isNaN() && it > 0.0 }
                    val totalVotes = ratingObj?.optInt("total", 0) ?: 0

                    if (name.isNotBlank() || nameCn.isNotBlank()) {
                        list.add(
                            AnimeCalendarItem(
                                id = id,
                                titleCn = nameCn,
                                titleOriginal = name,
                                airDate = date,
                                weekdayId = 0,
                                imageUrl = imageUrl,
                                watchingCount = totalVotes,
                                ratingScore = score
                            )
                        )
                    }
                }

                val sorted = when (newestFirst) {
                    true -> list.sortedWith(
                        compareByDescending<AnimeCalendarItem> { it.airDate.isNotBlank() }
                            .thenByDescending { it.airDate }
                            .thenByDescending { it.watchingCount }
                    )
                    false -> list.sortedWith(
                        compareByDescending<AnimeCalendarItem> { it.airDate.isNotBlank() }
                            .thenBy { it.airDate }
                            .thenByDescending { it.watchingCount }
                    )
                    null -> list
                }
                Result.success(sorted)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun JSONObject.safeOptString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key).orEmpty()
    }

    private fun toTraditionalWeekday(id: Int, fallback: String): String = when (id) {
        1 -> "週一"
        2 -> "週二"
        3 -> "週三"
        4 -> "週四"
        5 -> "週五"
        6 -> "週六"
        7 -> "週日"
        else -> fallback.ifBlank { "未知" }
    }

    private fun decodeBasicEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }
}
