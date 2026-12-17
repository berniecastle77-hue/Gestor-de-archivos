package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.AudioPlaybackUiState
import com.example.ui.theme.FilePalette

@Composable
fun MiniAudioPlayerBar(
  state: AudioPlaybackUiState,
  onExpand: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onNext: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val item = state.currentItem ?: return
  val fallbackTitle = item.name.substringBeforeLast('.').ifBlank { item.name }
  val title = state.currentMetadata?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
  val artist = state.currentMetadata?.artist?.takeIf { it.isNotBlank() }
    ?: state.currentMetadata?.album?.takeIf { it.isNotBlank() }
    ?: item.extension.uppercase().ifBlank { "Audio" }
  val cover = state.activeCoverBitmap ?: state.currentMetadata?.coverArt
  val progress = if (state.durationMs > 0L) {
    (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
      .clickable(onClick = onExpand)
      .testTag("mini_player_bar"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      LinearProgressIndicator(
        progress = { progress },
        color = FilePalette.Audio,
        trackColor = FilePalette.Audio.copy(alpha = 0.18f),
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp),
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = FilePalette.Audio.copy(alpha = 0.16f),
          modifier = Modifier.size(44.dp),
        ) {
          if (cover != null) {
            Image(
              bitmap = cover.asImageBitmap(),
              contentDescription = title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = FilePalette.Audio,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        FilledIconButton(
          onClick = onTogglePlayPause,
          colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = FilePalette.Audio,
            contentColor = Color.White,
          ),
          modifier = Modifier
            .size(48.dp)
            .testTag("mini_player_play_pause"),
        ) {
          Icon(
            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
          )
        }

        if (state.queue.size > 1) {
          IconButton(
            onClick = onNext,
            modifier = Modifier.size(48.dp),
          ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente pista")
          }
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .testTag("mini_player_close"),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Detener reproductor")
        }
      }
    }
  }
}
