package com.example.domain.parser

import com.example.domain.model.ParsedTorrentDetails
import java.net.URLDecoder
import java.net.URLEncoder

object MagnetUriParser {

    val DEFAULT_PUBLIC_TRACKERS = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "http://bt1.archive.org:6969/announce"
    )

    fun parse(rawUri: String): Result<ParsedTorrentDetails> {
        val trimmed = rawUri.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("連結必須以 magnet:? 開頭"))
        }

        val query = trimmed.substringAfter("?", "")
        if (query.isBlank()) {
            return Result.failure(IllegalArgumentException("磁力連結缺少必要參數"))
        }

        val params = query.split("&")
        var infoHashHex: String? = null
        var displayName: String? = null
        var exactLength = 0L
        val trackers = mutableListOf<String>()

        for (param in params) {
            val eqIdx = param.indexOf('=')
            if (eqIdx <= 0) continue
            val key = param.substring(0, eqIdx).lowercase()
            val rawValue = param.substring(eqIdx + 1)
            val decoded = try {
                URLDecoder.decode(rawValue, "UTF-8")
            } catch (_: Exception) {
                rawValue
            }

            when (key) {
                "xt" -> {
                    val lower = decoded.lowercase()
                    if (lower.startsWith("urn:btih:")) {
                        val hashPart = lower.removePrefix("urn:btih:").trim()
                        infoHashHex = normalizeBtih(hashPart)
                    } else if (lower.startsWith("urn:btmh:1220") && infoHashHex == null) {
                        val v2Part = lower.removePrefix("urn:btmh:1220").trim()
                        if (v2Part.matches(Regex("^[0-9a-f]{40,64}$"))) {
                            infoHashHex = v2Part.take(40)
                        }
                    }
                }
                "dn" -> if (decoded.isNotBlank()) displayName = decoded
                "tr" -> if (decoded.isNotBlank() && !trackers.contains(decoded)) trackers.add(decoded)
                "xl" -> decoded.toLongOrNull()?.let { if (it > 0) exactLength = it }
            }
        }

        val validHash = infoHashHex
            ?: return Result.failure(IllegalArgumentException("找不到有效的 BitTorrent InfoHash (urn:btih)"))

        val finalName = displayName?.takeIf { it.isNotBlank() } ?: "Magnet_${validHash.take(8)}"
        val canonicalMagnet = buildMagnetUri(
            infoHashHex = validHash,
            displayName = finalName,
            trackers = trackers,
            sizeBytes = exactLength
        )

        return Result.success(
            ParsedTorrentDetails(
                infoHashHex = validHash,
                name = finalName,
                totalSizeBytes = exactLength,
                pieceLength = 0L,
                pieceCount = 0,
                comment = null,
                createdBy = "Magnet URI 解析",
                creationDateMillis = null,
                isPrivate = false,
                trackers = trackers,
                files = emptyList(),
                magnetUri = canonicalMagnet
            )
        )
    }

    fun normalizeBtih(rawHash: String): String? {
        val cleaned = rawHash.trim().lowercase()
        return when {
            cleaned.matches(Regex("^[0-9a-f]{40}$")) -> cleaned
            cleaned.matches(Regex("^[a-z2-7]{32}$")) -> base32ToHex(cleaned)
            cleaned.matches(Regex("^[0-9a-f]{32,64}$")) -> cleaned.take(40)
            else -> null
        }
    }

    fun buildMagnetUri(
        infoHashHex: String,
        displayName: String? = null,
        trackers: List<String> = emptyList(),
        sizeBytes: Long = 0L
    ): String {
        val sb = StringBuilder("magnet:?xt=urn:btih:${infoHashHex.lowercase()}")
        if (!displayName.isNullOrBlank()) {
            val encodedName = URLEncoder.encode(displayName, "UTF-8").replace("+", "%20")
            sb.append("&dn=").append(encodedName)
        }
        if (sizeBytes > 0L) {
            sb.append("&xl=").append(sizeBytes)
        }
        for (tracker in trackers.distinct().take(20)) {
            if (tracker.isNotBlank()) {
                val encodedTr = URLEncoder.encode(tracker.trim(), "UTF-8")
                sb.append("&tr=").append(encodedTr)
            }
        }
        return sb.toString()
    }

    fun sanitizeFirestoreId(raw: String): String {
        val cleaned = raw.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
        return cleaned.take(120).ifBlank { "res_${System.currentTimeMillis()}" }
    }

    private fun base32ToHex(base32: String): String? {
        val alphabet = "abcdefghijklmnopqrstuvwxyz234567"
        var buffer = 0
        var bitsLeft = 0
        val out = ByteArray(20)
        var outIndex = 0
        for (ch in base32.lowercase()) {
            val valIdx = alphabet.indexOf(ch)
            if (valIdx < 0) return null
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                if (outIndex >= 20) break
                out[outIndex++] = ((buffer shr (bitsLeft - 8)) and 0xFF).toByte()
                bitsLeft -= 8
            }
        }
        if (outIndex != 20) return null
        return out.joinToString("") { "%02x".format(it) }
    }
}
