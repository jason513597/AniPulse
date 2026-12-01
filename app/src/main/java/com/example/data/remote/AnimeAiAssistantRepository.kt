package com.example.data.remote

import android.util.Log
import com.example.domain.model.ByteFormatter
import com.example.domain.model.TorrentResource
import com.example.domain.parser.AnimeReleaseParser
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AnimeAiAssistant"

class AnimeAiAssistantRepository {

    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    fun streamReleaseComparison(
        query: String,
        candidates: List<TorrentResource>
    ): Flow<String> = flow {
        val sample = candidates.take(8)
        val summaryLines = sample.mapIndexed { idx, item ->
            val specs = AnimeReleaseParser.parseTitle(item.title).toBadgeList().joinToString(" / ")
            val sizeStr = ByteFormatter.formatBytes(item.sizeBytes)
            val seedStr = item.seeders?.let { "做種 $it" } ?: ""
            "${idx + 1}. 標題: ${item.title} | 來源: ${item.sourceName} | 大小: $sizeStr | 規格: $specs $seedStr"
        }.joinToString("\n")

        val prompt = """
            你是一位精通動漫 BT 壓制組（fansub / BDRip / WEB-DL）與編碼規格的資深技術顧問，請用繁體中文簡潔回答。
            使用者目前搜尋的動漫關鍵字：「${query.ifBlank { "最新動漫資源" }}」
            候選種子清單：
            $summaryLines

            請依以下結構分析（使用條列、避免空話）：
            1. 推薦首選（手機觀看省空間 vs 電腦/電視收藏高畫質），直接指出編號與理由（例如 BDRip vs WEB-DL、HEVC Ma10p vs AVC、繁體字幕）。
            2. 檔案異常或注意事項（例如生肉 RAW、殘缺或無做種風險）。
            3. 若要更精準搜尋，建議的 2-3 個英文／羅馬音／字幕組關鍵字。
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI 模型未回傳分析內容，請稍後再試。")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI comparison timed out", e)
            throw IllegalStateException("AI 分析逾時（60 秒），請檢查網路後重試。")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI comparison failed", e)
            throw e
        }
    }

    fun streamAnimeRecommendation(
        userRequest: String,
        libraryTitles: List<String>
    ): Flow<String> = flow {
        val libraryContext = if (libraryTitles.isEmpty()) {
            "目前追番庫尚無收藏紀錄。"
        } else {
            "使用者目前追番庫收藏包含：${libraryTitles.take(12).joinToString("、")}"
        }

        val prompt = """
            你是一位懂動畫史（從 1970 年代經典老番到最新季番）且熟悉 BT 搜尋關鍵字的動漫顧問，請用繁體中文回答。
            $libraryContext
            使用者需求：「$userRequest」

            請推薦 3 到 5 部最符合需求的動畫作品，並為每部附上：
            - 中文譯名與年份
            - 推薦原因（1-2 句）
            - 最適合用來在 BT 站與 Bangumi 搜尋的「原名 / 羅馬音 / 英文搜尋關鍵字」（方便直接複製搜尋）。
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI 模型未回傳推薦內容，請稍後再試。")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI recommendation timed out", e)
            throw IllegalStateException("AI 推薦逾時（60 秒），請稍後再試。")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI recommendation failed", e)
            throw e
        }
    }
}
