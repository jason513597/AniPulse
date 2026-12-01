package com.example.domain.parser

import com.example.domain.model.AnimeReleaseSpecs

object AnimeReleaseParser {

    private val groupPrefixRegex = Regex("""^[\[【]([^\]】]{2,28})[\]】]""")
    private val episodeRegex = Regex("""(?:\s-\s|\sEP?|第)(\d{1,3}(?:\.\d)?)(?:\s|話|集|\[|\(|v\d|$)""", RegexOption.IGNORE_CASE)

    fun parseTitle(title: String): AnimeReleaseSpecs {
        val trimmed = title.trim()
        val group = groupPrefixRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()

        val upper = trimmed.uppercase()
        val resolution = when {
            upper.contains("2160P") || upper.contains("4K") || upper.contains("UHD") -> "2160P"
            upper.contains("1080P") || upper.contains("1920X1080") -> "1080P"
            upper.contains("720P") || upper.contains("1280X720") -> "720P"
            else -> null
        }

        val source = when {
            upper.contains("BDRIP") || upper.contains("BD-RIP") || upper.contains("BLU-RAY") || upper.contains("BLURAY") -> "BDRip"
            upper.contains("WEB-DL") || upper.contains("WEBDL") -> "WEB-DL"
            upper.contains("WEBRIP") -> "WEBRip"
            upper.contains("DVDRIP") -> "DVDRip"
            upper.contains("TVRIP") -> "TVRip"
            else -> null
        }

        val codec = when {
            upper.contains("AV1") -> "AV1"
            upper.contains("MA10P") || upper.contains("10BIT") || upper.contains("HI10P") -> "HEVC 10bit"
            upper.contains("HEVC") || upper.contains("X265") || upper.contains("H265") || upper.contains("H.265") -> "HEVC"
            upper.contains("AVC") || upper.contains("X264") || upper.contains("H264") || upper.contains("H.264") -> "AVC"
            upper.contains("FLAC") -> "FLAC"
            else -> null
        }

        val subtitle = when {
            upper.contains("繁日") || upper.contains("CHT_JPN") || upper.contains("CHT+JPN") -> "繁日雙語"
            upper.contains("簡繁") || upper.contains("繁簡") || upper.contains("CHT&CHS") -> "簡繁字幕"
            upper.contains("CHT") || upper.contains("BIG5") || upper.contains("繁體") || upper.contains("繁体") -> "繁體中文"
            upper.contains("CHS") || upper.contains("GB") || upper.contains("簡體") || upper.contains("简体") -> "簡體中文"
            upper.contains("DUAL AUDIO") || upper.contains("MULTISUB") -> "多音軌/多字幕"
            upper.contains("RAW") -> "生肉 RAW"
            else -> null
        }

        val epMatch = episodeRegex.find(trimmed)?.groupValues?.getOrNull(1)
        val episode = epMatch?.let { "EP$it" }

        return AnimeReleaseSpecs(
            group = group,
            resolution = resolution,
            source = source,
            codec = codec,
            subtitle = subtitle,
            episode = episode
        )
    }
}
