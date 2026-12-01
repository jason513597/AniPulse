package com.example

import com.example.domain.model.AnimeSpecFilter
import com.example.domain.model.ByteFormatter
import com.example.domain.model.FeedType
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.model.WatchRule
import com.example.domain.parser.AnimeReleaseParser
import com.example.domain.parser.BencodeParser
import com.example.domain.parser.MagnetUriParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ParserUnitTest {

    @Test
    fun parseMagnetUri_normalizesBase32AndExtractsTrackers() {
        // 32-char Base32 for 20-byte SHA-1 (all 'a' -> 0x00 * 20)
        val base32Zero = "a".repeat(32)
        val uri = "magnet:?xt=urn:btih:$base32Zero&dn=Ubuntu%2024.04%20ISO&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce&xl=4096"
        val res = MagnetUriParser.parse(uri)
        assertTrue(res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("0".repeat(40), details.infoHashHex)
        assertEquals("Ubuntu 24.04 ISO", details.name)
        assertEquals(4096L, details.totalSizeBytes)
        assertEquals(listOf("udp://tracker.opentrackr.org:1337/announce"), details.trackers)
    }

    @Test
    fun parseTorrentBytes_decodesMultiFileAndComputesExactSha1() {
        val tracker = "http://tracker.test/announce" // 28 chars
        val pieceHash = "01234567890123456789" // 20 bytes
        val sample = (
            "d" +
                "8:announce${tracker.length}:$tracker" +
                "10:created by11:MagnetPulse" +
                "4:info" +
                "d" +
                    "5:files" +
                    "l" +
                        "d6:lengthi1024e4:pathl8:test.txtee" +
                        "d6:lengthi2048e4:pathl3:sub7:doc.pdfee" +
                    "e" +
                    "4:name10:sample_dir" +
                    "12:piece lengthi16384e" +
                    "6:pieces20:$pieceHash" +
                "e" +
            "e"
        ).toByteArray(StandardCharsets.UTF_8)

        val res = BencodeParser.parseTorrentBytes(sample)
        assertTrue("Expected success but got ${res.exceptionOrNull()}", res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("sample_dir", details.name)
        assertEquals(3072L, details.totalSizeBytes)
        assertEquals(2, details.files.size)
        assertEquals("sub/doc.pdf", details.files[1].path)
        assertEquals(40, details.infoHashHex.length)
        assertEquals(1, details.pieceCount)
        assertEquals(16384L, details.pieceLength)
        assertTrue(details.magnetUri.startsWith("magnet:?xt=urn:btih:${details.infoHashHex}"))
    }

    @Test
    fun parseAnimeTitle_extractsFansubGroupEpisodeResolutionSourceCodecSubtitle() {
        val webTitle = "[ANi] 葬送的芙莉蓮 / Sousou no Frieren - 28 [1080P][Baha][WEB-DL][HEVC][CHT]"
        val webSpecs = AnimeReleaseParser.parseTitle(webTitle)
        assertEquals("ANi", webSpecs.group)
        assertEquals("EP28", webSpecs.episode)
        assertEquals("1080P", webSpecs.resolution)
        assertEquals("WEB-DL", webSpecs.source)
        assertEquals("HEVC", webSpecs.codec)
        assertEquals("繁體中文", webSpecs.subtitle)

        val bdTitle = "[VCB-Studio] Bocchi the Rock! [Ma10p_1080p][BDRip][簡繁字幕]"
        val bdSpecs = AnimeReleaseParser.parseTitle(bdTitle)
        assertEquals("VCB-Studio", bdSpecs.group)
        assertEquals("1080P", bdSpecs.resolution)
        assertEquals("BDRip", bdSpecs.source)
        assertEquals("HEVC 10bit", bdSpecs.codec)
        assertEquals("簡繁字幕", bdSpecs.subtitle)
    }

    @Test
    fun parseHumanSizeToBytes_handlesGiBAndMbUnits() {
        val gibBytes = ByteFormatter.parseHumanSizeToBytes("1.5 GiB")
        assertEquals((1.5 * 1024.0 * 1024.0 * 1024.0).toLong(), gibBytes)

        val mbBytes = ByteFormatter.parseHumanSizeToBytes("418.5 MB")
        assertEquals((418.5 * 1024.0 * 1024.0).toLong(), mbBytes)

        assertEquals(0L, ByteFormatter.parseHumanSizeToBytes("unknown"))
    }

    @Test
    fun animeSpecFilter_matchesExpectedResolutionsSubtitlesAndCodecs() {
        val fhdWeb = "[ANi] 葬送的芙莉蓮 - 28 [1080P][WEB-DL][HEVC][CHT]"
        val uhdBd = "[VCB-Studio] Akira [2160p][BDRip][Ma10p][CHS]"

        assertTrue(AnimeSpecFilter.ALL.matches(fhdWeb))
        assertTrue(AnimeSpecFilter.RES_1080P.matches(fhdWeb))
        assertFalse(AnimeSpecFilter.RES_2160P.matches(fhdWeb))
        assertTrue(AnimeSpecFilter.SUB_CHT.matches(fhdWeb))
        assertFalse(AnimeSpecFilter.SOURCE_BD.matches(fhdWeb))
        assertTrue(AnimeSpecFilter.CODEC_HEVC.matches(fhdWeb))

        assertTrue(AnimeSpecFilter.RES_2160P.matches(uhdBd))
        assertTrue(AnimeSpecFilter.SOURCE_BD.matches(uhdBd))
        assertTrue(AnimeSpecFilter.CODEC_HEVC.matches(uhdBd))
        assertFalse(AnimeSpecFilter.SUB_CHT.matches(uhdBd))
    }

    @Test
    fun subscriptionFeed_matchesKeywordRulesRespectsIncludeAndExclude() {
        val feed = SubscriptionFeed(
            id = "test_feed",
            name = "Test Feed",
            url = "https://example.com/rss",
            feedType = FeedType.RSS,
            includeKeywords = "芙莉蓮, 迷宮飯",
            excludeKeywords = "720p, RAW"
        )
        val matchingItem = TorrentResource(
            infoHash = "1".repeat(40),
            title = "[ANi] 葬送的芙莉蓮 - 28 [1080P][CHT]",
            magnetUri = "magnet:?xt=urn:btih:${"1".repeat(40)}"
        )
        val excludedItem = TorrentResource(
            infoHash = "2".repeat(40),
            title = "[Ohys-Raws] 葬送的芙莉蓮 - 28 (720p)",
            magnetUri = "magnet:?xt=urn:btih:${"2".repeat(40)}"
        )
        val unrelatedItem = TorrentResource(
            infoHash = "3".repeat(40),
            title = "[ANi] 藥師少女的獨語 - 24 [1080P][CHT]",
            magnetUri = "magnet:?xt=urn:btih:${"3".repeat(40)}"
        )

        assertTrue(feed.matchesKeywordRules(matchingItem))
        assertFalse(feed.matchesKeywordRules(excludedItem))
        assertFalse(feed.matchesKeywordRules(unrelatedItem))
    }

    @Test
    fun watchRule_matchesKeywordAndPreferredSpec() {
        val rule = WatchRule(
            id = "rule_1",
            keyword = "芙莉蓮",
            preferredSpec = "1080P 繁體中文"
        )
        val target = TorrentResource(
            infoHash = "a".repeat(40),
            title = "[ANi] 葬送的芙莉蓮 - 28 [1080P][HEVC][CHT]",
            magnetUri = "magnet:?xt=urn:btih:${"a".repeat(40)}"
        )
        val wrongRes = TorrentResource(
            infoHash = "b".repeat(40),
            title = "[ANi] 葬送的芙莉蓮 - 28 [720P][CHT]",
            magnetUri = "magnet:?xt=urn:btih:${"b".repeat(40)}"
        )
        val wrongSub = TorrentResource(
            infoHash = "c".repeat(40),
            title = "[ANi] 葬送的芙莉蓮 - 28 [1080P][CHS]",
            magnetUri = "magnet:?xt=urn:btih:${"c".repeat(40)}"
        )

        assertTrue(rule.matches(target))
        assertFalse(rule.matches(wrongRes))
        assertFalse(rule.matches(wrongSub))
    }
}

