package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AudioTrackMetadata
import com.example.data.FileItem
import com.example.data.FileType
import com.example.data.LrcLoadResult
import com.example.media.AudioPlaybackUiState
import com.example.ui.components.AudioPlayerScreen
import com.example.ui.theme.GestorArchivosTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioPlayerLyricsUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `audio player advances active lyric line and auto scrolls as positionMs progresses`() {
    val track = FileItem(
      id = "/music/demo.mp3",
      name = "demo.mp3",
      path = "/music/demo.mp3",
      parentPath = "/music",
      isDirectory = false,
      sizeBytes = 1024L,
      lastModified = 1000L,
      fileType = FileType.AUDIO,
    )
    val lrcContent = buildString {
      appendLine("[ti:Demo]")
      for (i in 0 until 20) {
        val sec = (i + 1) * 5
        val min = sec / 60
        val remSec = sec % 60
        appendLine("[%02d:%02d.00]Verso número %d cantado".format(min, remSec, i + 1))
      }
    }

    var state by mutableStateOf(
      AudioPlaybackUiState(
        currentItem = track,
        queue = listOf(track),
        currentIndex = 0,
        isPlaying = true,
        positionMs = 0L,
        durationMs = 120_000L,
        currentMetadata = AudioTrackMetadata(
          title = "Demo",
          artist = "Artista",
          album = "Álbum",
          durationMs = 120_000L,
          bitrateKbps = 320,
          year = "2025",
          genre = "Pop",
          coverArt = null,
        ),
      )
    )

    composeTestRule.setContent {
      GestorArchivosTheme {
        AudioPlayerScreen(
          playbackState = state,
          onSkipToQueueIndex = {},
          onTogglePlayPause = {},
          onSeekTo = {},
          onPrevious = {},
          onNext = {},
          onCycleSpeed = {},
          onToggleShuffle = {},
          onCycleRepeat = {},
          onOpenExternal = {},
          onShare = {},
          onMinimize = {},
          onLoadLrc = { LrcLoadResult(rawText = lrcContent, resolvedPath = "/music/demo.lrc", sourceLabel = "demo.lrc") },
        )
      }
    }

    // Advance playback position to 11s -> line 2 ([00:10.00]Verso número 2 cantado) must update live on the Cover pill
    state = state.copy(positionMs = 11_000L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Verso número 2 cantado").assertIsDisplayed()

    // Switch to Lyrics tab and advance deep into the song (82s -> line 16 at [01:20.00]); auto-scroll must reveal line 16
    composeTestRule.onNodeWithTag("audio_tab_lyrics").performClick()
    composeTestRule.waitForIdle()
    state = state.copy(positionMs = 82_000L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Verso número 16 cantado").assertIsDisplayed()
  }
}
