package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DuplicateGroup
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.StorageStats
import com.example.ui.theme.FilePalette

@Composable
fun StorageAnalyzerView(
  stats: StorageStats,
  largeFiles: List<FileItem>,
  duplicateGroups: List<DuplicateGroup>,
  onOpenFile: (FileItem) -> Unit,
  onTrashItem: (FileItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val breakdownEntries =
    stats.categoryBreakdown.entries
      .filter { it.value > 0L }
      .sortedByDescending { it.value }

  val totalWorkspace = stats.appWorkspaceBytes.coerceAtLeast(1L)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Distribución por tipo de archivo",
            style = MaterialTheme.typography.titleMedium,
          )

          if (breakdownEntries.isEmpty()) {
            Text(
              text = "No hay archivos en el espacio de trabajo todavía.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              breakdownEntries.forEach { (type, bytes) ->
                val weight = (bytes.toFloat() / totalWorkspace.toFloat()).coerceAtLeast(0.03f)
                val (_, color) = fileTypeVisual(type)
                Box(
                  modifier = Modifier
                    .weight(weight)
                    .height(14.dp)
                    .background(color)
                )
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              breakdownEntries.forEach { (type, bytes) ->
                val (icon, color) = fileTypeVisual(type)
                val pct = ((bytes.toDouble() / totalWorkspace.toDouble()) * 100.0).toInt()
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier = Modifier
                      .size(10.dp)
                      .clip(CircleShape)
                      .background(color)
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = type.label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "${FileFormatters.formatSize(bytes)} ($pct%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (duplicateGroups.isNotEmpty()) {
      item {
        Text(
          text = "Archivos duplicados (${duplicateGroups.size} grupos)",
          style = MaterialTheme.typography.titleSmall,
          color = FilePalette.Trash,
        )
      }
      items(duplicateGroups, key = { it.sha256 }) { group ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, FilePalette.Trash.copy(alpha = 0.4f)),
          shape = RoundedCornerShape(14.dp),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "${group.items.size} copias idénticas · ${FileFormatters.formatSize(group.sizeBytes)} c/u",
              style = MaterialTheme.typography.labelMedium,
              color = FilePalette.Trash,
            )
            group.items.forEach { dup ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FileIconBadge(item = dup, size = 32.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(dup.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    dup.parentPath.substringAfter("Almacenamiento", dup.parentPath).ifEmpty { "/" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(onClick = { onTrashItem(dup) }) {
                  Icon(Icons.Rounded.Delete, contentDescription = "Mover copia a papelera", tint = FilePalette.Trash)
                }
              }
            }
          }
        }
      }
    }

    item {
      Text(
        text = "Archivos más grandes (${largeFiles.size})",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    items(largeFiles, key = { it.id }) { file ->
      Card(
        onClick = { onOpenFile(file) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(14.dp),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FileIconBadge(item = file, size = 40.dp)
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = file.name,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = file.parentPath.substringAfterLast('/'),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = FileFormatters.formatSize(file.sizeBytes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}
