package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEnergyProfile
import com.example.data.FileItem
import com.example.data.LrcDocument
import com.example.data.LrcParser
import com.example.data.LrcSyncEngine
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class LrcStudioTab(val label: String) {
  MANUAL("Manual"),
  AUTO("Automático"),
  RAW_EDITOR("Editor .lrc"),
}

@Composable
fun LrcLyricsPlaybackView(
  lrcDoc: LrcDocument,
  activeLineIndex: Int,
  positionMs: Long = 0L,
  durationMs: Long = 0L,
  lrcSourceLabel: String?,
  nearbyLrcFiles: List<FileItem>,
  accentColor: Color,
  onSeekToMs: (Long) -> Unit,
  onOpenStudio: (LrcStudioTab) -> Unit,
  onImportPicker: () -> Unit,
  onSelectNearbyLrc: (FileItem) -> Unit,
  onSearchOnlineLyrics: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var followAutoScroll by remember(lrcDoc.lines.size) { mutableStateOf(true) }

  val activeLineProgress = remember(lrcDoc, activeLineIndex, positionMs, durationMs) {
    LrcParser.computeLineProgress(lrcDoc.lines, activeLineIndex, positionMs, durationMs, lrcDoc.offsetMs)
  }

  // Detect manual drag only (never programmatic animateScrollToItem) so we don't fight user scrolling
  val userScrollDetector = remember {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && abs(available.y) > 2f) {
          followAutoScroll = false
        }
        return Offset.Zero
      }
    }
  }

  LaunchedEffect(activeLineIndex, followAutoScroll, lrcDoc.lines.size) {
    if (followAutoScroll && activeLineIndex in lrcDoc.lines.indices) {
      val viewportHeight = listState.layoutInfo.viewportSize.height.takeIf { it > 0 }
        ?: snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
      val centerOffset = -(viewportHeight * 0.34f).toInt()
      listState.animateScrollToItem(
        index = activeLineIndex,
        scrollOffset = centerOffset,
      )
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
  ) {
    // Source / Status header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lyrics,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = lrcSourceLabel ?: if (lrcDoc.lines.isNotEmpty()) "Letra en memoria" else "Sin archivo .lrc",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (lrcDoc.offsetMs != 0) {
          Surface(
            color = accentColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text(
              text = "${if (lrcDoc.offsetMs > 0) "+" else ""}${lrcDoc.offsetMs} ms",
              style = MaterialTheme.typography.labelSmall,
              color = accentColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = onSearchOnlineLyrics) {
          Icon(Icons.Rounded.Search, contentDescription = "Buscar letra en línea")
        }
        IconButton(onClick = onImportPicker) {
          Icon(Icons.Rounded.FileOpen, contentDescription = "Importar .lrc")
        }
        FilledTonalButton(
          onClick = {
            val targetTab = if (lrcDoc.lines.isEmpty()) LrcStudioTab.RAW_EDITOR else LrcStudioTab.MANUAL
            onOpenStudio(targetTab)
          },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Sincronizar")
        }
      }
    }

    if (lrcDoc.lines.isEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = accentColor.copy(alpha = 0.14f),
          modifier = Modifier.size(84.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Lyrics,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(42.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "No hay letra (.lrc) cargada",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Importa un archivo .lrc, escribe o pega la letra y sincronízala manual o automáticamente.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = onSearchOnlineLyrics,
          colors = ButtonDefaults.buttonColors(containerColor = accentColor),
          modifier = Modifier.fillMaxWidth(0.85f),
        ) {
          Icon(Icons.Rounded.Search, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Buscar letra en línea (LRCLIB)")
        }
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(
          onClick = { onOpenStudio(LrcStudioTab.RAW_EDITOR) },
          modifier = Modifier.fillMaxWidth(0.85f),
        ) {
          Icon(Icons.Rounded.EditNote, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Escribir o pegar letra")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onImportPicker,
          modifier = Modifier.fillMaxWidth(0.85f),
        ) {
          Icon(Icons.Rounded.FileOpen, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Importar archivo .lrc o .txt")
        }

        if (nearbyLrcFiles.isNotEmpty()) {
          Spacer(modifier = Modifier.height(20.dp))
          Text(
            text = "Archivos .lrc en esta carpeta:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
          ) {
            items(nearbyLrcFiles, key = { it.id }) { file ->
              AssistChip(
                onClick = { onSelectNearbyLrc(file) },
                label = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                  Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                },
              )
            }
          }
        }
      }
    } else {
      if (!lrcDoc.hasSyncedLines) {
        Surface(
          color = accentColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clickable { onOpenStudio(LrcStudioTab.AUTO) },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = accentColor)
            Text(
              text = "Letra sin tiempos. Toca aquí para sincronizarla manual o automáticamente.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .fillMaxSize()
          .nestedScroll(userScrollDetector),
      ) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(top = 24.dp, bottom = 180.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          itemsIndexed(
            items = lrcDoc.lines,
            key = { idx, line -> "${idx}_${line.id}" },
          ) { idx, line ->
            val isActive = idx == activeLineIndex
            val isPast = activeLineIndex >= 0 && idx < activeLineIndex
            if (line.text.isBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
            } else {
              val effectiveTargetMs = line.timestampMs?.let { ts ->
                (ts - lrcDoc.offsetMs).coerceAtLeast(0L)
              }
              val animatedLineProgress by animateFloatAsState(
                targetValue = if (isActive) activeLineProgress else 0f,
                animationSpec = tween(durationMillis = 90),
                label = "lyricZoneProgress",
              )
              val activeScale by animateFloatAsState(
                targetValue = if (isActive) 1.02f else 1.0f,
                label = "lyricLineScale",
              )

              Surface(
                color = if (isActive) accentColor.copy(alpha = 0.09f) else Color.Transparent,
                border = if (isActive) BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)) else null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 48.dp)
                  .graphicsLayer {
                    scaleX = activeScale
                    scaleY = activeScale
                  }
                  .clip(RoundedCornerShape(16.dp))
                  .clickable(enabled = effectiveTargetMs != null) {
                    followAutoScroll = true
                    effectiveTargetMs?.let(onSeekToMs)
                  },
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                      if (isActive && animatedLineProgress > 0f) {
                        val fillWidth = (size.width * animatedLineProgress.coerceIn(0f, 1f))
                        drawRect(
                          brush = Brush.horizontalGradient(
                            colors = listOf(
                              accentColor.copy(alpha = 0.20f),
                              accentColor.copy(alpha = 0.30f),
                            ),
                            startX = 0f,
                            endX = fillWidth.coerceAtLeast(1f),
                          ),
                          size = Size(fillWidth, size.height),
                        )
                        // Subtle bottom progress beam tracking the active zone
                        drawRect(
                          color = accentColor.copy(alpha = 0.75f),
                          topLeft = Offset(0f, size.height - 3.dp.toPx()),
                          size = Size(fillWidth, 3.dp.toPx()),
                        )
                      }
                      drawContent()
                    },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    if (line.timestampMs != null) {
                      Text(
                        text = LrcParser.formatTimestampShort(line.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = when {
                          isActive -> accentColor
                          isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                          else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        },
                      )
                    }
                    if (isActive) {
                      val splitIdx = (line.text.length * animatedLineProgress)
                        .roundToInt()
                        .coerceIn(0, line.text.length)
                      val sungTextColor = MaterialTheme.colorScheme.onSurface
                      val sungZoneBg = accentColor.copy(alpha = 0.24f)
                      val unsungColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                      val highlightedText = buildAnnotatedString {
                        if (splitIdx > 0) {
                          withStyle(
                            SpanStyle(
                              color = sungTextColor,
                              background = sungZoneBg,
                              fontWeight = FontWeight.ExtraBold,
                            ),
                          ) {
                            append(line.text.substring(0, splitIdx))
                          }
                        }
                        if (splitIdx < line.text.length) {
                          withStyle(
                            SpanStyle(
                              color = unsungColor,
                              fontWeight = FontWeight.Medium,
                            ),
                          ) {
                            append(line.text.substring(splitIdx))
                          }
                        }
                      }
                      Text(
                        text = highlightedText,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                      )
                    } else {
                      Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Normal,
                        color = if (isPast) {
                          MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
                        } else {
                          MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                        },
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        if (!followAutoScroll && activeLineIndex in lrcDoc.lines.indices) {
          FilledTonalButton(
            onClick = {
              followAutoScroll = true
              scope.launch {
                val viewportHeight = listState.layoutInfo.viewportSize.height
                val centerOffset = if (viewportHeight > 0) -(viewportHeight * 0.34f).toInt() else -180
                listState.animateScrollToItem(activeLineIndex, centerOffset)
              }
            },
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .padding(bottom = 12.dp)
              .testTag("lrc_refollow_button"),
          ) {
            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Seguir letra actual")
          }
        }
      }
    }
  }
}

@Composable
fun LrcSyncStudioView(
  lrcDoc: LrcDocument,
  rawEditorText: String,
  selectedTab: LrcStudioTab,
  positionMs: Long,
  durationMs: Long,
  isAnalyzingAudio: Boolean,
  energyProfile: AudioEnergyProfile?,
  hasUnsavedChanges: Boolean,
  isSavingLrc: Boolean,
  targetLrcFileName: String,
  accentColor: Color,
  onSelectTab: (LrcStudioTab) -> Unit,
  onUpdateDocument: (LrcDocument) -> Unit,
  onUpdateRawText: (String) -> Unit,
  onApplyRawText: () -> Unit,
  onFillMetadataTags: () -> Unit,
  onRunAudioAutoSync: (customIntroMs: Long?) -> Unit,
  onRunFastAutoSync: (customIntroMs: Long?) -> Unit,
  onSeekToMs: (Long) -> Unit,
  onImportPicker: () -> Unit,
  onSaveLrc: () -> Unit,
  onSearchOnlineLyrics: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var cursorIndex by remember(lrcDoc.lines.size) {
    val firstNonBlank = lrcDoc.lines.indexOfFirst { it.text.isNotBlank() }.coerceAtLeast(0)
    mutableIntStateOf(firstNonBlank)
  }
  val safeCursor = cursorIndex.coerceIn(0, (lrcDoc.lines.size - 1).coerceAtLeast(0))

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
  ) {
    // Sub-tab bar + Save button
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(14.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
          .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        LrcStudioTab.entries.forEach { tab ->
          val active = tab == selectedTab
          Surface(
            onClick = { onSelectTab(tab) },
            color = if (active) accentColor else Color.Transparent,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize(),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
              Text(
                text = tab.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Button(
        onClick = onSaveLrc,
        enabled = !isSavingLrc && (lrcDoc.lines.isNotEmpty() || rawEditorText.isNotBlank()),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (hasUnsavedChanges) accentColor else MaterialTheme.colorScheme.secondary,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.testTag("lrc_save_button"),
      ) {
        if (isSavingLrc) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
        } else {
          Icon(Icons.Rounded.Save, contentDescription = "Guardar .lrc", modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (hasUnsavedChanges) "Guardar*" else "Guardar", maxLines = 1)
      }
    }

    when (selectedTab) {
      LrcStudioTab.MANUAL -> {
        LrcManualSyncTab(
          lrcDoc = lrcDoc,
          cursorIndex = safeCursor,
          positionMs = positionMs,
          accentColor = accentColor,
          onSelectCursor = { cursorIndex = it },
          onStampCursor = {
            if (lrcDoc.lines.isNotEmpty()) {
              val updated = LrcSyncEngine.stampLine(lrcDoc, safeCursor, positionMs)
              onUpdateDocument(updated)
              // Advance to next non-blank line
              val nextIdx = ((safeCursor + 1) until updated.lines.size)
                .firstOrNull { updated.lines[it].text.isNotBlank() }
              if (nextIdx != null) {
                cursorIndex = nextIdx
              }
            }
          },
          onStampSpecificLine = { idx ->
            val updated = LrcSyncEngine.stampLine(lrcDoc, idx, positionMs)
            onUpdateDocument(updated)
            val nextIdx = ((idx + 1) until updated.lines.size)
              .firstOrNull { updated.lines[it].text.isNotBlank() }
            cursorIndex = nextIdx ?: idx
          },
          onShiftLine = { idx, deltaMs ->
            onUpdateDocument(LrcSyncEngine.shiftLineTimestamp(lrcDoc, idx, deltaMs))
          },
          onClearLine = { idx ->
            onUpdateDocument(LrcSyncEngine.clearLineTimestamp(lrcDoc, idx))
          },
          onClearAll = {
            onUpdateDocument(LrcSyncEngine.clearAllTimestamps(lrcDoc))
          },
          onSeekToMs = onSeekToMs,
          onOpenEditor = { onSelectTab(LrcStudioTab.RAW_EDITOR) },
        )
      }

      LrcStudioTab.AUTO -> {
        LrcAutoSyncTab(
          lrcDoc = lrcDoc,
          durationMs = durationMs,
          isAnalyzingAudio = isAnalyzingAudio,
          energyProfile = energyProfile,
          targetLrcFileName = targetLrcFileName,
          accentColor = accentColor,
          onUpdateDocument = onUpdateDocument,
          onRunAudioAutoSync = onRunAudioAutoSync,
          onRunFastAutoSync = onRunFastAutoSync,
          onOpenEditor = { onSelectTab(LrcStudioTab.RAW_EDITOR) },
        )
      }

      LrcStudioTab.RAW_EDITOR -> {
        LrcRawEditorTab(
          rawEditorText = rawEditorText,
          targetLrcFileName = targetLrcFileName,
          accentColor = accentColor,
          onUpdateRawText = onUpdateRawText,
          onApplyRawText = onApplyRawText,
          onFillMetadataTags = onFillMetadataTags,
          onImportPicker = onImportPicker,
          onSearchOnlineLyrics = onSearchOnlineLyrics,
        )
      }
    }
  }
}

@Composable
private fun LrcManualSyncTab(
  lrcDoc: LrcDocument,
  cursorIndex: Int,
  positionMs: Long,
  accentColor: Color,
  onSelectCursor: (Int) -> Unit,
  onStampCursor: () -> Unit,
  onStampSpecificLine: (Int) -> Unit,
  onShiftLine: (Int, Long) -> Unit,
  onClearLine: (Int) -> Unit,
  onClearAll: () -> Unit,
  onSeekToMs: (Long) -> Unit,
  onOpenEditor: () -> Unit,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(cursorIndex) {
    if (cursorIndex in lrcDoc.lines.indices) {
      listState.animateScrollToItem((cursorIndex - 1).coerceAtLeast(0))
    }
  }

  if (lrcDoc.lines.isEmpty()) {
    EmptySyncNotice(
      title = "Sin líneas para sincronizar",
      subtitle = "Primero escribe o pega la letra en el Editor .lrc o importa un archivo.",
      actionLabel = "Ir al Editor .lrc",
      accentColor = accentColor,
      onAction = onOpenEditor,
    )
    return
  }

  val currentLine = lrcDoc.lines.getOrNull(cursorIndex)
  Column(modifier = Modifier.fillMaxSize()) {
    // Active tap-to-stamp deck
    Surface(
      color = accentColor.copy(alpha = 0.13f),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 6.dp),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Línea ${cursorIndex + 1}/${lrcDoc.lines.size} · ${lrcDoc.syncedCount}/${lrcDoc.lyricLineCount} marcadas",
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = LrcParser.formatTimestamp(positionMs),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = accentColor,
          )
        }

        Text(
          text = currentLine?.text?.ifBlank { "(Pausa / Estrofa)" } ?: "",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Button(
          onClick = onStampCursor,
          colors = ButtonDefaults.buttonColors(containerColor = accentColor),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("lrc_stamp_button"),
        ) {
          Icon(Icons.Rounded.TouchApp, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Marcar ahora ${LrcParser.formatTimestamp(positionMs)}", fontWeight = FontWeight.Bold)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = { onShiftLine(cursorIndex, -100L) },
            enabled = currentLine?.timestampMs != null,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
          ) {
            Text("-0.1s", maxLines = 1)
          }
          OutlinedButton(
            onClick = { onShiftLine(cursorIndex, 100L) },
            enabled = currentLine?.timestampMs != null,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
          ) {
            Text("+0.1s", maxLines = 1)
          }
          OutlinedButton(
            onClick = { currentLine?.timestampMs?.let(onSeekToMs) },
            enabled = currentLine?.timestampMs != null,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.PlayCircle, contentDescription = "Oír", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Oír", maxLines = 1)
          }
          IconButton(onClick = { onClearLine(cursorIndex) }, enabled = currentLine?.timestampMs != null) {
            Icon(Icons.Rounded.Clear, contentDescription = "Quitar marca de esta línea")
          }
          IconButton(onClick = onClearAll, enabled = lrcDoc.hasSyncedLines) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpiar todas las marcas")
          }
        }
      }
    }

    // Line list
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      itemsIndexed(
        items = lrcDoc.lines,
        key = { idx, line -> "${idx}_${line.id}" },
      ) { idx, line ->
        val isSelected = idx == cursorIndex
        val tsText = line.timestampMs?.let { LrcParser.formatTimestamp(it) } ?: "[--:--.--]"
        Surface(
          color = if (isSelected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSelectCursor(idx) },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              onClick = {
                line.timestampMs?.let(onSeekToMs) ?: onStampSpecificLine(idx)
              },
              color = if (line.timestampMs != null) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text(
                text = tsText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (line.timestampMs != null) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              )
            }

            Text(
              text = line.text.ifBlank { "— Pausa entre estrofas —" },
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
              color = if (line.text.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )

            if (line.text.isNotBlank()) {
              IconButton(onClick = { onStampSpecificLine(idx) }) {
                Icon(
                  imageVector = Icons.Rounded.Schedule,
                  contentDescription = "Marcar tiempo aquí",
                  tint = accentColor,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LrcAutoSyncTab(
  lrcDoc: LrcDocument,
  durationMs: Long,
  isAnalyzingAudio: Boolean,
  energyProfile: AudioEnergyProfile?,
  targetLrcFileName: String,
  accentColor: Color,
  onUpdateDocument: (LrcDocument) -> Unit,
  onRunAudioAutoSync: (customIntroMs: Long?) -> Unit,
  onRunFastAutoSync: (customIntroMs: Long?) -> Unit,
  onOpenEditor: () -> Unit,
) {
  var customIntroSec by remember { mutableIntStateOf(-1) } // -1 means Auto

  if (lrcDoc.lines.isEmpty()) {
    EmptySyncNotice(
      title = "Sin letra para sincronizar",
      subtitle = "Pega o escribe la letra en el Editor .lrc para poder sincronizarla automáticamente.",
      actionLabel = "Ir al Editor .lrc",
      accentColor = accentColor,
      onAction = onOpenEditor,
    )
    return
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Intelligent Audio-Aware Auto Sync Card
    Surface(
      color = accentColor.copy(alpha = 0.12f),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, accentColor.copy(alpha = 0.32f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accentColor)
          Text(
            text = "Sincronización automática por audio",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = "Analiza la energía del audio para detectar la intro, pausas y entradas de voz, ajustando cada verso automáticamente.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Intro setting row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val introText =
            if (customIntroSec < 0) "Intro: Automática"
            else "Intro: ${customIntroSec}s"
          Text(introText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
              onClick = { customIntroSec = if (customIntroSec <= 0) -1 else customIntroSec - 2 },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text("-2s")
            }
            OutlinedButton(
              onClick = { customIntroSec = -1 },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text("Auto")
            }
            OutlinedButton(
              onClick = { customIntroSec = if (customIntroSec < 0) 2 else (customIntroSec + 2).coerceAtMost(90) },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text("+2s")
            }
          }
        }

        if (energyProfile != null) {
          Text(
            text = "Perfil detectado: intro ${(energyProfile.detectedIntroMs / 1000f).let { String.format(java.util.Locale.US, "%.1fs", it) }} · fin ${LrcParser.formatTimestampShort(energyProfile.detectedOutroMs)} (${energyProfile.rmsFrames.size} tramas)",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
          )
        }

        val customIntroMs = if (customIntroSec >= 0) customIntroSec * 1000L else null

        Button(
          onClick = { onRunAudioAutoSync(customIntroMs) },
          enabled = !isAnalyzingAudio && durationMs > 1000L,
          colors = ButtonDefaults.buttonColors(containerColor = accentColor),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("lrc_auto_audio_button"),
        ) {
          if (isAnalyzingAudio) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analizando forma de onda...")
          } else {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Auto-sincronizar con análisis de audio")
          }
        }

        OutlinedButton(
          onClick = { onRunFastAutoSync(customIntroMs) },
          enabled = !isAnalyzingAudio && durationMs > 1000L,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("lrc_auto_fast_button"),
        ) {
          Icon(Icons.Rounded.Schedule, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Distribución proporcional rápida")
        }
      }
    }

    // Global Offset Adjustment Card
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = accentColor)
            Text("Ajuste de desfase global", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          }
          Text(
            text = "${if (lrcDoc.offsetMs > 0) "+" else ""}${lrcDoc.offsetMs} ms",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            color = accentColor,
          )
        }
        Text(
          text = "Si toda la letra va adelantada o atrasada respecto a la voz, desplaza todas las marcas juntas.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(-1000L to "-1s", -250L to "-0.25s", 250L to "+0.25s", 1000L to "+1s").forEach { (delta, label) ->
            FilledTonalButton(
              onClick = { onUpdateDocument(LrcSyncEngine.shiftAllTimestamps(lrcDoc, delta)) },
              enabled = lrcDoc.hasSyncedLines,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Text(label, maxLines = 1)
            }
          }
        }
        if (lrcDoc.offsetMs != 0) {
          OutlinedButton(
            onClick = { onUpdateDocument(LrcSyncEngine.applyOffsetToTimestamps(lrcDoc)) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Fijar [offset] dentro de cada marca")
          }
        }
      }
    }

    Text(
      text = "Archivo de destino: $targetLrcFileName (${lrcDoc.syncedCount}/${lrcDoc.lyricLineCount} líneas sincronizadas)",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
  }
}

@Composable
private fun LrcRawEditorTab(
  rawEditorText: String,
  targetLrcFileName: String,
  accentColor: Color,
  onUpdateRawText: (String) -> Unit,
  onApplyRawText: () -> Unit,
  onFillMetadataTags: () -> Unit,
  onImportPicker: () -> Unit,
  onSearchOnlineLyrics: () -> Unit = {},
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onSearchOnlineLyrics) {
        Icon(Icons.Rounded.Search, contentDescription = "Buscar letra en línea")
      }
      FilledTonalButton(
        onClick = onImportPicker,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Importar", maxLines = 1)
      }
      FilledTonalButton(
        onClick = onFillMetadataTags,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text("+ Etiquetas", maxLines = 1)
      }
      Spacer(modifier = Modifier.weight(1f))
      Button(
        onClick = onApplyRawText,
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Aplicar", maxLines = 1)
      }
    }

    OutlinedTextField(
      value = rawEditorText,
      onValueChange = onUpdateRawText,
      label = { Text("Contenido .lrc o letra ($targetLrcFileName)") },
      placeholder = {
        Text("[ti:Título]\n[00:12.50]Primera línea de la canción\n[00:16.20]Segunda línea...")
      },
      textStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 20.sp,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
    )
  }
}

@Composable
private fun EmptySyncNotice(
  title: String,
  subtitle: String,
  actionLabel: String,
  accentColor: Color,
  onAction: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.EditNote,
      contentDescription = null,
      tint = accentColor,
      modifier = Modifier.size(56.dp),
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
      onClick = onAction,
      colors = ButtonDefaults.buttonColors(containerColor = accentColor),
    ) {
      Text(actionLabel)
    }
  }
}
