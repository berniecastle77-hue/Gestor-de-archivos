package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.OnlineCoverCandidate
import com.example.data.OnlineLyricsCandidate
import com.example.data.PlaybackHistoryEntity
import com.example.data.PlaylistTrackEntity
import com.example.data.PlaylistWithCount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineCoverSearchSheet(
  initialQuery: String,
  initialTitle: String,
  initialArtist: String?,
  initialAlbum: String?,
  accentColor: Color,
  onSearch: suspend (title: String?, artist: String?, album: String?, freeQuery: String?) -> Result<List<OnlineCoverCandidate>>,
  onApplyCandidate: suspend (candidate: OnlineCoverCandidate, saveToFolder: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var query by remember(initialQuery) { mutableStateOf(initialQuery) }
  var isLoading by remember { mutableStateOf(false) }
  var isApplying by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var results by remember { mutableStateOf<List<OnlineCoverCandidate>>(emptyList()) }
  var selectedCandidate by remember { mutableStateOf<OnlineCoverCandidate?>(null) }

  fun runSearch(customQuery: String? = null) {
    scope.launch {
      isLoading = true
      errorText = null
      selectedCandidate = null
      val q = (customQuery ?: query).trim()
      val res = if (q == initialQuery.trim() && !initialArtist.isNullOrBlank()) {
        onSearch(initialTitle, initialArtist, initialAlbum, null)
      } else {
        onSearch(null, null, null, q)
      }
      res.onSuccess { list ->
        results = list
        if (list.isEmpty()) {
          errorText = "No se encontraron portadas para \"$q\". Prueba con otro término."
        }
      }.onFailure { err ->
        errorText = err.message ?: "Error al buscar carátulas en línea"
      }
      isLoading = false
    }
  }

  LaunchedEffect(initialQuery) {
    if (initialQuery.isNotBlank()) {
      runSearch(initialQuery)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Buscar portada en línea",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("Canción, artista o álbum") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = { runSearch() },
          enabled = !isLoading && query.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = accentColor),
          modifier = Modifier.testTag("online_cover_search_button"),
        ) {
          Icon(Icons.Rounded.Search, contentDescription = "Buscar")
        }
      }

      if (isLoading) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = accentColor)
        }
      } else if (errorText != null) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = errorText ?: "",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(2),
          modifier = Modifier
            .fillMaxWidth()
            .height(320.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
        ) {
          items(results, key = { it.id }) { candidate ->
            val isSelected = selectedCandidate?.id == candidate.id
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = if (isSelected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { selectedCandidate = candidate },
            ) {
              Column {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                  AsyncImage(
                    model = ImageRequest.Builder(context)
                      .data(candidate.thumbUrl)
                      .crossfade(true)
                      .build(),
                    contentDescription = candidate.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                  Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(6.dp),
                  ) {
                    Text(
                      text = "${candidate.source} · ${candidate.resolutionLabel}",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = "Seleccionado",
                      tint = accentColor,
                      modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(24.dp),
                    )
                  }
                }
                Column(modifier = Modifier.padding(8.dp)) {
                  Text(
                    text = candidate.album ?: candidate.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = candidate.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      selectedCandidate?.let { picked ->
        Surface(
          color = accentColor.copy(alpha = 0.1f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Seleccionado: ${picked.title} — ${picked.artist}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  scope.launch {
                    isApplying = true
                    onApplyCandidate(picked, false)
                    isApplying = false
                  }
                },
                enabled = !isApplying,
                modifier = Modifier.weight(1f),
              ) {
                Text("Aplicar", maxLines = 1)
              }
              Button(
                onClick = {
                  scope.launch {
                    isApplying = true
                    onApplyCandidate(picked, true)
                    isApplying = false
                  }
                },
                enabled = !isApplying,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.weight(1.3f),
              ) {
                if (isApplying) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                  Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Guardar cover.jpg", maxLines = 1)
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineLyricsSearchSheet(
  initialTitle: String,
  initialArtist: String?,
  album: String?,
  durationSec: Int?,
  accentColor: Color,
  onSearch: suspend (title: String?, artist: String?, album: String?, durationSec: Int?, freeQuery: String?) -> Result<List<OnlineLyricsCandidate>>,
  onApplyCandidate: suspend (candidate: OnlineLyricsCandidate, saveLrcFile: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()

  var titleInput by remember(initialTitle) { mutableStateOf(initialTitle) }
  var artistInput by remember(initialArtist) { mutableStateOf(initialArtist.orEmpty()) }
  var isLoading by remember { mutableStateOf(false) }
  var isApplying by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var results by remember { mutableStateOf<List<OnlineLyricsCandidate>>(emptyList()) }
  var selectedCandidate by remember { mutableStateOf<OnlineLyricsCandidate?>(null) }

  fun runSearch() {
    scope.launch {
      isLoading = true
      errorText = null
      selectedCandidate = null
      onSearch(
        titleInput.trim().takeIf { it.isNotBlank() },
        artistInput.trim().takeIf { it.isNotBlank() },
        album,
        durationSec,
        null,
      ).onSuccess { list ->
        results = list
        if (list.isEmpty()) {
          errorText = "No se encontraron letras en LRCLIB. Prueba simplificando el título o artista."
        }
      }.onFailure { err ->
        errorText = err.message ?: "Error al consultar LRCLIB"
      }
      isLoading = false
    }
  }

  LaunchedEffect(initialTitle, initialArtist) {
    if (initialTitle.isNotBlank() || !initialArtist.isNullOrBlank()) {
      runSearch()
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Buscar letras en línea (LRCLIB)",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = titleInput,
          onValueChange = { titleInput = it },
          label = { Text("Título") },
          singleLine = true,
          modifier = Modifier.weight(1.1f),
        )
        OutlinedTextField(
          value = artistInput,
          onValueChange = { artistInput = it },
          label = { Text("Artista") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }
      Button(
        onClick = { runSearch() },
        enabled = !isLoading && (titleInput.isNotBlank() || artistInput.isNotBlank()),
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("online_lyrics_search_button"),
      ) {
        Icon(Icons.Rounded.Search, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text("Buscar en LRCLIB")
      }

      if (isLoading) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = accentColor)
        }
      } else if (errorText != null) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = errorText ?: "",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(290.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
        ) {
          items(results, key = { it.id }) { cand ->
            val isSelected = selectedCandidate?.id == cand.id
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (isSelected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { selectedCandidate = cand },
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = cand.trackName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Surface(
                    color = if (cand.hasSynced) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                  ) {
                    Text(
                      text = if (cand.hasSynced) "Sincronizada .lrc" else "Texto plano",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (cand.hasSynced) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                }
                val sub = listOfNotNull(
                  cand.artistName,
                  cand.albumName,
                  cand.durationSec?.let { "${it / 60}:${"%02d".format(it % 60)}" },
                ).joinToString(" · ")
                Text(
                  text = sub,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (cand.previewSnippet.isNotBlank()) {
                  Text(
                    text = cand.previewSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      selectedCandidate?.let { picked ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              scope.launch {
                isApplying = true
                onApplyCandidate(picked, false)
                isApplying = false
              }
            },
            enabled = !isApplying,
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Cargar letra", maxLines = 1)
          }
          Button(
            onClick = {
              scope.launch {
                isApplying = true
                onApplyCandidate(picked, true)
                isApplying = false
              }
            },
            enabled = !isApplying,
            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
            modifier = Modifier.weight(1.25f),
          ) {
            if (isApplying) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Guardar .lrc", maxLines = 1)
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioQueueAndLibrarySheet(
  currentItem: FileItem,
  queue: List<FileItem>,
  playlists: List<PlaylistWithCount>,
  history: List<PlaybackHistoryEntity>,
  accentColor: Color,
  observePlaylistTracks: (Long) -> Flow<List<PlaylistTrackEntity>>,
  onSelectQueueIndex: (Int) -> Unit,
  onCreatePlaylist: (name: String, tracks: List<FileItem>) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
  onAddTrackToPlaylist: (Long, FileItem) -> Unit,
  onRemoveTrackFromPlaylist: (Long) -> Unit,
  onPlayPlaylist: (Long) -> Unit,
  onPlayHistoryEntry: (PlaybackHistoryEntity, Boolean) -> Unit,
  onClearHistory: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableIntStateOf(0) }
  var openedPlaylist by remember { mutableStateOf<PlaylistWithCount?>(null) }
  var showCreatePlaylistDialog by remember { mutableStateOf<List<FileItem>?>(null) }
  var newPlaylistName by remember { mutableStateOf("") }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Cola (${queue.size})") },
          icon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Listas (${playlists.size})") },
          icon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null) },
        )
        Tab(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          text = { Text("Historial") },
          icon = { Icon(Icons.Rounded.History, contentDescription = null) },
        )
      }

      when (selectedTab) {
        0 -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            FilledTonalButton(
              onClick = {
                newPlaylistName = "Cola (${queue.size})"
                showCreatePlaylistDialog = queue
              },
            ) {
              Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Guardar cola como lista")
            }
          }
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .height(330.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            itemsIndexed(queue, key = { idx, track -> "${idx}_${track.id}" }) { idx, track ->
              val isCurrent = track.id == currentItem.id
              Surface(
                color = if (isCurrent) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                  width = if (isCurrent) 1.5.dp else 1.dp,
                  color = if (isCurrent) accentColor else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable {
                    onSelectQueueIndex(idx)
                    onDismiss()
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

        1 -> {
          val opened = openedPlaylist
          if (opened != null) {
            val tracks by observePlaylistTracks(opened.id).collectAsStateWithLifecycle(initialValue = emptyList())
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              IconButton(onClick = { openedPlaylist = null }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a listas")
              }
              Text(
                text = opened.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              FilledTonalButton(onClick = { onAddTrackToPlaylist(opened.id, currentItem) }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Actual")
              }
              Button(
                onClick = {
                  onPlayPlaylist(opened.id)
                  onDismiss()
                },
                enabled = tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Reproducir")
              }
            }
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(tracks, key = { it.id }) { entry ->
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = entry.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = entry.artist ?: entry.trackName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(onClick = { onRemoveTrackFromPlaylist(entry.id) }) {
                      Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar de la lista")
                    }
                  }
                }
              }
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  newPlaylistName = ""
                  showCreatePlaylistDialog = listOf(currentItem)
                },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nueva con actual", maxLines = 1)
              }
              OutlinedButton(
                onClick = {
                  newPlaylistName = ""
                  showCreatePlaylistDialog = queue
                },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Guardar cola", maxLines = 1)
              }
            }

            if (playlists.isEmpty()) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(260.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Aún no tienes listas guardadas localmente.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              LazyColumn(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(310.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(playlists, key = { it.id }) { pl ->
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .clickable { openedPlaylist = pl },
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = accentColor)
                      Spacer(modifier = Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                          "${pl.trackCount} canción(es)",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      IconButton(onClick = { onAddTrackToPlaylist(pl.id, currentItem) }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Añadir canción actual")
                      }
                      IconButton(
                        onClick = {
                          onPlayPlaylist(pl.id)
                          onDismiss()
                        },
                        enabled = pl.trackCount > 0,
                      ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir lista")
                      }
                      IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar lista")
                      }
                    }
                  }
                }
              }
            }
          }
        }

        2 -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${history.size} pistas recientes",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (history.isNotEmpty()) {
              TextButton(onClick = onClearHistory) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Limpiar")
              }
            }
          }

          if (history.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Tu historial local de reproducción aparecerá aquí.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(history, key = { it.trackPath }) { entry ->
                val canResume = entry.lastPositionMs > 5000L && entry.durationMs > 0L && entry.lastPositionMs < entry.durationMs - 4000L
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                      onPlayHistoryEntry(entry, canResume)
                      onDismiss()
                    },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.Album, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val posStr = if (entry.durationMs > 0L) {
                        val p = entry.lastPositionMs / 1000L
                        val d = entry.durationMs / 1000L
                        "${p / 60}:${"%02d".format(p % 60)} / ${d / 60}:${"%02d".format(d % 60)}"
                      } else ""
                      Text(
                        text = listOfNotNull(entry.artist, "${entry.playCount}x", posStr.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    if (canResume) {
                      Surface(
                        color = accentColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                      ) {
                        Text(
                          text = "Reanudar",
                          style = MaterialTheme.typography.labelSmall,
                          color = accentColor,
                          fontWeight = FontWeight.SemiBold,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  showCreatePlaylistDialog?.let { tracksToSave ->
    AlertDialog(
      onDismissRequest = { showCreatePlaylistDialog = null },
      title = { Text("Nueva lista de reproducción") },
      text = {
        OutlinedTextField(
          value = newPlaylistName,
          onValueChange = { newPlaylistName = it },
          label = { Text("Nombre de la lista") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onCreatePlaylist(newPlaylistName, tracksToSave)
            showCreatePlaylistDialog = null
          },
          enabled = newPlaylistName.trim().isNotEmpty(),
        ) {
          Text("Guardar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreatePlaylistDialog = null }) {
          Text("Cancelar")
        }
      },
    )
  }
}
