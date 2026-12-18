package com.example.ui.components

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.AudioEnergyAnalyzer
import com.example.data.AudioEnergyProfile
import com.example.data.AudioMetadataHelper
import com.example.data.AudioTrackMetadata
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.LrcDocument
import com.example.data.LrcLoadResult
import com.example.data.LrcParser
import com.example.data.LrcSyncEngine
import com.example.data.OnlineAutoLookupResult
import com.example.data.OnlineCoverCandidate
import com.example.data.OnlineLyricsCandidate
import com.example.data.OnlineMediaLookupRepository
import com.example.data.PlaybackHistoryEntity
import com.example.data.PlaylistTrackEntity
import com.example.data.PlaylistWithCount
import com.example.media.AudioPlaybackUiState
import com.example.media.AudioRepeatMode
import com.example.ui.theme.FilePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

enum class AudioPlayerMode(val label: String) {
  COVER("Portada"),
  LYRICS("Letras"),
  SYNC("Sincro .lrc"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
  playbackState: AudioPlaybackUiState,
  playlists: List<PlaylistWithCount> = emptyList(),
  playbackHistory: List<PlaybackHistoryEntity> = emptyList(),
  autoFetchCoverArt: Boolean = true,
  autoFetchLyrics: Boolean = true,
  onSkipToQueueIndex: (Int) -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onCycleSpeed: () -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onMinimize: () -> Unit,
  onLoadLrc: suspend (FileItem) -> LrcLoadResult = { LrcLoadResult(null, null, null) },
  onLoadLrcFileItem: suspend (FileItem) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
  onLoadLrcUri: suspend (Uri) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
  onSaveLrc: suspend (FileItem, String) -> Result<String> = { _, _ -> Result.failure(UnsupportedOperationException()) },
  onAutoLookupOnline: suspend (FileItem, AudioTrackMetadata?, Boolean, Boolean) -> OnlineAutoLookupResult = { _, _, _, _ -> OnlineAutoLookupResult() },
  onSearchOnlineCovers: suspend (String?, String?, String?, String?) -> Result<List<OnlineCoverCandidate>> = { _, _, _, _ -> Result.success(emptyList()) },
  onApplyOnlineCover: suspend (FileItem, OnlineCoverCandidate, Boolean) -> Result<String> = { _, _, _ -> Result.failure(UnsupportedOperationException()) },
  onSearchOnlineLyrics: suspend (String?, String?, String?, Int?, String?) -> Result<List<OnlineLyricsCandidate>> = { _, _, _, _, _ -> Result.success(emptyList()) },
  onCacheOnlineLyrics: suspend (FileItem, String, Boolean, String) -> Unit = { _, _, _, _ -> },
  onCreatePlaylist: (String, List<FileItem>) -> Unit = { _, _ -> },
  onDeletePlaylist: (Long) -> Unit = {},
  onAddTrackToPlaylist: (Long, FileItem) -> Unit = { _, _ -> },
  onRemoveTrackFromPlaylist: (Long) -> Unit = {},
  observePlaylistTracks: (Long) -> Flow<List<PlaylistTrackEntity>> = { emptyFlow() },
  onPlayPlaylist: (Long) -> Unit = {},
  onPlayHistoryEntry: (PlaybackHistoryEntity, Boolean) -> Unit = { _, _ -> },
  onClearHistory: () -> Unit = {},
) {
  val item = playbackState.currentItem ?: return
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var playerMode by remember { mutableStateOf(AudioPlayerMode.COVER) }
  var studioTab by remember { mutableStateOf(LrcStudioTab.MANUAL) }

  var showQueueLibrarySheet by remember { mutableStateOf(false) }
  var showOnlineCoverSheet by remember { mutableStateOf(false) }
  var showOnlineLyricsSheet by remember { mutableStateOf(false) }

  BackHandler {
    when {
      playerMode != AudioPlayerMode.COVER -> playerMode = AudioPlayerMode.COVER
      else -> onMinimize()
    }
  }

  val effectiveQueue = remember(playbackState.queue, item) {
    if (playbackState.queue.any { it.id == item.id }) playbackState.queue else listOf(item)
  }
  val currentIndex = playbackState.currentIndex.coerceIn(0, (effectiveQueue.size - 1).coerceAtLeast(0))

  val isPlaying = playbackState.isPlaying
  val durationMs = playbackState.durationMs.coerceAtLeast(1L).toInt()
  val positionMs = playbackState.positionMs.coerceAtLeast(0L).toInt()
  val playbackSpeed = playbackState.playbackSpeed
  val isShuffleEnabled = playbackState.shuffleEnabled
  val repeatMode = playbackState.repeatMode
  val metadata = playbackState.currentMetadata
  val coverBitmap = playbackState.activeCoverBitmap ?: metadata?.coverArt
  val errorMsg = playbackState.errorMessage

  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableFloatStateOf(0f) }

  // LRC lyrics & synchronization state per track
  var lrcDoc by remember(item.id) { mutableStateOf(LrcDocument()) }
  var rawLrcText by remember(item.id) { mutableStateOf("") }
  var savedLrcSnapshot by remember(item.id) { mutableStateOf("") }
  var lrcSourceLabel by remember(item.id) { mutableStateOf<String?>(null) }
  var nearbyLrcFiles by remember(item.id) { mutableStateOf<List<FileItem>>(emptyList()) }
  var energyProfile by remember(item.id) { mutableStateOf<AudioEnergyProfile?>(null) }
  var isAnalyzingAudio by remember(item.id) { mutableStateOf(false) }
  var isSavingLrc by remember(item.id) { mutableStateOf(false) }
  var lrcStatusBanner by remember(item.id) { mutableStateOf<String?>(null) }
  var localLrcCheckedForId by remember(item.id) { mutableStateOf(false) }
  var onlineLookupDoneForId by remember(item.id) { mutableStateOf(false) }

  val fallbackTitle = remember(item.name) {
    item.name.substringBeforeLast('.').ifBlank { item.name }
  }
  val parsedQuery = remember(item.id, metadata?.title, metadata?.artist, metadata?.album) {
    OnlineMediaLookupRepository.parseTrackQuery(item.name, metadata)
  }
  val targetLrcFileName = "$fallbackTitle.lrc"

  LaunchedEffect(item.id) {
    val loaded = onLoadLrc(item)
    nearbyLrcFiles = loaded.nearbyLrcFiles
    lrcSourceLabel = loaded.sourceLabel
    if (!loaded.rawText.isNullOrBlank()) {
      lrcDoc = LrcParser.parse(loaded.rawText)
      rawLrcText = loaded.rawText
      savedLrcSnapshot = loaded.rawText
    }
    localLrcCheckedForId = true
  }

  LaunchedEffect(item.id, localLrcCheckedForId, metadata?.title, metadata?.artist, autoFetchCoverArt, autoFetchLyrics) {
    if (!localLrcCheckedForId || onlineLookupDoneForId) return@LaunchedEffect
    if (metadata == null) return@LaunchedEffect
    onlineLookupDoneForId = true

    val needCover = coverBitmap == null && autoFetchCoverArt
    val needLyrics = rawLrcText.isBlank() && autoFetchLyrics
    val result = onAutoLookupOnline(item, metadata, needCover, needLyrics)
    if (result.lyricsText != null && rawLrcText.isBlank()) {
      val parsed = LrcSyncEngine.createFromInputText(result.lyricsText, metadata, fallbackTitle)
      lrcDoc = parsed
      rawLrcText = result.lyricsText
      savedLrcSnapshot = ""
      lrcSourceLabel = result.lyricsSource ?: "En línea"
      lrcStatusBanner = if (result.lyricsSynced) {
        "Letra sincronizada encontrada en línea"
      } else {
        "Letra encontrada en línea"
      }
    }
    if (result.coverUpdated) {
      lrcStatusBanner = lrcStatusBanner ?: "Portada obtenida automáticamente"
    }
  }

  LaunchedEffect(lrcStatusBanner) {
    if (lrcStatusBanner != null) {
      delay(3000)
      lrcStatusBanner = null
    }
  }

  val hasUnsavedLrcChanges = rawLrcText.isNotBlank() && rawLrcText != savedLrcSnapshot
  val effectivePositionMs = if (isScrubbing) scrubPositionMs.toLong() else playbackState.positionMs.coerceAtLeast(0L)
  val activeLineIndex = remember(lrcDoc, effectivePositionMs) {
    LrcParser.findActiveLineIndex(lrcDoc.lines, effectivePositionMs, lrcDoc.offsetMs)
  }

  val importLrcLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      coroutineScope.launch {
        onLoadLrcUri(uri)
          .onSuccess { importedText ->
            val parsed = LrcSyncEngine.createFromInputText(importedText, metadata, fallbackTitle)
            lrcDoc = parsed
            rawLrcText = if (LrcParser.looksLikeLrc(importedText)) importedText else LrcParser.serialize(parsed)
            lrcSourceLabel = "Importado"
            lrcStatusBanner = "Letra importada (${parsed.lyricLineCount} líneas)"
          }
          .onFailure {
            lrcStatusBanner = it.message ?: "No se pudo importar el archivo"
          }
      }
    }
  }

  val rawAccent = remember(coverBitmap) {
    coverBitmap?.let { AudioMetadataHelper.extractAccentColor(it) }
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

  val seekToMs: (Long) -> Unit = { targetMs ->
    onSeekTo(targetMs.coerceIn(0L, durationMs.toLong()))
  }

  val updateLrcDoc: (LrcDocument) -> Unit = { newDoc ->
    lrcDoc = newDoc
    rawLrcText = LrcParser.serialize(newDoc)
  }

  val applyRawEditorToDoc: () -> Unit = {
    val parsed = LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
    lrcDoc = parsed
    lrcStatusBanner = "Letra aplicada (${parsed.lyricLineCount} líneas)"
  }

  val saveCurrentLrc: () -> Unit = {
    coroutineScope.launch {
      isSavingLrc = true
      val effectiveText =
        if (playerMode == AudioPlayerMode.SYNC && studioTab == LrcStudioTab.RAW_EDITOR) {
          val parsed = LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
          lrcDoc = parsed
          rawLrcText.ifBlank { LrcParser.serialize(parsed) }
        } else {
          LrcParser.serialize(lrcDoc).also { rawLrcText = it }
        }
      onSaveLrc(item, effectiveText)
        .onSuccess { savedName ->
          savedLrcSnapshot = effectiveText
          lrcSourceLabel = savedName
          lrcStatusBanner = "Guardado: $savedName"
        }
        .onFailure { err ->
          lrcStatusBanner = err.message ?: "Error al guardar .lrc"
        }
      isSavingLrc = false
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
          IconButton(
            onClick = onMinimize,
            modifier = Modifier.testTag("audio_minimize_button"),
          ) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimizar reproductor")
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
          IconButton(
            onClick = { showOnlineCoverSheet = true },
            modifier = Modifier.testTag("audio_search_cover_button"),
          ) {
            Icon(Icons.Rounded.ImageSearch, contentDescription = "Buscar portada en línea")
          }
          IconButton(
            onClick = { showQueueLibrarySheet = true },
            modifier = Modifier.testTag("audio_queue_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Cola, listas e historial")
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
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top Mode Switcher: Portada / Letras / Sincro .lrc
      Row(
        modifier = Modifier
          .widthIn(max = 540.dp)
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 4.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        AudioPlayerMode.entries.forEach { mode ->
          val selected = playerMode == mode
          val tag = when (mode) {
            AudioPlayerMode.COVER -> "audio_tab_cover"
            AudioPlayerMode.LYRICS -> "audio_tab_lyrics"
            AudioPlayerMode.SYNC -> "audio_tab_sync"
          }
          Surface(
            onClick = {
              if (playerMode == AudioPlayerMode.SYNC && studioTab == LrcStudioTab.RAW_EDITOR && mode != AudioPlayerMode.SYNC) {
                lrcDoc = LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
              }
              playerMode = mode
            },
            color = if (selected) accentColor else Color.Transparent,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag(tag),
          ) {
            Row(
              modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val modeIcon = when (mode) {
                AudioPlayerMode.COVER -> Icons.Rounded.Album
                AudioPlayerMode.LYRICS -> Icons.Rounded.Lyrics
                AudioPlayerMode.SYNC -> Icons.Rounded.EditNote
              }
              Icon(
                imageVector = modeIcon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = if (mode == AudioPlayerMode.SYNC && hasUnsavedLrcChanges) "${mode.label}*" else mode.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      AnimatedVisibility(visible = lrcStatusBanner != null) {
        Surface(
          color = accentColor.copy(alpha = 0.16f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .widthIn(max = 540.dp)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
          Text(
            text = lrcStatusBanner ?: "",
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      when (playerMode) {
        AudioPlayerMode.COVER -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 540.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
          ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Album Artwork Card (tap to search cover online if desired)
            Surface(
              onClick = { showOnlineCoverSheet = true },
              shape = RoundedCornerShape(28.dp),
              color = accentColor.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
              modifier = Modifier
                .fillMaxWidth(0.74f)
                .widthIn(max = 290.dp)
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
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Album,
                      contentDescription = "Sin portada",
                      tint = accentColor.copy(alpha = 0.85f),
                      modifier = Modifier.size(96.dp),
                    )
                    Surface(
                      color = accentColor.copy(alpha = 0.2f),
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Text(
                        text = "Tocar para buscar portada",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val displayTitle = metadata?.title ?: fallbackTitle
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

              val activeLineText = lrcDoc.lines.getOrNull(activeLineIndex)?.text?.takeIf { it.isNotBlank() }
              Surface(
                onClick = {
                  if (lrcDoc.lines.isNotEmpty()) {
                    playerMode = AudioPlayerMode.LYRICS
                  } else {
                    showOnlineLyricsSheet = true
                  }
                },
                color = accentColor.copy(alpha = 0.11f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                  .padding(top = 4.dp)
                  .minimumInteractiveComponentSize(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = activeLineText
                      ?: if (lrcDoc.lines.isNotEmpty()) "Letra .lrc disponible · Toca para ver"
                      else "Buscar o añadir letra (.lrc)",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Spacer(modifier = Modifier.height(2.dp))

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
                    onClick = onCycleSpeed,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .testTag("audio_speed_button"),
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

            Spacer(modifier = Modifier.height(14.dp))

            if (errorMsg != null) {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = errorMsg,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  style = MaterialTheme.typography.bodyMedium,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(16.dp),
                )
              }
            } else {
              val sliderValue = if (isScrubbing) scrubPositionMs else positionMs.toFloat()
              Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                  value = sliderValue.coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
                  onValueChange = { newPos ->
                    isScrubbing = true
                    scrubPositionMs = newPos
                  },
                  onValueChangeFinished = {
                    seekToMs(scrubPositionMs.toLong())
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

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = onPrevious,
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Pista anterior",
                    modifier = Modifier.size(32.dp),
                  )
                }

                FilledTonalIconButton(
                  onClick = { seekToMs((positionMs - 10_000L).coerceAtLeast(0L)) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "Retroceder 10 segundos",
                  )
                }

                FilledIconButton(
                  onClick = onTogglePlayPause,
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
                  onClick = { seekToMs((positionMs + 10_000L).coerceAtMost(durationMs.toLong())) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "Adelantar 10 segundos",
                  )
                }

                IconButton(
                  onClick = onNext,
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

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = onToggleShuffle,
                  modifier = Modifier.testTag("audio_shuffle_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Aleatorio",
                    tint = if (isShuffleEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                Surface(
                  onClick = { showQueueLibrarySheet = true },
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                  shape = RoundedCornerShape(20.dp),
                  modifier = Modifier.minimumInteractiveComponentSize(),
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
                      text = "Cola (${effectiveQueue.size}) · Listas",
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }
                }

                IconButton(
                  onClick = onCycleRepeat,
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

        AudioPlayerMode.LYRICS -> {
          Box(
            modifier = Modifier
              .weight(1f)
              .widthIn(max = 600.dp)
              .fillMaxWidth(),
          ) {
            LrcLyricsPlaybackView(
              lrcDoc = lrcDoc,
              activeLineIndex = activeLineIndex,
              positionMs = if (isScrubbing) scrubPositionMs.toLong() else positionMs.toLong(),
              durationMs = durationMs.toLong(),
              lrcSourceLabel = lrcSourceLabel,
              nearbyLrcFiles = nearbyLrcFiles,
              accentColor = accentColor,
              onSeekToMs = seekToMs,
              onOpenStudio = { targetTab ->
                studioTab = targetTab
                playerMode = AudioPlayerMode.SYNC
              },
              onImportPicker = {
                importLrcLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
              },
              onSelectNearbyLrc = { nearby ->
                coroutineScope.launch {
                  onLoadLrcFileItem(nearby)
                    .onSuccess { text ->
                      lrcDoc = LrcParser.parse(text)
                      rawLrcText = text
                      savedLrcSnapshot = text
                      lrcSourceLabel = nearby.name
                      lrcStatusBanner = "Cargado: ${nearby.name}"
                    }
                    .onFailure {
                      lrcStatusBanner = "No se pudo leer ${nearby.name}"
                    }
                }
              },
              onSearchOnlineLyrics = { showOnlineLyricsSheet = true },
            )
          }
          CompactAudioMiniTransport(
            positionMs = if (isScrubbing) scrubPositionMs.toInt() else positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            playbackSpeed = playbackSpeed,
            accentColor = accentColor,
            hasQueue = effectiveQueue.size > 1,
            onScrub = { newVal ->
              isScrubbing = true
              scrubPositionMs = newVal
            },
            onScrubFinished = {
              seekToMs(scrubPositionMs.toLong())
              isScrubbing = false
            },
            onRewind5s = { seekToMs((positionMs - 5_000L).coerceAtLeast(0L)) },
            onForward5s = { seekToMs((positionMs + 5_000L).coerceAtMost(durationMs.toLong())) },
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onCycleSpeed = onCycleSpeed,
          )
        }

        AudioPlayerMode.SYNC -> {
          Box(
            modifier = Modifier
              .weight(1f)
              .widthIn(max = 620.dp)
              .fillMaxWidth(),
          ) {
            LrcSyncStudioView(
              lrcDoc = lrcDoc,
              rawEditorText = rawLrcText,
              selectedTab = studioTab,
              positionMs = positionMs.toLong(),
              durationMs = durationMs.toLong(),
              isAnalyzingAudio = isAnalyzingAudio,
              energyProfile = energyProfile,
              hasUnsavedChanges = hasUnsavedLrcChanges,
              isSavingLrc = isSavingLrc,
              targetLrcFileName = targetLrcFileName,
              accentColor = accentColor,
              onSelectTab = { nextTab ->
                if (studioTab == LrcStudioTab.RAW_EDITOR && nextTab != LrcStudioTab.RAW_EDITOR) {
                  lrcDoc = LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
                }
                studioTab = nextTab
              },
              onUpdateDocument = updateLrcDoc,
              onUpdateRawText = { rawLrcText = it },
              onApplyRawText = applyRawEditorToDoc,
              onFillMetadataTags = {
                val parsed = LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
                val filled = LrcSyncEngine.fillTrackTags(parsed, metadata, fallbackTitle)
                updateLrcDoc(filled)
                lrcStatusBanner = "Etiquetas ID3 añadidas"
              },
              onRunAudioAutoSync = { customIntroMs ->
                coroutineScope.launch {
                  isAnalyzingAudio = true
                  val currentDoc =
                    if (studioTab == LrcStudioTab.RAW_EDITOR) {
                      LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
                    } else {
                      lrcDoc
                    }
                  val profileResult = energyProfile?.let { Result.success(it) }
                    ?: AudioEnergyAnalyzer.analyzeAudioEnergy(context, item, durationMs.toLong())
                  profileResult.onSuccess { prof ->
                    energyProfile = prof
                    val synced = LrcSyncEngine.autoSyncWithEnergyProfile(currentDoc, prof, customIntroMs)
                    updateLrcDoc(synced)
                    lrcStatusBanner = "Sincronización automática por audio lista (${synced.syncedCount} líneas)"
                  }.onFailure {
                    val synced = LrcSyncEngine.autoSyncProportional(currentDoc, durationMs.toLong(), customIntroMs)
                    updateLrcDoc(synced)
                    lrcStatusBanner = "Sincronización proporcional aplicada (${synced.syncedCount} líneas)"
                  }
                  isAnalyzingAudio = false
                }
              },
              onRunFastAutoSync = { customIntroMs ->
                val currentDoc =
                  if (studioTab == LrcStudioTab.RAW_EDITOR) {
                    LrcSyncEngine.createFromInputText(rawLrcText, metadata, fallbackTitle)
                  } else {
                    lrcDoc
                  }
                val synced = LrcSyncEngine.autoSyncProportional(currentDoc, durationMs.toLong(), customIntroMs)
                updateLrcDoc(synced)
                lrcStatusBanner = "Sincronización rápida aplicada (${synced.syncedCount} líneas)"
              },
              onSeekToMs = seekToMs,
              onImportPicker = {
                importLrcLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
              },
              onSaveLrc = saveCurrentLrc,
              onSearchOnlineLyrics = { showOnlineLyricsSheet = true },
            )
          }
          CompactAudioMiniTransport(
            positionMs = if (isScrubbing) scrubPositionMs.toInt() else positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            playbackSpeed = playbackSpeed,
            accentColor = accentColor,
            hasQueue = effectiveQueue.size > 1,
            onScrub = { newVal ->
              isScrubbing = true
              scrubPositionMs = newVal
            },
            onScrubFinished = {
              seekToMs(scrubPositionMs.toLong())
              isScrubbing = false
            },
            onRewind5s = { seekToMs((positionMs - 5_000L).coerceAtLeast(0L)) },
            onForward5s = { seekToMs((positionMs + 5_000L).coerceAtMost(durationMs.toLong())) },
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onCycleSpeed = onCycleSpeed,
          )
        }
      }
    }
  }

  if (showOnlineCoverSheet) {
    val initialQuery = listOfNotNull(parsedQuery.artist, parsedQuery.title).joinToString(" ")
    OnlineCoverSearchSheet(
      initialQuery = initialQuery,
      initialTitle = parsedQuery.title,
      initialArtist = parsedQuery.artist,
      initialAlbum = parsedQuery.album,
      accentColor = accentColor,
      onSearch = onSearchOnlineCovers,
      onApplyCandidate = { candidate, saveToFolder ->
        onApplyOnlineCover(item, candidate, saveToFolder)
          .onSuccess { msg ->
            lrcStatusBanner = msg
            showOnlineCoverSheet = false
          }
          .onFailure { err ->
            lrcStatusBanner = err.message ?: "No se pudo aplicar la portada"
          }
      },
      onDismiss = { showOnlineCoverSheet = false },
    )
  }

  if (showOnlineLyricsSheet) {
    OnlineLyricsSearchSheet(
      initialTitle = parsedQuery.title,
      initialArtist = parsedQuery.artist,
      album = parsedQuery.album,
      durationSec = (durationMs / 1000).takeIf { it > 0 },
      accentColor = accentColor,
      onSearch = onSearchOnlineLyrics,
      onApplyCandidate = { candidate, saveLrcFile ->
        val text = candidate.bestText
        val parsed = LrcSyncEngine.createFromInputText(text, metadata, fallbackTitle)
        lrcDoc = parsed
        rawLrcText = if (LrcParser.looksLikeLrc(text)) text else LrcParser.serialize(parsed)
        lrcSourceLabel = "LRCLIB (${candidate.artistName})"
        onCacheOnlineLyrics(item, rawLrcText, candidate.hasSynced, "LRCLIB")
        if (saveLrcFile) {
          onSaveLrc(item, rawLrcText)
            .onSuccess { savedName ->
              savedLrcSnapshot = rawLrcText
              lrcSourceLabel = savedName
              lrcStatusBanner = "Letra guardada: $savedName"
            }
            .onFailure { err ->
              lrcStatusBanner = err.message ?: "Error al guardar .lrc"
            }
        } else {
          lrcStatusBanner = if (candidate.hasSynced) {
            "Letra sincronizada cargada (${parsed.syncedCount} líneas)"
          } else {
            "Letra cargada (${parsed.lyricLineCount} líneas)"
          }
        }
        showOnlineLyricsSheet = false
      },
      onDismiss = { showOnlineLyricsSheet = false },
    )
  }

  if (showQueueLibrarySheet) {
    AudioQueueAndLibrarySheet(
      currentItem = item,
      queue = effectiveQueue,
      playlists = playlists,
      history = playbackHistory,
      accentColor = accentColor,
      observePlaylistTracks = observePlaylistTracks,
      onSelectQueueIndex = onSkipToQueueIndex,
      onCreatePlaylist = onCreatePlaylist,
      onDeletePlaylist = onDeletePlaylist,
      onAddTrackToPlaylist = onAddTrackToPlaylist,
      onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
      onPlayPlaylist = onPlayPlaylist,
      onPlayHistoryEntry = onPlayHistoryEntry,
      onClearHistory = onClearHistory,
      onDismiss = { showQueueLibrarySheet = false },
    )
  }
}

@Composable
private fun CompactAudioMiniTransport(
  positionMs: Int,
  durationMs: Int,
  isPlaying: Boolean,
  playbackSpeed: Float,
  accentColor: Color,
  hasQueue: Boolean,
  onScrub: (Float) -> Unit,
  onScrubFinished: () -> Unit,
  onRewind5s: () -> Unit,
  onForward5s: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onCycleSpeed: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
    tonalElevation = 3.dp,
    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    modifier = Modifier
      .widthIn(max = 640.dp)
      .fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = formatAudioTime(positionMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
          value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
          onValueChange = onScrub,
          onValueChangeFinished = onScrubFinished,
          valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
          colors = SliderDefaults.colors(
            thumbColor = accentColor,
            activeTrackColor = accentColor,
            inactiveTrackColor = accentColor.copy(alpha = 0.22f),
          ),
          modifier = Modifier.weight(1f),
        )
        Text(
          text = formatAudioTime(durationMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          Surface(
            onClick = onCycleSpeed,
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Text(
              text = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        } else {
          Spacer(modifier = Modifier.width(36.dp))
        }

        IconButton(onClick = onPrevious) {
          Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior")
        }
        IconButton(onClick = onRewind5s) {
          Icon(Icons.Rounded.Replay10, contentDescription = "Retroceder 5 segundos")
        }
        FilledIconButton(
          onClick = onTogglePlayPause,
          colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = accentColor,
            contentColor = Color.White,
          ),
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pausar" else "Reproducir",
          )
        }
        IconButton(onClick = onForward5s) {
          Icon(Icons.Rounded.Forward10, contentDescription = "Adelantar 5 segundos")
        }
        IconButton(onClick = onNext, enabled = hasQueue) {
          Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente")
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
