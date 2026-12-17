package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AudioLibraryRepository(
  private val context: Context,
  private val db: AudioLibraryDatabase = AudioLibraryDatabase.getInstance(context),
) {
  private val playlistDao = db.playlistDao()
  private val historyDao = db.playbackHistoryDao()
  private val cacheDao = db.trackOnlineCacheDao()

  private val coverCacheDir: File = File(context.cacheDir, "online_cover_cache")

  val playlistsFlow: Flow<List<PlaylistWithCount>> = playlistDao.getPlaylistsWithCount()
  val recentHistoryFlow: Flow<List<PlaybackHistoryEntity>> = historyDao.getRecentHistory(50)

  fun tracksForPlaylistFlow(playlistId: Long): Flow<List<PlaylistTrackEntity>> =
    playlistDao.getTracksForPlaylist(playlistId)

  suspend fun createPlaylist(name: String, initialTracks: List<FileItem> = emptyList()): Result<Long> =
    runCatching {
      val clean = name.trim()
      require(clean.isNotEmpty()) { "El nombre de la lista no puede estar vacío" }
      val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = clean))
      if (initialTracks.isNotEmpty()) {
        addTracksToPlaylist(playlistId, initialTracks)
      }
      playlistId
    }

  suspend fun deletePlaylist(playlistId: Long) {
    playlistDao.deletePlaylistById(playlistId)
  }

  suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<FileItem>) {
    var order = playlistDao.getMaxSortOrder(playlistId) + 1
    val toInsert = mutableListOf<PlaylistTrackEntity>()
    for (item in tracks) {
      val canonicalPath = item.shizukuOriginalPath ?: item.path
      if (playlistDao.countTrackInPlaylist(playlistId, canonicalPath) == 0) {
        toInsert.add(
          PlaylistTrackEntity(
            playlistId = playlistId,
            trackPath = canonicalPath,
            trackName = item.name,
            title = item.name.substringBeforeLast('.').ifBlank { item.name },
            artist = null,
            sizeBytes = item.sizeBytes,
            lastModified = item.lastModified,
            isSafUri = item.isSafUri,
            safTreeUri = item.safTreeUri,
            safDocumentId = item.safDocumentId,
            isShizukuPath = item.isShizukuPath || item.shizukuOriginalPath != null,
            sortOrder = order++,
          )
        )
      }
    }
    if (toInsert.isNotEmpty()) {
      playlistDao.insertTracks(toInsert)
    }
  }

  suspend fun removeTrackFromPlaylist(entryId: Long) {
    playlistDao.deleteTrackEntryById(entryId)
  }

  suspend fun getPlaylistTracksOnce(playlistId: Long): List<FileItem> =
    playlistDao.getTracksForPlaylistOnce(playlistId).map { it.toFileItem() }

  suspend fun recordTrackStarted(
    item: FileItem,
    metadata: AudioTrackMetadata?,
    durationMs: Long,
  ) {
    val path = item.shizukuOriginalPath ?: item.path
    val existing = historyDao.getByPath(path)
    val title = metadata?.title?.takeIf { it.isNotBlank() }
      ?: item.name.substringBeforeLast('.').ifBlank { item.name }
    historyDao.upsertHistory(
      PlaybackHistoryEntity(
        trackPath = path,
        trackName = item.name,
        title = title,
        artist = metadata?.artist ?: existing?.artist,
        album = metadata?.album ?: existing?.album,
        sizeBytes = item.sizeBytes,
        lastModified = item.lastModified,
        lastPositionMs = 0L,
        durationMs = durationMs.coerceAtLeast(existing?.durationMs ?: 0L),
        playCount = (existing?.playCount ?: 0) + 1,
        lastPlayedAt = System.currentTimeMillis(),
        isSafUri = item.isSafUri,
        safTreeUri = item.safTreeUri,
        safDocumentId = item.safDocumentId,
        isShizukuPath = item.isShizukuPath || item.shizukuOriginalPath != null,
      )
    )
  }

  suspend fun updateHistoryPosition(
    item: FileItem,
    positionMs: Long,
    durationMs: Long,
  ) {
    val path = item.shizukuOriginalPath ?: item.path
    if (historyDao.getByPath(path) != null) {
      historyDao.updatePosition(path, positionMs.coerceAtLeast(0L), durationMs.coerceAtLeast(0L), System.currentTimeMillis())
    }
  }

  suspend fun clearHistory() {
    historyDao.clearAll()
  }

  fun trackCacheKey(item: FileItem): String {
    val canonical = item.shizukuOriginalPath ?: item.path
    return "$canonical:${item.sizeBytes}"
  }

  suspend fun getCachedCoverBitmap(item: FileItem): Bitmap? = withContext(Dispatchers.IO) {
    val entry = cacheDao.getByKey(trackCacheKey(item)) ?: return@withContext null
    val path = entry.coverLocalPath ?: return@withContext null
    val file = File(path)
    if (!file.exists()) return@withContext null
    runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
  }

  suspend fun getCachedEntry(item: FileItem): TrackOnlineCacheEntity? =
    cacheDao.getByKey(trackCacheKey(item))

  suspend fun saveCachedCover(
    item: FileItem,
    imageBytes: ByteArray,
    sourceUrl: String?,
    sourceName: String,
  ): File = withContext(Dispatchers.IO) {
    coverCacheDir.mkdirs()
    val key = trackCacheKey(item)
    val safeHash = key.hashCode().toUInt().toString(16)
    val outFile = File(coverCacheDir, "cover_$safeHash.jpg")
    outFile.writeBytes(imageBytes)
    val prev = cacheDao.getByKey(key)
    cacheDao.upsert(
      (prev ?: TrackOnlineCacheEntity(trackKey = key)).copy(
        coverLocalPath = outFile.absolutePath,
        coverUrl = sourceUrl,
        coverSource = sourceName,
        updatedAt = System.currentTimeMillis(),
      )
    )
    outFile
  }

  suspend fun saveCachedLyrics(
    item: FileItem,
    lyricsText: String,
    isSynced: Boolean,
    sourceName: String,
  ) {
    val key = trackCacheKey(item)
    val prev = cacheDao.getByKey(key)
    cacheDao.upsert(
      (prev ?: TrackOnlineCacheEntity(trackKey = key)).copy(
        cachedLyrics = lyricsText,
        lyricsSynced = isSynced,
        lyricsSource = sourceName,
        updatedAt = System.currentTimeMillis(),
      )
    )
  }

  fun PlaylistTrackEntity.toFileItem(): FileItem =
    FileItem(
      id = trackPath,
      name = trackName,
      path = trackPath,
      parentPath = File(trackPath).parentFile?.absolutePath ?: "",
      isDirectory = false,
      sizeBytes = sizeBytes,
      lastModified = lastModified,
      fileType = FileType.AUDIO,
      isSafUri = isSafUri,
      safTreeUri = safTreeUri,
      safDocumentId = safDocumentId,
      isShizukuPath = isShizukuPath,
    )

  fun PlaybackHistoryEntity.toFileItem(): FileItem =
    FileItem(
      id = trackPath,
      name = trackName,
      path = trackPath,
      parentPath = File(trackPath).parentFile?.absolutePath ?: "",
      isDirectory = false,
      sizeBytes = sizeBytes,
      lastModified = lastModified,
      fileType = FileType.AUDIO,
      isSafUri = isSafUri,
      safTreeUri = safTreeUri,
      safDocumentId = safDocumentId,
      isShizukuPath = isShizukuPath,
    )
}
