package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BookmarkEntity
import com.example.domain.model.TorrentFileEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AniPulse", appName)
  }

  @Test
  fun `bookmark entity filesJson round trip`() {
    val files = listOf(
      TorrentFileEntry(path = "Frieren/01.mkv", sizeBytes = 1_450_000_000L),
      TorrentFileEntry(path = "Frieren/02.mkv", sizeBytes = 1_420_000_000L)
    )
    val encoded = BookmarkEntity.encodeFilesJson(files)
    val decoded = BookmarkEntity.decodeFilesJson(encoded)
    assertEquals(files, decoded)
  }
}
