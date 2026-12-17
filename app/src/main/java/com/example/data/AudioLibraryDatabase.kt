package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "playlist_tracks",
  foreignKeys = [
    ForeignKey(
      entity = PlaylistEntity::class,
      parentColumns = ["id"],
      childColumns = ["playlistId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("playlistId")],
)
data class PlaylistTrackEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val playlistId: Long,
  val trackPath: String,
  val trackName: String,
  val title: String,
  val artist: String?,
  val sizeBytes: Long,
  val lastModified: Long,
  val isSafUri: Boolean = false,
  val safTreeUri: String? = null,
  val safDocumentId: String? = null,
  val isShizukuPath: Boolean = false,
  val sortOrder: Int = 0,
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
  @PrimaryKey val trackPath: String,
  val trackName: String,
  val title: String,
  val artist: String?,
  val album: String?,
  val sizeBytes: Long,
  val lastModified: Long,
  val lastPositionMs: Long,
  val durationMs: Long,
  val playCount: Int = 1,
  val lastPlayedAt: Long = System.currentTimeMillis(),
  val isSafUri: Boolean = false,
  val safTreeUri: String? = null,
  val safDocumentId: String? = null,
  val isShizukuPath: Boolean = false,
)

@Entity(tableName = "track_online_cache")
data class TrackOnlineCacheEntity(
  @PrimaryKey val trackKey: String,
  val coverLocalPath: String? = null,
  val coverUrl: String? = null,
  val coverSource: String? = null,
  val cachedLyrics: String? = null,
  val lyricsSynced: Boolean = false,
  val lyricsSource: String? = null,
  val updatedAt: Long = System.currentTimeMillis(),
)

data class PlaylistWithCount(
  val id: Long,
  val name: String,
  val createdAt: Long,
  val trackCount: Int,
)

@Dao
interface PlaylistDao {
  @Query(
    """
    SELECT p.id, p.name, p.createdAt, COUNT(t.id) AS trackCount
    FROM playlists p
    LEFT JOIN playlist_tracks t ON p.id = t.playlistId
    GROUP BY p.id
    ORDER BY p.createdAt DESC
    """
  )
  fun getPlaylistsWithCount(): Flow<List<PlaylistWithCount>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylist(playlist: PlaylistEntity): Long

  @Query("DELETE FROM playlists WHERE id = :playlistId")
  suspend fun deletePlaylistById(playlistId: Long)

  @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAt ASC")
  fun getTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

  @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAt ASC")
  suspend fun getTracksForPlaylistOnce(playlistId: Long): List<PlaylistTrackEntity>

  @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
  suspend fun getMaxSortOrder(playlistId: Long): Int

  @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId AND trackPath = :trackPath")
  suspend fun countTrackInPlaylist(playlistId: Long, trackPath: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTracks(tracks: List<PlaylistTrackEntity>)

  @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
  suspend fun deleteTrackEntryById(entryId: Long)
}

@Dao
interface PlaybackHistoryDao {
  @Query("SELECT * FROM playback_history ORDER BY lastPlayedAt DESC LIMIT :limit")
  fun getRecentHistory(limit: Int = 50): Flow<List<PlaybackHistoryEntity>>

  @Query("SELECT * FROM playback_history WHERE trackPath = :trackPath LIMIT 1")
  suspend fun getByPath(trackPath: String): PlaybackHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(entry: PlaybackHistoryEntity)

  @Query("UPDATE playback_history SET lastPositionMs = :positionMs, durationMs = :durationMs, lastPlayedAt = :playedAt WHERE trackPath = :trackPath")
  suspend fun updatePosition(trackPath: String, positionMs: Long, durationMs: Long, playedAt: Long)

  @Query("DELETE FROM playback_history")
  suspend fun clearAll()
}

@Dao
interface TrackOnlineCacheDao {
  @Query("SELECT * FROM track_online_cache WHERE trackKey = :trackKey LIMIT 1")
  suspend fun getByKey(trackKey: String): TrackOnlineCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: TrackOnlineCacheEntity)

  @Query("DELETE FROM track_online_cache WHERE trackKey = :trackKey")
  suspend fun deleteByKey(trackKey: String)
}

@Database(
  entities = [
    PlaylistEntity::class,
    PlaylistTrackEntity::class,
    PlaybackHistoryEntity::class,
    TrackOnlineCacheEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class AudioLibraryDatabase : RoomDatabase() {
  abstract fun playlistDao(): PlaylistDao
  abstract fun playbackHistoryDao(): PlaybackHistoryDao
  abstract fun trackOnlineCacheDao(): TrackOnlineCacheDao

  companion object {
    @Volatile
    private var instance: AudioLibraryDatabase? = null

    fun getInstance(context: Context): AudioLibraryDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          AudioLibraryDatabase::class.java,
          "audio_library.db",
        ).build().also { instance = it }
      }
  }
}
