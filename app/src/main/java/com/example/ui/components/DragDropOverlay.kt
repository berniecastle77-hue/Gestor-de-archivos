package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.DragOperationMode
import com.example.ui.state.DragDropController
import com.example.ui.theme.FilePalette
import kotlin.math.roundToInt

@Composable
fun DragDropOverlay(
  controller: DragDropController,
  overlayRootOffset: Offset,
  modifier: Modifier = Modifier,
) {
  val session = controller.activeSession ?: return
  val hovered = controller.hoveredTarget
  val density = LocalDensity.current

  val relativePos = session.pointerPositionInRoot - overlayRootOffset
  val liftOffsetPx = with(density) { 58.dp.toPx() }
  val xOffsetPx = with(density) { 90.dp.toPx() }

  val modeColor =
    if (session.mode == DragOperationMode.MOVE) FilePalette.MoveBadge else FilePalette.CopyBadge

  Box(modifier = modifier.fillMaxSize()) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .offset {
          IntOffset(
            x = (relativePos.x - xOffsetPx).roundToInt(),
            y = (relativePos.y - liftOffsetPx).roundToInt(),
          )
        },
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        border = BorderStroke(2.dp, if (hovered != null) FilePalette.DropHighlight else modeColor),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.widthIn(min = 170.dp, max = 250.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val leadItem = session.items.first()
          FileIconBadge(item = leadItem, size = 34.dp)

          Column(modifier = Modifier.weight(1f)) {
            val title =
              if (session.items.size == 1) leadItem.name
              else "${session.items.size} elementos"
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (session.mode == DragOperationMode.MOVE) "Moviendo..." else "Copiando...",
              style = MaterialTheme.typography.labelSmall,
              color = modeColor,
            )
          }

          Surface(
            color = modeColor,
            shape = CircleShape,
          ) {
            Icon(
              imageVector = if (session.mode == DragOperationMode.MOVE) Icons.Rounded.DriveFileMove else Icons.Rounded.ContentCopy,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier
                .padding(5.dp)
                .size(14.dp),
            )
          }
        }
      }

      if (hovered != null) {
        Surface(
          color = FilePalette.DropHighlight,
          shadowElevation = 6.dp,
          shape = CircleShape,
        ) {
          Text(
            text = "→ Soltar en ${hovered.label}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}
