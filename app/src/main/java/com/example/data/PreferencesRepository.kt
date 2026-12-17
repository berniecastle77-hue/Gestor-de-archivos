package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gestor_archivos_prefs")

data class SavedPlaybackSession(
  val queuePaths: List<String>,
  val currentIndex: Int,
  val positionMs: Long,
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val FAVORITES = stringSetPreferencesKey("favorites_paths")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_files")
    val LINKED_SAF_URIS = stringSetPreferencesKey("linked_saf_uris")
    val TRASH_ORIGINALS = stringSetPreferencesKey("trash_originals_map")

    val AUTO_FETCH_COVER = booleanPreferencesKey("player_auto_fetch_cover")
    val AUTO_FETCH_LYRICS = booleanPreferencesKey("player_auto_fetch_lyrics")
    val PLAYER_SPEED = floatPreferencesKey("player_playback_speed")
    val PLAYER_REPEAT = intPreferencesKey("player_repeat_mode")
    val PLAYER_SHUFFLE = booleanPreferencesKey("player_shuffle_enabled")
    val LAST_QUEUE_PATHS = stringPreferencesKey("player_last_queue_paths")
    val LAST_QUEUE_INDEX = intPreferencesKey("player_last_queue_index")
    val LAST_POSITION_MS = longPreferencesKey("player_last_position_ms")
  }

  val favoritesFlow: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[Keys.FAVORITES] ?: emptySet() }

  val themeModeFlow: Flow<ThemeMode> =
    context.dataStore.data.map { prefs ->
      val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
      runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

  val showHiddenFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.SHOW_HIDDEN] ?: false }

  val linkedSafUrisFlow: Flow<Set<String>> =
    context.dataStore.data.map { prefs -> prefs[Keys.LINKED_SAF_URIS] ?: emptySet() }

  val autoFetchCoverArtFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.AUTO_FETCH_COVER] ?: true }

  val autoFetchLyricsFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.AUTO_FETCH_LYRICS] ?: true }

  val playerSpeedFlow: Flow<Float> =
    context.dataStore.data.map { prefs -> prefs[Keys.PLAYER_SPEED] ?: 1.0f }

  val playerRepeatModeFlow: Flow<Int> =
    context.dataStore.data.map { prefs -> prefs[Keys.PLAYER_REPEAT] ?: 1 }

  val playerShuffleFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.PLAYER_SHUFFLE] ?: false }

  suspend fun setAutoFetchCoverArt(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.AUTO_FETCH_COVER] = enabled }
  }

  suspend fun setAutoFetchLyrics(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.AUTO_FETCH_LYRICS] = enabled }
  }

  suspend fun setPlayerSpeed(speed: Float) {
    context.dataStore.edit { prefs -> prefs[Keys.PLAYER_SPEED] = speed }
  }

  suspend fun setPlayerRepeatMode(modeOrdinal: Int) {
    context.dataStore.edit { prefs -> prefs[Keys.PLAYER_REPEAT] = modeOrdinal }
  }

  suspend fun setPlayerShuffle(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.PLAYER_SHUFFLE] = enabled }
  }

  suspend fun savePlaybackSession(queuePaths: List<String>, currentIndex: Int, positionMs: Long) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LAST_QUEUE_PATHS] = queuePaths.joinToString("\n")
      prefs[Keys.LAST_QUEUE_INDEX] = currentIndex
      prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
    }
  }

  suspend fun getSavedPlaybackSession(): SavedPlaybackSession {
    val prefs = context.dataStore.data.first()
    val rawPaths = prefs[Keys.LAST_QUEUE_PATHS].orEmpty()
    val list = if (rawPaths.isBlank()) emptyList() else rawPaths.split('\n').filter { it.isNotBlank() }
    return SavedPlaybackSession(
      queuePaths = list,
      currentIndex = prefs[Keys.LAST_QUEUE_INDEX] ?: 0,
      positionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
    )
  }

  suspend fun toggleFavorite(path: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.FAVORITES] ?: emptySet()
      prefs[Keys.FAVORITES] = if (path in current) current - path else current + path
    }
  }

  suspend fun updateFavoritePath(oldPath: String, newPath: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.FAVORITES] ?: emptySet()
      if (oldPath in current) {
        prefs[Keys.FAVORITES] = (current - oldPath) + newPath
      }
    }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setShowHidden(show: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.SHOW_HIDDEN] = show }
  }

  suspend fun addLinkedSafUri(entry: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.LINKED_SAF_URIS] ?: emptySet()
      prefs[Keys.LINKED_SAF_URIS] = current + entry
    }
  }

  suspend fun removeLinkedSafUri(entry: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.LINKED_SAF_URIS] ?: emptySet()
      prefs[Keys.LINKED_SAF_URIS] = current - entry
    }
  }

  suspend fun recordTrashOriginal(trashName: String, originalPath: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.TRASH_ORIGINALS] ?: emptySet()
      val filtered = current.filterNot { it.startsWith("$trashName|") }.toSet()
      prefs[Keys.TRASH_ORIGINALS] = filtered + "$trashName|$originalPath"
    }
  }

  suspend fun getTrashOriginalsMap(): Map<String, String> {
    val entries = context.dataStore.data.first()[Keys.TRASH_ORIGINALS] ?: emptySet()
    return entries.mapNotNull { entry ->
      val sep = entry.indexOf('|')
      if (sep > 0) entry.substring(0, sep) to entry.substring(sep + 1) else null
    }.toMap()
  }

  suspend fun removeTrashOriginal(trashName: String) {
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.TRASH_ORIGINALS] ?: emptySet()
      prefs[Keys.TRASH_ORIGINALS] = current.filterNot { it.startsWith("$trashName|") }.toSet()
    }
  }

  suspend fun clearTrashOriginals() {
    context.dataStore.edit { prefs -> prefs[Keys.TRASH_ORIGINALS] = emptySet() }
  }
}
