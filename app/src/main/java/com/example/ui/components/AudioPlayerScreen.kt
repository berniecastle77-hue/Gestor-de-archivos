package com.example.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioMetadataHelper
import com.example.data.AudioTrackMetadata
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.ui.theme.FilePalette
import kotlinx.coroutines.delay

enum class AudioRepeatMode {
  OFF,
  ALL,
  ONE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
  item: FileItem,
  queue: List<FileItem>,
  onSelectTrack: (FileItem) -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val context = LocalContext.current

  val effectiveQueue = remember(queue, item) {
    if (queue.any { it.id == item.id }) queue else listOf(item)
  }
  val currentIndex = remember(effectiveQueue, item.id) {
    effectiveQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
  }

  var isPlaying by remember { mutableStateOf(false) }
  var durationMs by remember { mutableIntStateOf(1) }
  var positionMs by remember { mutableIntStateOf(0) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableFloatStateOf(0f) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var isShuffleEnabled by remember { mutableStateOf(false) }
  var repeatMode by remember { mutableStateOf(AudioRepeatMode.ALL) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val metadata by produceState<AudioTrackMetadata?>(
    initialValue = null,
    key1 = item.id,
    key2 = item.lastModified,
  ) {
    value = AudioMetadataHelper.loadFullAudioMetadata(context, item)
  }

  val rawAccent = remember(metadata?.coverArt) {
    metadata?.coverArt?.let { AudioMetadataHelper.extractAccentColor(it) }
  }
  val targetAccentColor = remember(rawAccent) {
    if (rawAccent != null) Color(rawAccent) else FilePalette.Audio
  }
  val accentColor by animateColorAsState(
    targetValue = targetAccentColor,
    label = "audioAccent",
  )

  val artworkScale by animateFloatAsState(
    targetValue = if (isPlaying) 1.0f else 0.93f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessLow,
    ),
    label = "artworkScale",
  )

  val player = remember(item.id) {
    errorMsg = null
    positionMs = 0
    MediaPlayer().apply {
      setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      runCatching {
        if (item.isSafUri) setDataSource(context, Uri.parse(item.path))
        else setDataSource(item.path)
        prepare()
        durationMs = duration.coerceAtLeast(1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && playbackSpeed != 1.0f) {
          playbackParams = playbackParams.setSpeed(playbackSpeed)
        }
        start()
        isPlaying = true
      }.onFailure {
        isPlaying = false
        errorMsg = "No se pudo reproducir este formato de audio"
      }
    }
  }

  val latestRepeatMode by rememberUpdatedState(repeatMode)
  val latestShuffle by rememberUpdatedState(isShuffleEnabled)
  val latestQueue by rememberUpdatedState(effectiveQueue)
  val latestCurrentIndex by rememberUpdatedState(currentIndex)
  val latestItem by rememberUpdatedState(item)
  val latestOnSelectTrack by rememberUpdatedState(onSelectTrack)

  fun pickNextTrack(manual: Boolean): FileItem? {
    val q = latestQueue
    val cur = latestItem
    val idx = latestCurrentIndex
    if (q.size <= 1) {
      return if (latestRepeatMode == AudioRepeatMode.ALL && !manual) cur else null
    }
    if (latestShuffle) {
      val candidates = q.filter { it.id != cur.id }
      return candidates.randomOrNull()
    }
    val nextIdx = idx + 1
    return when {
      nextIdx < q.size -> q[nextIdx]
      latestRepeatMode == AudioRepeatMode.ALL || manual -> q.first()
      else -> null
    }
  }

  fun pickPreviousTrack(): FileItem? {
    val q = latestQueue
    val cur = latestItem
    val idx = latestCurrentIndex
    if (q.size <= 1) return null
    if (latestShuffle) {
      val candidates = q.filter { it.id != cur.id }
      return candidates.randomOrNull()
    }
    val prevIdx = idx - 1
    return if (prevIdx >= 0) q[prevIdx] else q.last()
  }

  DisposableEffect(player) {
    player.setOnCompletionListener {
      when {
        latestRepeatMode == AudioRepeatMode.ONE -> {
          runCatching {
            player.seekTo(0)
            player.start()
            positionMs = 0
            isPlaying = true
          }
        }
        else -> {
          val next = pickNextTrack(manual = false)
          if (next != null && next.id != latestItem.id) {
            latestOnSelectTrack(next)
          } else if (next != null && latestRepeatMode == AudioRepeatMode.ALL) {
            runCatching {
              player.seekTo(0)
              player.start()
              positionMs = 0
              isPlaying = true
            }
          } else {
            isPlaying = false
            positionMs = 0
          }
        }
      }
    }
    onDispose {
      runCatching {
        if (player.isPlaying) player.stop()
        player.release()
      }
    }
  }

  LaunchedEffect(isPlaying, player) {
    while (isPlaying) {
      if (!isScrubbing) {
        positionMs = runCatching { player.currentPosition }.getOrDefault(positionMs)
      }
      delay(200)
    }
  }

  val bgBrush = Brush.verticalGradient(
    colors = listOf(
      accentColor.copy(alpha = 0.24f),
      MaterialTheme.colorScheme.background,
      MaterialTheme.colorScheme.background,
    )
  )

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = Color.Transparent,
    modifier = Modifier.background(bgBrush),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = {
          Column {
            Text(
              text = "Reproductor de música",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (effectiveQueue.size > 1) {
              Text(
                text = "Pista ${currentIndex + 1} de ${effectiveQueue.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          if (effectiveQueue.size > 1) {
            IconButton(
              onClick = { showQueueSheet = true },
              modifier = Modifier.testTag("audio_queue_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Lista de reproducción")
            }
          }
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
          IconButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "Abrir con otra app")
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 540.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Album Artwork Card
        val coverBitmap = metadata?.coverArt
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = accentColor.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
          modifier = Modifier
            .fillMaxWidth(0.76f)
            .widthIn(max = 300.dp)
            .aspectRatio(1f)
            .graphicsLayer {
              scaleX = artworkScale
              scaleY = artworkScale
            }
            .shadow(
              elevation = if (isPlaying) 18.dp else 6.dp,
              shape = RoundedCornerShape(28.dp),
              ambientColor = accentColor,
              spotColor = accentColor,
            )
            .testTag("audio_cover_art_box"),
        ) {
          if (coverBitmap != null) {
            Image(
              bitmap = coverBitmap.asImageBitmap(),
              contentDescription = metadata?.album ?: metadata?.title ?: item.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.linearGradient(
                    colors = listOf(
                      accentColor.copy(alpha = 0.35f),
                      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    )
                  )
                ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = "Sin portada",
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(112.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Track Title, Artist, Album & Quality Chips
        val displayTitle = metadata?.title ?: item.name.substringBeforeLast('.')
        val artistAlbum = listOfNotNull(
          metadata?.artist,
          metadata?.album,
        ).joinToString(" · ")

        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("audio_track_title"),
          )
          Text(
            text = artistAlbum.ifBlank { item.name },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Spacer(modifier = Modifier.height(4.dp))

          // Technical badge strip (format, bitrate, year, size)
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val detailsParts = buildList {
              if (item.extension.isNotBlank()) add(item.extension.uppercase())
              metadata?.bitrateKbps?.let { add("$it kbps") }
              metadata?.year?.let { add(it) }
              add(FileFormatters.formatSize(item.sizeBytes))
            }
            Surface(
              color = accentColor.copy(alpha = 0.14f),
              shape = RoundedCornerShape(20.dp),
            ) {
              Text(
                text = detailsParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
              Surface(
                onClick = {
                  val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                  val nextSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                  playbackSpeed = nextSpeed
                  runCatching {
                    val wasPlaying = player.isPlaying
                    player.playbackParams = player.playbackParams.setSpeed(nextSpeed)
                    if (!wasPlaying) {
                      player.pause()
                      isPlaying = false
                    }
                  }
                },
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.testTag("audio_speed_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = "Velocidad de reproducción",
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (errorMsg != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = errorMsg ?: "",
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(16.dp),
            )
          }
        } else {
          // Seekbar & Timestamps
          val sliderValue = if (isScrubbing) scrubPositionMs else positionMs.toFloat()
          Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
              value = sliderValue.coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
              onValueChange = { newPos ->
                isScrubbing = true
                scrubPositionMs = newPos
              },
              onValueChangeFinished = {
                val targetMs = scrubPositionMs.toInt().coerceIn(0, durationMs)
                positionMs = targetMs
                runCatching { player.seekTo(targetMs) }
                isScrubbing = false
              },
              valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
              colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = accentColor.copy(alpha = 0.22f),
              ),
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = formatAudioTime(sliderValue.toInt()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = formatAudioTime(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Main Transport Controls
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                val currentPos = runCatching { player.currentPosition }.getOrDefault(positionMs)
                if (currentPos > 3000 || effectiveQueue.size <= 1) {
                  runCatching { player.seekTo(0) }
                  positionMs = 0
                } else {
                  pickPreviousTrack()?.let(onSelectTrack)
                }
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Pista anterior",
                modifier = Modifier.size(32.dp),
              )
            }

            FilledTonalIconButton(
              onClick = {
                val target = (positionMs - 10_000).coerceAtLeast(0)
                runCatching { player.seekTo(target) }
                positionMs = target
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = "Retroceder 10 segundos",
              )
            }

            FilledIconButton(
              onClick = {
                if (isPlaying) {
                  runCatching { player.pause() }
                  isPlaying = false
                } else {
                  runCatching {
                    player.start()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && playbackSpeed != 1.0f) {
                      player.playbackParams = player.playbackParams.setSpeed(playbackSpeed)
                    }
                  }
                  isPlaying = true
                }
              },
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = accentColor,
                contentColor = Color.White,
              ),
              modifier = Modifier
                .size(72.dp)
                .testTag("audio_play_pause_button"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                modifier = Modifier.size(38.dp),
              )
            }

            FilledTonalIconButton(
              onClick = {
                val target = (positionMs + 10_000).coerceAtMost(durationMs)
                runCatching { player.seekTo(target) }
                positionMs = target
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Forward10,
                contentDescription = "Adelantar 10 segundos",
              )
            }

            IconButton(
              onClick = {
                val next = pickNextTrack(manual = true)
                if (next != null && next.id != item.id) {
                  onSelectTrack(next)
                } else {
                  runCatching { player.seekTo(0) }
                  positionMs = 0
                }
              },
              enabled = effectiveQueue.size > 1,
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Siguiente pista",
                modifier = Modifier.size(32.dp),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Secondary Controls: Shuffle, Queue & Repeat
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { isShuffleEnabled = !isShuffleEnabled },
              modifier = Modifier.testTag("audio_shuffle_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Aleatorio",
                tint = if (isShuffleEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (effectiveQueue.size > 1) {
              Surface(
                onClick = { showQueueSheet = true },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Cola (${effectiveQueue.size})",
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }
            }

            IconButton(
              onClick = {
                repeatMode =
                  when (repeatMode) {
                    AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                    AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                    AudioRepeatMode.ONE -> AudioRepeatMode.OFF
                  }
              },
              modifier = Modifier.testTag("audio_repeat_button"),
            ) {
              Icon(
                imageVector =
                  if (repeatMode == AudioRepeatMode.ONE) Icons.Rounded.RepeatOne
                  else Icons.Rounded.Repeat,
                contentDescription = "Modo repetir",
                tint =
                  if (repeatMode == AudioRepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                  else accentColor,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  if (showQueueSheet) {
    ModalBottomSheet(
      onDismissRequest = { showQueueSheet = false },
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp)
          .padding(bottom = 20.dp),
      ) {
        Text(
          text = "Cola de reproducción (${effectiveQueue.size})",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(340.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(vertical = 6.dp),
        ) {
          itemsIndexed(effectiveQueue, key = { idx, track -> "${idx}_${track.id}" }) { idx, track ->
            val isCurrent = track.id == item.id
            Surface(
              color =
                if (isCurrent) accentColor.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(
                width = if (isCurrent) 1.5.dp else 1.dp,
                color = if (isCurrent) accentColor else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                  showQueueSheet = false
                  if (!isCurrent) onSelectTrack(track)
                },
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                FileIconBadge(item = track, size = 42.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = track.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) accentColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${idx + 1}. ${track.extension.uppercase()} · ${FileFormatters.formatSize(track.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  imageVector = if (isCurrent) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                  contentDescription = null,
                  tint = if (isCurrent) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun formatAudioTime(ms: Int): String {
  val totalSec = (ms / 1000).coerceAtLeast(0)
  val hours = totalSec / 3600
  val min = (totalSec % 3600) / 60
  val sec = totalSec % 60
  return if (hours > 0) {
    String.format("%d:%02d:%02d", hours, min, sec)
  } else {
    String.format("%d:%02d", min, sec)
  }
}
