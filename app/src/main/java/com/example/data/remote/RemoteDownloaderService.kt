package com.example.data.remote

import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.RemoteClientType
import com.example.domain.model.RemoteDownloadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class RemoteDownloaderService {

    private val cookieStore = mutableMapOf<String, List<Cookie>>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookieStore[url.host] = cookies
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                return cookieStore[url.host].orEmpty()
            }
        })
        .build()

    suspend fun testConnection(config: RemoteClientConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            val base = normalizeBaseUrl(config.baseUrl)
            when (config.clientType) {
                RemoteClientType.NONE -> Result.failure(IllegalStateException("請先選擇遠端下載器類型"))
                RemoteClientType.QBITTORRENT -> {
                    loginQbittorrent(base, config.username, config.passwordOrToken).getOrThrow()
                    val req = Request.Builder()
                        .url("$base/api/v2/app/version")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(IllegalStateException("qBittorrent 連線失敗 (HTTP ${resp.code})"))
                        }
                        val version = resp.body?.string()?.trim().orEmpty()
                        Result.success("已連線至 qBittorrent ($version)")
                    }
                }
                RemoteClientType.ARIA2 -> {
                    val rpcUrl = resolveAria2Url(base)
                    val params = JSONArray().apply {
                        if (config.passwordOrToken.isNotBlank()) {
                            put("token:${config.passwordOrToken}")
                        }
                    }
                    val respJson = callAria2Rpc(rpcUrl, "aria2.getVersion", params).getOrThrow()
                    val version = respJson.optJSONObject("result")?.optString("version").orEmpty()
                    Result.success("已連線至 Aria2 ($version)")
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushMagnet(
        config: RemoteClientConfig,
        magnetOrTorrentUrl: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!config.isConfigured) {
                return@withContext Result.failure(IllegalStateException("尚未設定遠端下載器"))
            }
            val base = normalizeBaseUrl(config.baseUrl)
            when (config.clientType) {
                RemoteClientType.NONE -> Result.failure(IllegalStateException("尚未選擇遠端下載器"))
                RemoteClientType.QBITTORRENT -> {
                    loginQbittorrent(base, config.username, config.passwordOrToken).getOrThrow()
                    val bodyBuilder = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("urls", magnetOrTorrentUrl)
                    if (config.defaultSavePath.isNotBlank()) {
                        bodyBuilder.addFormDataPart("savepath", config.defaultSavePath.trim())
                    }
                    val req = Request.Builder()
                        .url("$base/api/v2/torrents/add")
                        .post(bodyBuilder.build())
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val respText = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful || respText.contains("Fails", ignoreCase = true)) {
                            return@withContext Result.failure(
                                IllegalStateException("qBittorrent 加入失敗：${respText.ifBlank { "HTTP ${resp.code}" }}")
                            )
                        }
                        Result.success("已推送至 qBittorrent 下載佇列")
                    }
                }
                RemoteClientType.ARIA2 -> {
                    val rpcUrl = resolveAria2Url(base)
                    val uris = JSONArray().put(magnetOrTorrentUrl)
                    val options = JSONObject().apply {
                        if (config.defaultSavePath.isNotBlank()) {
                            put("dir", config.defaultSavePath.trim())
                        }
                    }
                    val params = JSONArray().apply {
                        if (config.passwordOrToken.isNotBlank()) {
                            put("token:${config.passwordOrToken}")
                        }
                        put(uris)
                        put(options)
                    }
                    callAria2Rpc(rpcUrl, "aria2.addUri", params).getOrThrow()
                    Result.success("已推送至 Aria2 下載佇列")
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchTasks(config: RemoteClientConfig): Result<List<RemoteDownloadTask>> = withContext(Dispatchers.IO) {
        try {
            if (!config.isConfigured) {
                return@withContext Result.success(emptyList())
            }
            val base = normalizeBaseUrl(config.baseUrl)
            when (config.clientType) {
                RemoteClientType.NONE -> Result.success(emptyList())
                RemoteClientType.QBITTORRENT -> {
                    loginQbittorrent(base, config.username, config.passwordOrToken).getOrThrow()
                    val req = Request.Builder()
                        .url("$base/api/v2/torrents/info?limit=25&sort=added_on&reverse=true")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure(
                                IllegalStateException("讀取 qBittorrent 任務失敗 (HTTP ${resp.code})")
                            )
                        }
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        val tasks = mutableListOf<RemoteDownloadTask>()
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val size = obj.optLong("size", 0L)
                            val progress = obj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)
                            tasks.add(
                                RemoteDownloadTask(
                                    id = obj.optString("hash"),
                                    name = obj.optString("name"),
                                    totalBytes = size,
                                    downloadedBytes = obj.optLong("completed", (size * progress).toLong()),
                                    downloadSpeedBytes = obj.optLong("dlspeed", 0L),
                                    progressPercent = progress,
                                    state = mapQbitState(obj.optString("state"))
                                )
                            )
                        }
                        Result.success(tasks)
                    }
                }
                RemoteClientType.ARIA2 -> {
                    val rpcUrl = resolveAria2Url(base)
                    val activeParams = JSONArray().apply {
                        if (config.passwordOrToken.isNotBlank()) put("token:${config.passwordOrToken}")
                    }
                    val activeRes = callAria2Rpc(rpcUrl, "aria2.tellActive", activeParams).getOrThrow()
                    val waitingParams = JSONArray().apply {
                        if (config.passwordOrToken.isNotBlank()) put("token:${config.passwordOrToken}")
                        put(0)
                        put(20)
                    }
                    val waitingRes = callAria2Rpc(rpcUrl, "aria2.tellWaiting", waitingParams).getOrNull()
                    val merged = mutableListOf<RemoteDownloadTask>()
                    parseAria2List(activeRes.optJSONArray("result"), merged)
                    parseAria2List(waitingRes?.optJSONArray("result"), merged)
                    Result.success(merged)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun loginQbittorrent(base: String, username: String, password: String): Result<Unit> {
        if (username.isBlank() && password.isBlank()) {
            return Result.success(Unit)
        }
        val form = FormBody.Builder()
            .add("username", username)
            .add("password", password)
            .build()
        val req = Request.Builder()
            .url("$base/api/v2/auth/login")
            .header("Referer", base)
            .post(form)
            .build()
        return client.newCall(req).execute().use { resp ->
            val body = resp.body?.string()?.trim().orEmpty()
            if (resp.isSuccessful && (body == "Ok." || body.isBlank())) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("qBittorrent 驗證失敗：${body.ifBlank { "HTTP ${resp.code}" }}"))
            }
        }
    }

    private fun callAria2Rpc(rpcUrl: String, method: String, params: JSONArray): Result<JSONObject> {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", "anipulse")
            put("method", method)
            put("params", params)
        }
        val req = Request.Builder()
            .url(rpcUrl)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(IllegalStateException("Aria2 RPC 錯誤 (HTTP ${resp.code})"))
            }
            val json = JSONObject(bodyStr)
            val errObj = json.optJSONObject("error")
            if (errObj != null) {
                return Result.failure(IllegalStateException("Aria2 錯誤：${errObj.optString("message")}"))
            }
            Result.success(json)
        }
    }

    private fun parseAria2List(arr: JSONArray?, out: MutableList<RemoteDownloadTask>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val total = obj.optString("totalLength").toLongOrNull() ?: 0L
            val completed = obj.optString("completedLength").toLongOrNull() ?: 0L
            val speed = obj.optString("downloadSpeed").toLongOrNull() ?: 0L
            val progress = if (total > 0L) (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            val btName = obj.optJSONObject("bittorrent")?.optJSONObject("info")?.optString("name").orEmpty()
            val filePath = obj.optJSONArray("files")?.optJSONObject(0)?.optString("path").orEmpty()
            val displayName = btName.ifBlank { filePath.substringAfterLast('/') }.ifBlank { "Aria2 任務 ${obj.optString("gid")}" }
            out.add(
                RemoteDownloadTask(
                    id = obj.optString("gid"),
                    name = displayName,
                    totalBytes = total,
                    downloadedBytes = completed,
                    downloadSpeedBytes = speed,
                    progressPercent = progress,
                    state = obj.optString("status", "active")
                )
            )
        }
    }

    private fun mapQbitState(raw: String): String = when (raw.lowercase()) {
        "downloading", "forceddl" -> "下載中"
        "metadl" -> "取得中繼資料"
        "stalleddl" -> "等待來源"
        "uploading", "forcedup", "stalledup" -> "做種中"
        "pauseddl", "pausedup", "stoppeddl", "stoppedup" -> "已暫停"
        "checkingdl", "checkingup" -> "校驗中"
        "error", "missingfiles" -> "發生錯誤"
        else -> raw
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        require(trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            "遠端位址必須以 http:// 或 https:// 開頭"
        }
        return trimmed
    }

    private fun resolveAria2Url(base: String): String {
        return if (base.endsWith("/jsonrpc", ignoreCase = true)) base else "$base/jsonrpc"
    }
}
