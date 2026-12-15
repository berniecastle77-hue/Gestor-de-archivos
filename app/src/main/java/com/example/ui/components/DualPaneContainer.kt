package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DragOperationMode
import com.example.data.SplitOrientation
import com.example.ui.theme.FilePalette

@Composable
fun DualPaneContainer(
  splitRatio: Float,
  splitOrientation: SplitOrientation,
  dragOperationMode: DragOperationMode,
  onUpdateSplitRatio: (Float) -> Unit,
  onToggleDragOperationMode: () -> Unit,
  onSwapPanes: () -> Unit,
  onCycleOrientation: () -> Unit,
  pane1Content: @Composable (Modifier) -> Unit,
  pane2Content: @Composable (Modifier) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 6.dp, vertical = 4.dp),
  ) {
    val isSideBySide =
      when (splitOrientation) {
        SplitOrientation.HORIZONTAL -> true
        SplitOrientation.VERTICAL -> false
        SplitOrientation.AUTO -> maxWidth >= 600.dp
      }

    val totalPx =
      with(density) {
        if (isSideBySide) maxWidth.toPx() else maxHeight.toPx()
      }.coerceAtLeast(1f)

    if (isSideBySide) {
      Row(modifier = Modifier.fillMaxSize()) {
        pane1Content(
          Modifier
            .weight(splitRatio)
            .fillMaxHeight()
        )
        SplitDividerBar(
          isSideBySide = true,
          dragOperationMode = dragOperationMode,
          onDragDelta = { deltaPx -> onUpdateSplitRatio(deltaPx / totalPx) },
          onToggleDragMode = onToggleDragOperationMode,
          onSwapPanes = onSwapPanes,
          onCycleOrientation = onCycleOrientation,
        )
        pane2Content(
          Modifier
            .weight(1f - splitRatio)
            .fillMaxHeight()
        )
      }
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        pane1Content(
          Modifier
            .weight(splitRatio)
            .fillMaxWidth()
        )
        SplitDividerBar(
          isSideBySide = false,
          dragOperationMode = dragOperationMode,
          onDragDelta = { deltaPx -> onUpdateSplitRatio(deltaPx / totalPx) },
          onToggleDragMode = onToggleDragOperationMode,
          onSwapPanes = onSwapPanes,
          onCycleOrientation = onCycleOrientation,
        )
        pane2Content(
          Modifier
            .weight(1f - splitRatio)
            .fillMaxWidth()
        )
      }
    }
  }
}

@Composable
private fun SplitDividerBar(
  isSideBySide: Boolean,
  dragOperationMode: DragOperationMode,
  onDragDelta: (Float) -> Unit,
  onToggleDragMode: () -> Unit,
  onSwapPanes: () -> Unit,
  onCycleOrientation: () -> Unit,
) {
  val modeColor =
    if (dragOperationMode == DragOperationMode.MOVE) FilePalette.MoveBadge else FilePalette.CopyBadge

  if (isSideBySide) {
    Column(
      modifier = Modifier
        .fillMaxHeight()
        .width(34.dp)
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDragDelta(dragAmount.x)
          }
        },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      IconButton(
        onClick = onToggleDragMode,
        modifier = Modifier
          .size(30.dp)
          .testTag("split_drag_mode_toggle"),
      ) {
        Icon(
          imageVector = if (dragOperationMode == DragOperationMode.MOVE) Icons.Rounded.DriveFileMove else Icons.Rounded.ContentCopy,
          contentDescription = "Modo arrastrar: ${dragOperationMode.label}",
          tint = modeColor,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Box(
        modifier = Modifier
          .width(6.dp)
          .height(36.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.outline)
      )
      Spacer(modifier = Modifier.height(6.dp))
      IconButton(onClick = onSwapPanes, modifier = Modifier.size(30.dp)) {
        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Intercambiar paneles", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onCycleOrientation, modifier = Modifier.size(30.dp)) {
        Icon(Icons.Rounded.ScreenRotation, contentDescription = "Cambiar orientación", modifier = Modifier.size(16.dp))
      }
    }
  } else {
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDragDelta(dragAmount.y)
          }
        },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Drag mode toggle pill (Mover vs Copiar)
        Surface(
          color = modeColor.copy(alpha = 0.16f),
          shape = CircleShape,
          modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onToggleDragMode)
            .testTag("split_drag_mode_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = if (dragOperationMode == DragOperationMode.MOVE) Icons.Rounded.DriveFileMove else Icons.Rounded.ContentCopy,
              contentDescription = null,
              tint = modeColor,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "Arrastrar: ${dragOperationMode.label}",
              style = MaterialTheme.typography.labelSmall,
              color = modeColor,
            )
          }
        }

        // Resizer grip indicator
        Icon(
          imageVector = Icons.Rounded.DragHandle,
          contentDescription = "Arrastra para redimensionar paneles",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onSwapPanes,
            modifier = Modifier
              .size(32.dp)
              .testTag("swap_panes_button"),
          ) {
            Icon(Icons.Rounded.SwapVert, contentDescription = "Intercambiar ventanas", modifier = Modifier.size(18.dp))
          }
          IconButton(
            onClick = onCycleOrientation,
            modifier = Modifier
              .size(32.dp)
              .testTag("rotate_split_button"),
          ) {
            Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotar división", modifier = Modifier.size(16.dp))
          }
        }
      }
    }
  }
}
