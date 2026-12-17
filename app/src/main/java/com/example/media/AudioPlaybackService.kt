package com.example.media

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.data.PreferencesRepository
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {

  companion object {
    const val ACTION_OPEN_AUDIO_PLAYER = "com.example.action.OPEN_AUDIO_PLAYER"
    const val EXTRA_OPEN_AUDIO_PLAYER = "com.example.extra.OPEN_AUDIO_PLAYER"
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var mediaSession: MediaSession? = null

  override fun onCreate() {
    super.onCreate()
    val audioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
      .build()

    val player = ExoPlayer.Builder(this)
      .setAudioAttributes(audioAttributes, true)
      .setHandleAudioBecomingNoisy(true)
      .setWakeMode(C.WAKE_MODE_LOCAL)
      .build()

    val launchIntent = Intent(this, MainActivity::class.java).apply {
      action = ACTION_OPEN_AUDIO_PLAYER
      putExtra(EXTRA_OPEN_AUDIO_PLAYER, true)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val sessionActivityPendingIntent = PendingIntent.getActivity(
      this,
      9001,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val callback = object : MediaSession.Callback {
      override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
      ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val future = SimpleResumptionFuture<MediaSession.MediaItemsWithStartPosition>()
        serviceScope.launch {
          val result = runCatching {
            val prefs = PreferencesRepository(applicationContext)
            val saved = prefs.getSavedPlaybackSession()
            val items = saved.queuePaths.mapNotNull { rawPath ->
              val uri = if (rawPath.startsWith("content://")) {
                Uri.parse(rawPath)
              } else {
                val f = File(rawPath)
                if (f.exists() && f.canRead()) Uri.fromFile(f) else return@mapNotNull null
              }
              val fileName = File(rawPath).name.ifBlank { "Audio" }
              MediaItem.Builder()
                .setMediaId(rawPath)
                .setUri(uri)
                .setMediaMetadata(
                  MediaMetadata.Builder()
                    .setTitle(fileName.substringBeforeLast('.').ifBlank { fileName })
                    .build()
                )
                .build()
            }
            val safeIdx = saved.currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            MediaSession.MediaItemsWithStartPosition(items, safeIdx, saved.positionMs)
          }.getOrElse {
            MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
          }
          future.complete(result)
        }
        return future
      }
    }

    mediaSession = MediaSession.Builder(this, player)
      .setSessionActivity(sessionActivityPendingIntent)
      .setCallback(callback)
      .build()
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onTaskRemoved(rootIntent: Intent?) {
    val player = mediaSession?.player
    if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
      stopSelf()
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    mediaSession?.run {
      player.release()
      release()
    }
    mediaSession = null
    super.onDestroy()
  }
}

private class SimpleResumptionFuture<T> : ListenableFuture<T> {
  private val listeners = CopyOnWriteArrayList<Pair<Runnable, Executor>>()
  private val lock = Any()
  @Volatile private var done = false
  @Volatile private var value: T? = null

  fun complete(result: T) {
    synchronized(lock) {
      if (done) return
      value = result
      done = true
      (lock as Object).notifyAll()
    }
    listeners.forEach { (runnable, executor) ->
      runCatching { executor.execute(runnable) }
    }
    listeners.clear()
  }

  override fun addListener(listener: Runnable, executor: Executor) {
    if (done) {
      runCatching { executor.execute(listener) }
    } else {
      listeners.add(listener to executor)
      if (done) {
        listeners.remove(listener to executor)
        runCatching { executor.execute(listener) }
      }
    }
  }

  override fun cancel(mayInterruptIfRunning: Boolean): Boolean = false
  override fun isCancelled(): Boolean = false
  override fun isDone(): Boolean = done

  override fun get(): T {
    synchronized(lock) {
      while (!done) {
        (lock as Object).wait()
      }
      @Suppress("UNCHECKED_CAST")
      return value as T
    }
  }

  override fun get(timeout: Long, unit: TimeUnit): T {
    val deadline = System.currentTimeMillis() + unit.toMillis(timeout)
    synchronized(lock) {
      while (!done) {
        val rem = deadline - System.currentTimeMillis()
        if (rem <= 0) throw java.util.concurrent.TimeoutException()
        (lock as Object).wait(rem)
      }
      @Suppress("UNCHECKED_CAST")
      return value as T
    }
  }
}
