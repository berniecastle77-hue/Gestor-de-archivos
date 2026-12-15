package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gestor_archivos_prefs")

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val FAVORITES = stringSetPreferencesKey("favorites_paths")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_files")
    val LINKED_SAF_URIS = stringSetPreferencesKey("linked_saf_uris")
    val TRASH_ORIGINALS = stringSetPreferencesKey("trash_originals_map")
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
