package com.example.domain.parser

import com.example.domain.model.ParsedTorrentDetails
import com.example.domain.model.TorrentFileEntry
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object BencodeParser {

    sealed interface BValue {
        data class BInt(val value: Long) : BValue
        data class BBytes(val bytes: ByteArray) : BValue {
            fun asUtf8(): String = String(bytes, StandardCharsets.UTF_8)
        }
        data class BList(val items: List<BValue>) : BValue
        data class BDict(val entries: Map<String, BValue>) : BValue
    }

    fun parseTorrentBytes(bytes: ByteArray): Result<ParsedTorrentDetails> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("檔案內容為空"))
        }
        return try {
            var infoRange: IntRange? = null
            val (root, _) = decodeValue(bytes, 0, isRoot = true) { range ->
                infoRange = range
            }
            val rootDict = root as? BValue.BDict
                ?: return Result.failure(IllegalArgumentException("無效的 .torrent 格式：根節點非字典"))

            val infoDict = rootDict.entries["info"] as? BValue.BDict
                ?: return Result.failure(IllegalArgumentException("無效的 .torrent 格式：缺少 info 區段"))

            val slice = infoRange
                ?: return Result.failure(IllegalArgumentException("無法定位 info 雜湊區段"))

            val infoBytes = bytes.copyOfRange(slice.first, slice.last + 1)
            val sha1 = MessageDigest.getInstance("SHA-1").digest(infoBytes)
            val infoHashHex = sha1.joinToString("") { "%02x".format(it) }

            val name = (infoDict.entries["name.utf-8"] as? BValue.BBytes)?.asUtf8()
                ?: (infoDict.entries["name"] as? BValue.BBytes)?.asUtf8()
                ?: "Torrent_${infoHashHex.take(8)}"

            val pieceLength = (infoDict.entries["piece length"] as? BValue.BInt)?.value ?: 0L
            val piecesBytes = (infoDict.entries["pieces"] as? BValue.BBytes)?.bytes
            val pieceCount = if (piecesBytes != null) piecesBytes.size / 20 else 0
            val isPrivate = ((infoDict.entries["private"] as? BValue.BInt)?.value ?: 0L) == 1L

            val files = mutableListOf<TorrentFileEntry>()
            val multiFiles = infoDict.entries["files"] as? BValue.BList
            val totalSizeBytes: Long
            if (multiFiles != null) {
                var sum = 0L
                for (entryVal in multiFiles.items) {
                    val fileDict = entryVal as? BValue.BDict ?: continue
                    val len = (fileDict.entries["length"] as? BValue.BInt)?.value ?: 0L
                    val pathList = (fileDict.entries["path.utf-8"] as? BValue.BList)
                        ?: (fileDict.entries["path"] as? BValue.BList)
                    val pathStr = pathList?.items
                        ?.mapNotNull { (it as? BValue.BBytes)?.asUtf8() }
                        ?.joinToString("/")
                        ?.ifBlank { "unknown" }
                        ?: "unknown"
                    files.add(TorrentFileEntry(path = pathStr, sizeBytes = len))
                    sum += len
                }
                totalSizeBytes = sum
            } else {
                val singleLength = (infoDict.entries["length"] as? BValue.BInt)?.value ?: 0L
                files.add(TorrentFileEntry(path = name, sizeBytes = singleLength))
                totalSizeBytes = singleLength
            }

            val trackers = linkedSetOf<String>()
            (rootDict.entries["announce"] as? BValue.BBytes)?.asUtf8()
                ?.takeIf { it.isNotBlank() }
                ?.let { trackers.add(it) }

            (rootDict.entries["announce-list"] as? BValue.BList)?.items?.forEach { tier ->
                (tier as? BValue.BList)?.items?.forEach { urlVal ->
                    (urlVal as? BValue.BBytes)?.asUtf8()?.takeIf { it.isNotBlank() }?.let {
                        trackers.add(it)
                    }
                }
            }

            val comment = (rootDict.entries["comment.utf-8"] as? BValue.BBytes)?.asUtf8()
                ?: (rootDict.entries["comment"] as? BValue.BBytes)?.asUtf8()
            val createdBy = (rootDict.entries["created by"] as? BValue.BBytes)?.asUtf8()
            val creationDateSec = (rootDict.entries["creation date"] as? BValue.BInt)?.value
            val creationDateMillis = creationDateSec?.let { it * 1000L }

            val trackerList = trackers.toList()
            val magnetUri = MagnetUriParser.buildMagnetUri(
                infoHashHex = infoHashHex,
                displayName = name,
                trackers = trackerList,
                sizeBytes = totalSizeBytes
            )

            Result.success(
                ParsedTorrentDetails(
                    infoHashHex = infoHashHex,
                    name = name,
                    totalSizeBytes = totalSizeBytes,
                    pieceLength = pieceLength,
                    pieceCount = pieceCount,
                    comment = comment?.takeIf { it.isNotBlank() },
                    createdBy = createdBy?.takeIf { it.isNotBlank() },
                    creationDateMillis = creationDateMillis,
                    isPrivate = isPrivate,
                    trackers = trackerList,
                    files = files,
                    magnetUri = magnetUri
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Bencode 解析失敗：${e.message ?: "格式錯誤"}", e))
        }
    }

    private fun decodeValue(
        data: ByteArray,
        offset: Int,
        isRoot: Boolean = false,
        onInfoRange: (IntRange) -> Unit
    ): Pair<BValue, Int> {
        if (offset >= data.size) {
            throw IllegalArgumentException("資料提前結束於位元組 $offset")
        }
        return when (val prefix = data[offset].toInt().toChar()) {
            'i' -> {
                val endIdx = findChar(data, offset + 1, 'e')
                    ?: throw IllegalArgumentException("整數缺少結束標記 'e'")
                val numStr = String(data, offset + 1, endIdx - offset - 1, StandardCharsets.US_ASCII)
                val parsed = numStr.toLongOrNull()
                    ?: throw IllegalArgumentException("無效整數：$numStr")
                BValue.BInt(parsed) to (endIdx + 1)
            }
            'l' -> {
                val list = mutableListOf<BValue>()
                var cursor = offset + 1
                while (cursor < data.size && data[cursor].toInt().toChar() != 'e') {
                    val (item, nextCursor) = decodeValue(data, cursor, isRoot = false, onInfoRange)
                    list.add(item)
                    cursor = nextCursor
                }
                if (cursor >= data.size) throw IllegalArgumentException("列表缺少結束標記 'e'")
                BValue.BList(list) to (cursor + 1)
            }
            'd' -> {
                val map = linkedMapOf<String, BValue>()
                var cursor = offset + 1
                while (cursor < data.size && data[cursor].toInt().toChar() != 'e') {
                    val (keyVal, afterKey) = decodeValue(data, cursor, isRoot = false, onInfoRange)
                    val keyBytes = (keyVal as? BValue.BBytes)
                        ?: throw IllegalArgumentException("字典鍵必須為位元組字串")
                    val keyStr = keyBytes.asUtf8()
                    val valueStart = afterKey
                    val (value, afterValue) = decodeValue(data, afterKey, isRoot = false, onInfoRange)
                    if (isRoot && keyStr == "info") {
                        onInfoRange(valueStart until afterValue)
                    }
                    map[keyStr] = value
                    cursor = afterValue
                }
                if (cursor >= data.size) throw IllegalArgumentException("字典缺少結束標記 'e'")
                BValue.BDict(map) to (cursor + 1)
            }
            in '0'..'9' -> {
                val colonIdx = findChar(data, offset, ':')
                    ?: throw IllegalArgumentException("字串長度缺少 ':' 分隔符")
                val lenStr = String(data, offset, colonIdx - offset, StandardCharsets.US_ASCII)
                val length = lenStr.toIntOrNull()
                    ?: throw IllegalArgumentException("無效字串長度：$lenStr")
                if (length < 0 || colonIdx + 1 + length > data.size) {
                    throw IllegalArgumentException("字串長度超出檔案範圍")
                }
                val slice = data.copyOfRange(colonIdx + 1, colonIdx + 1 + length)
                BValue.BBytes(slice) to (colonIdx + 1 + length)
            }
            else -> throw IllegalArgumentException("未知 Bencode 前綴 '$prefix' 於位置 $offset")
        }
    }

    private fun findChar(data: ByteArray, start: Int, target: Char): Int? {
        val targetByte = target.code.toByte()
        for (i in start until data.size) {
            if (data[i] == targetByte) return i
        }
        return null
    }
}
