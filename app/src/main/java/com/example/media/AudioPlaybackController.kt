package com.example.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.AudioLibraryRepository
import com.example.data.AudioMetadataHelper
import com.example.data.AudioTrackMetadata
import com.example.data.FileItem
import com.example.data.PreferencesRepository
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AudioRepeatMode(val label: String) {
  OFF("No repetir"),
  ALL("Repetir todo"),
  ONE("Repetir una"),
}

data class AudioPlaybackUiState(
  val currentItem: FileItem? = null,
  val queue: List<FileItem> = emptyList(),
  val currentIndex: Int = 0,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val shuffleEnabled: Boolean = false,
  val repeatMode: AudioRepeatMode = AudioRepeatMode.ALL,
  val currentMetadata: AudioTrackMetadata? = null,
  val activeCoverBitmap: Bitmap? = null,
  val errorMessage: String? = null,
)

@OptIn(UnstableApi::class)
class AudioPlaybackController(
  private val context: Context,
  private val scope: CoroutineScope,
  private val prefs: PreferencesRepository,
  private val libraryRepo: AudioLibraryRepository,
) {

  private val _uiState = MutableStateFlow(AudioPlaybackUiState())
  val uiState: StateFlow<AudioPlaybackUiState> = _uiState.asStateFlow()

  private var mediaController: MediaController? = null
  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var pendingControllerDeferred: CompletableDeferred<MediaController?>? = null

  private var itemMap: Map<String, FileItem> = emptyMap()
  private var metadataJob: Job? = null
  private var progressPollJob: Job? = null
  private var lastHistorySaveMs: Long = 0L
  private var lastRecordedMediaId: String? = null

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _uiState.update { it.copy(isPlaying = isPlaying) }
      if (isPlaying) {
        startProgressPolling()
      } else {
        stopProgressPolling()
        syncSnapshotFromPlayer()
        persistCurrentPositionNow()
      }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      val ctrl = mediaController ?: return
      val dur = ctrl.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
      _uiState.update {
        it.copy(
          durationMs = dur,
          positionMs = ctrl.currentPosition.coerceAtLeast(0L),
          isPlaying = ctrl.isPlaying,
        )
      }
      if (ctrl.isPlaying) {
        startProgressPolling()
      }
      if (playbackState == Player.STATE_READY && dur > 0L) {
        val current = _uiState.value.currentItem
        if (current != null && lastRecordedMediaId != current.id) {
          lastRecordedMediaId = current.id
          scope.launch {
            libraryRepo.recordTrackStarted(current, _uiState.value.currentMetadata, dur)
          }
        }
      }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
      val id = mediaItem?.mediaId ?: return
      val item = itemMap[id] ?: return
      val ctrl = mediaController
      val idx = _uiState.value.queue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
      lastRecordedMediaId = null
      _uiState.update {
        it.copy(
          currentItem = item,
          currentIndex = idx,
          positionMs = ctrl?.currentPosition?.coerceAtLeast(0L) ?: 0L,
          durationMs = ctrl?.duration?.takeIf { d -> d > 0L } ?: 0L,
          errorMessage = null,
        )
      }
      loadMetadataAndRecordHistory(item)
      persistSessionSnapshot()
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
      val mapped = repeatMode.toAppRepeatMode()
      _uiState.update { it.copy(repeatMode = mapped) }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
      _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
      _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
    }

    override fun onPlayerError(error: PlaybackException) {
      _uiState.update {
        it.copy(
          isPlaying = false,
          errorMessage = "No se pudo reproducir este formato de audio",
        )
      }
    }
  }

  init {
    scope.launch {
      val savedSpeed = prefs.playerSpeedFlow.first()
      val savedRepeat = prefs.playerRepeatModeFlow.first()
      val savedShuffle = prefs.playerShuffleFlow.first()
      _uiState.update {
        it.copy(
          playbackSpeed = savedSpeed,
          repeatMode = AudioRepeatMode.entries.getOrElse(savedRepeat) { AudioRepeatMode.ALL },
          shuffleEnabled = savedShuffle,
        )
      }
    }
  }

  private suspend fun ensureController(): MediaController? {
    mediaController?.let { if (it.isConnected) return it }
    pendingControllerDeferred?.let { return it.await() }

    val deferred = CompletableDeferred<MediaController?>()
    pendingControllerDeferred = deferred
    withContext(Dispatchers.Main) {
      runCatching {
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
          {
            runCatching { future.get() }
              .onSuccess { controller ->
                mediaController = controller
                controller.addListener(playerListener)
                applySavedPrefsToController(controller)
                if (controller.isPlaying) {
                  startProgressPolling()
                }
                deferred.complete(controller)
              }
              .onFailure {
                deferred.complete(null)
              }
          },
          context.mainExecutor,
        )
      }.onFailure {
        deferred.complete(null)
      }
    }
    return deferred.await().also {
      if (pendingControllerDeferred === deferred) {
        pendingControllerDeferred = null
      }
    }
  }

  private fun applySavedPrefsToController(controller: MediaController) {
    val state = _uiState.value
    controller.repeatMode = state.repeatMode.toPlayerRepeatMode()
    controller.shuffleModeEnabled = state.shuffleEnabled
    if (state.playbackSpeed != 1.0f) {
      controller.setPlaybackSpeed(state.playbackSpeed)
    }
  }

  fun playTrack(
    item: FileItem,
    queue: List<FileItem>,
    startPositionMs: Long = 0L,
  ) {
    val effectiveQueue = if (queue.any { it.id == item.id }) queue else listOf(item)
    val startIndex = effectiveQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
    playQueue(effectiveQueue, startIndex, startPositionMs)
  }

  fun playQueue(
    queue: List<FileItem>,
    startIndex: Int = 0,
    startPositionMs: Long = 0L,
  ) {
    if (queue.isEmpty()) return
    val safeIndex = startIndex.coerceIn(0, queue.lastIndex)
    val targetItem = queue[safeIndex]
    itemMap = queue.associateBy { it.id }
    lastRecordedMediaId = null

    _uiState.update {
      it.copy(
        currentItem = targetItem,
        queue = queue,
        currentIndex = safeIndex,
        positionMs = startPositionMs.coerceAtLeast(0L),
        durationMs = 0L,
        isPlaying = true,
        errorMessage = null,
        currentMetadata = null,
        activeCoverBitmap = AudioMetadataHelper.getCachedThumbnail(targetItem),
      )
    }

    loadMetadataAndRecordHistory(targetItem)

    scope.launch {
      val mediaItems = queue.map { track -> buildMediaItem(track) }
      val controller = ensureController()
      if (controller != null) {
        withContext(Dispatchers.Main) {
          applySavedPrefsToController(controller)
          controller.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
          controller.prepare()
          controller.play()
        }
        persistSessionSnapshot()
      } else {
        _uiState.update {
          it.copy(
            isPlaying = false,
            errorMessage = "No se pudo conectar el servicio de reproducción",
          )
        }
      }
    }
  }

  fun updateQueue(newQueue: List<FileItem>) {
    val current = _uiState.value.currentItem ?: return
    val normalized = if (newQueue.any { it.id == current.id }) newQueue else listOf(current) + newQueue
    itemMap = normalized.associateBy { it.id }
    val newIdx = normalized.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
    _uiState.update { it.copy(queue = normalized, currentIndex = newIdx) }
  }

  fun togglePlayPause() {
    val controller = mediaController
    if (controller == null) {
      val item = _uiState.value.currentItem ?: return
      playTrack(item, _uiState.value.queue, _uiState.value.positionMs)
      return
    }
    if (controller.isPlaying) {
      controller.pause()
    } else {
      if (controller.playbackState == Player.STATE_ENDED) {
        controller.seekTo(0L)
      }
      controller.play()
    }
  }

  fun seekTo(positionMs: Long) {
    val dur = _uiState.value.durationMs.coerceAtLeast(1L)
    val clamped = positionMs.coerceIn(0L, dur)
    _uiState.update { it.copy(positionMs = clamped) }
    mediaController?.seekTo(clamped)
  }

  fun skipToNext() {
    val ctrl = mediaController
    if (ctrl != null && ctrl.hasNextMediaItem()) {
      ctrl.seekToNextMediaItem()
    } else {
      val q = _uiState.value.queue
      if (q.size > 1) {
        val nextIdx = (_uiState.value.currentIndex + 1) % q.size
        playQueue(q, nextIdx)
      }
    }
  }

  fun skipToPrevious() {
    val ctrl = mediaController
    val curPos = ctrl?.currentPosition ?: _uiState.value.positionMs
    if (curPos > 3000L || _uiState.value.queue.size <= 1) {
      seekTo(0L)
      return
    }
    if (ctrl != null && ctrl.hasPreviousMediaItem()) {
      ctrl.seekToPreviousMediaItem()
    } else {
      val q = _uiState.value.queue
      if (q.size > 1) {
        val prevIdx = (_uiState.value.currentIndex - 1 + q.size) % q.size
        playQueue(q, prevIdx)
      }
    }
  }

  fun skipToQueueIndex(index: Int) {
    val q = _uiState.value.queue
    if (index !in q.indices) return
    val ctrl = mediaController
    if (ctrl != null && index < ctrl.mediaItemCount) {
      ctrl.seekToDefaultPosition(index)
      ctrl.play()
    } else {
      playQueue(q, index)
    }
  }

  fun cyclePlaybackSpeed() {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val current = _uiState.value.playbackSpeed
    val next = speeds[(speeds.indexOf(current) + 1) % speeds.size]
    _uiState.update { it.copy(playbackSpeed = next) }
    mediaController?.setPlaybackSpeed(next)
    scope.launch { prefs.setPlayerSpeed(next) }
  }

  fun toggleShuffle() {
    val next = !_uiState.value.shuffleEnabled
    _uiState.update { it.copy(shuffleEnabled = next) }
    mediaController?.shuffleModeEnabled = next
    scope.launch { prefs.setPlayerShuffle(next) }
  }

  fun cycleRepeatMode() {
    val next = when (_uiState.value.repeatMode) {
      AudioRepeatMode.OFF -> AudioRepeatMode.ALL
      AudioRepeatMode.ALL -> AudioRepeatMode.ONE
      AudioRepeatMode.ONE -> AudioRepeatMode.OFF
    }
    _uiState.update { it.copy(repeatMode = next) }
    mediaController?.repeatMode = next.toPlayerRepeatMode()
    scope.launch { prefs.setPlayerRepeatMode(next.ordinal) }
  }

  fun updateActiveCoverArt(item: FileItem, bitmap: Bitmap) {
    AudioMetadataHelper.overrideCachedThumbnail(item, bitmap)
    val current = _uiState.value.currentItem
    if (current != null && current.id == item.id) {
      _uiState.update { state ->
        state.copy(
          activeCoverBitmap = bitmap,
          currentMetadata = state.currentMetadata?.copy(coverArt = bitmap),
        )
      }
    }
  }

  fun stopAndDismiss() {
    stopProgressPolling()
    persistCurrentPositionNow()
    runCatching {
      mediaController?.stop()
      mediaController?.clearMediaItems()
    }
    _uiState.update {
      AudioPlaybackUiState(
        playbackSpeed = it.playbackSpeed,
        shuffleEnabled = it.shuffleEnabled,
        repeatMode = it.repeatMode,
      )
    }
  }

  fun release() {
    stopProgressPolling()
    metadataJob?.cancel()
    mediaController?.removeListener(playerListener)
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
    mediaController = null
  }

  private fun loadMetadataAndRecordHistory(item: FileItem) {
    metadataJob?.cancel()
    metadataJob = scope.launch {
      val meta = AudioMetadataHelper.loadFullAudioMetadata(context, item)
      val cachedCover = if (meta.coverArt == null) libraryRepo.getCachedCoverBitmap(item) else null
      val finalCover = meta.coverArt ?: cachedCover
      val mergedMeta = meta.copy(coverArt = finalCover)
      if (finalCover != null) {
        AudioMetadataHelper.overrideCachedThumbnail(item, finalCover)
      }
      if (_uiState.value.currentItem?.id == item.id) {
        val reportedDur = mediaController?.duration?.takeIf { it > 0L } ?: meta.durationMs
        _uiState.update {
          it.copy(
            currentMetadata = mergedMeta,
            activeCoverBitmap = finalCover,
            durationMs = if (reportedDur > 0L) reportedDur else it.durationMs,
          )
        }
        if (reportedDur > 0L && lastRecordedMediaId != item.id) {
          lastRecordedMediaId = item.id
          libraryRepo.recordTrackStarted(item, mergedMeta, reportedDur)
        }
      }
    }
  }

  private suspend fun buildMediaItem(item: FileItem): MediaItem = withContext(Dispatchers.IO) {
    val uri = if (item.isSafUri) Uri.parse(item.path) else Uri.fromFile(File(item.path))
    val meta = AudioMetadataHelper.loadFullAudioMetadata(context, item)
    val cover = meta.coverArt ?: libraryRepo.getCachedCoverBitmap(item)
    val artworkBytes = cover?.let { compressCoverBytes(it) }

    val metadataBuilder = MediaMetadata.Builder()
      .setTitle(meta.title)
      .setArtist(meta.artist)
      .setAlbumTitle(meta.album)
      .setExtras(Bundle().apply { putString("file_path", item.path) })

    if (artworkBytes != null && artworkBytes.isNotEmpty()) {
      metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
    }

    MediaItem.Builder()
      .setMediaId(item.id)
      .setUri(uri)
      .setMediaMetadata(metadataBuilder.build())
      .build()
  }

  private fun compressCoverBytes(bitmap: Bitmap): ByteArray? = runCatching {
    val maxDim = 512
    val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
      val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
      Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * ratio).toInt().coerceAtLeast(1),
        (bitmap.height * ratio).toInt().coerceAtLeast(1),
        true,
      )
    } else {
      bitmap
    }
    ByteArrayOutputStream().use { out ->
      scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
      if (scaled !== bitmap) scaled.recycle()
      out.toByteArray()
    }
  }.getOrNull()

  private fun startProgressPolling() {
    if (progressPollJob?.isActive == true) return
    progressPollJob = scope.launch {
      while (true) {
        syncSnapshotFromPlayer()
        val now = System.currentTimeMillis()
        if (now - lastHistorySaveMs >= 5000L) {
          lastHistorySaveMs = now
          persistCurrentPositionNow()
        }
        delay(80L)
      }
    }
  }

  private fun stopProgressPolling() {
    progressPollJob?.cancel()
    progressPollJob = null
  }

  private fun syncSnapshotFromPlayer() {
    val ctrl = mediaController ?: return
    val pos = ctrl.currentPosition.coerceAtLeast(0L)
    val dur = ctrl.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
    _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
  }

  private fun persistCurrentPositionNow() {
    val state = _uiState.value
    val current = state.currentItem ?: return
    scope.launch {
      libraryRepo.updateHistoryPosition(current, state.positionMs, state.durationMs)
      prefs.savePlaybackSession(
        queuePaths = state.queue.map { it.shizukuOriginalPath ?: it.path },
        currentIndex = state.currentIndex,
        positionMs = state.positionMs,
      )
    }
  }

  private fun persistSessionSnapshot() {
    val state = _uiState.value
    if (state.queue.isEmpty()) return
    scope.launch {
      prefs.savePlaybackSession(
        queuePaths = state.queue.map { it.shizukuOriginalPath ?: it.path },
        currentIndex = state.currentIndex,
        positionMs = state.positionMs,
      )
    }
  }

  private fun AudioRepeatMode.toPlayerRepeatMode(): Int = when (this) {
    AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
    AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
    AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
  }

  private fun Int.toAppRepeatMode(): AudioRepeatMode = when (this) {
    Player.REPEAT_MODE_ONE -> AudioRepeatMode.ONE
    Player.REPEAT_MODE_ALL -> AudioRepeatMode.ALL
    else -> AudioRepeatMode.OFF
  }
}
