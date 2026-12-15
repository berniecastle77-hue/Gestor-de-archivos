package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileCategory
import com.example.data.FileFormatters
import com.example.data.SafLinkedFolder
import com.example.data.StorageStats
import com.example.shizuku.ShizukuConnectionStatus
import com.example.shizuku.ShizukuState
import com.example.ui.state.DragDropController
import com.example.ui.state.DropTarget
import com.example.ui.state.PaneId
import com.example.ui.theme.FilePalette

@Composable
fun HomeDashboard(
  paneId: PaneId,
  storageStats: StorageStats,
  linkedSafFolders: List<SafLinkedFolder>,
  dragDropController: DragDropController,
  isSplitMode: Boolean,
  hasAllFilesAccess: Boolean,
  hasNotificationPermission: Boolean,
  shizukuState: ShizukuState,
  androidDataPath: String,
  androidObbPath: String,
  onRequestAllFilesAccess: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenAndroidData: () -> Unit,
  onOpenAndroidObb: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizukuApp: () -> Unit,
  onOpenCategory: (FileCategory) -> Unit,
  onOpenSafFolder: (SafLinkedFolder) -> Unit,
  onUnlinkSafFolder: (SafLinkedFolder) -> Unit,
  onRequestLinkSafFolder: () -> Unit,
  resolveTargetDirForCategory: (FileCategory) -> String?,
  modifier: Modifier = Modifier,
) {
  val categories = FileCategory.entries

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val columns =
      when {
        maxWidth >= 720.dp -> 4
        maxWidth >= 420.dp -> 3
        else -> 2
      }
    val compact = isSplitMode || maxWidth < 360.dp

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("home_list_${paneId.name.lowercase()}"),
      contentPadding = PaddingValues(
        horizontal = if (compact) 10.dp else 16.dp,
        vertical = if (compact) 10.dp else 14.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
      if (!hasAllFilesAccess || !hasNotificationPermission) {
        item {
          PermissionsPromptCard(
            hasAllFilesAccess = hasAllFilesAccess,
            hasNotificationPermission = hasNotificationPermission,
            compact = compact,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onRequestNotificationPermission = onRequestNotificationPermission,
          )
        }
      }

      item {
        StorageSummaryBanner(
          stats = storageStats,
          compact = compact,
          onClick = { onOpenCategory(FileCategory.MAIN_STORAGE) },
        )
      }

      item {
        Text(
          text = "Categorías",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 2.dp),
        )
      }

      // Render responsive grid rows inside LazyColumn
      val rows = categories.chunked(columns)
      items(rows.size) { rowIndex ->
        val rowItems = rows[rowIndex]
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
          rowItems.forEach { category ->
            val targetDir = resolveTargetDirForCategory(category)
            val supportsDrop =
              targetDir != null || category == FileCategory.TRASH

            CategoryGridTile(
              paneId = paneId,
              category = category,
              targetDirPath = targetDir,
              supportsDrop = supportsDrop,
              compact = compact,
              storageStats = storageStats,
              dragDropController = dragDropController,
              onClick = { onOpenCategory(category) },
              modifier = Modifier.weight(1f),
            )
          }
          repeat(columns - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }

      item {
        ShizukuAccessSection(
          paneId = paneId,
          shizukuState = shizukuState,
          androidDataPath = androidDataPath,
          androidObbPath = androidObbPath,
          compact = compact,
          dragDropController = dragDropController,
          onOpenAndroidData = onOpenAndroidData,
          onOpenAndroidObb = onOpenAndroidObb,
          onRequestShizuku = onRequestShizuku,
          onOpenShizukuApp = onOpenShizukuApp,
        )
      }

      item {
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Carpetas del dispositivo (SAF)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = onRequestLinkSafFolder,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("link_saf_folder_${paneId.name.lowercase()}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.CreateNewFolder,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Vincular", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      if (linkedSafFolders.isEmpty()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.FolderShared,
                contentDescription = null,
                tint = FilePalette.ExternalSd,
              )
              Text(
                text = "Vincula cualquier carpeta real de tu teléfono (Descargas, SD, etc.) sin permisos invasivos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(linkedSafFolders.size) { idx ->
          val safFolder = linkedSafFolders[idx]
          Card(
            onClick = { onOpenSafFolder(safFolder) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(FilePalette.ExternalSd.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.FolderShared,
                  contentDescription = null,
                  tint = FilePalette.ExternalSd,
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = safFolder.displayName,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "Carpeta vinculada del dispositivo",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { onUnlinkSafFolder(safFolder) }) {
                Icon(
                  imageVector = Icons.Rounded.LinkOff,
                  contentDescription = "Desvincular carpeta",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun PermissionsPromptCard(
  hasAllFilesAccess: Boolean,
  hasNotificationPermission: Boolean,
  compact: Boolean,
  onRequestAllFilesAccess: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("permissions_prompt_card"),
  ) {
    Column(
      modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Permisos recomendados",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }

      if (!hasAllFilesAccess) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "Acceso a todos los archivos",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Para ver y gestionar todas las carpetas reales del teléfono.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = onRequestAllFilesAccess,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("grant_all_files_button"),
          ) {
            Text("Permitir")
          }
        }
      }

      if (!hasAllFilesAccess && !hasNotificationPermission) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }

      if (!hasNotificationPermission) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "Notificaciones",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Avisos al finalizar copias, ZIP o guardado de PDF.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FilledTonalButton(
            onClick = onRequestNotificationPermission,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("grant_notifications_button"),
          ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Activar")
          }
        }
      }
    }
  }
}

@Composable
private fun StorageSummaryBanner(
  stats: StorageStats,
  compact: Boolean,
  onClick: () -> Unit,
) {
  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("storage_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier
            .size(if (compact) 36.dp else 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(FilePalette.MainStorage.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Storage,
            contentDescription = "Almacenamiento",
            tint = FilePalette.MainStorage,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Almacenamiento interno",
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "${FileFormatters.formatSize(stats.usedBytes)} usados de ${FileFormatters.formatSize(stats.totalBytes)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
        ) {
          Text(
            text = "${(stats.usedFraction * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      LinearProgressIndicator(
        progress = { stats.usedFraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(CircleShape),
        color = FilePalette.MainStorage,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Espacio app: ${FileFormatters.formatSize(stats.appWorkspaceBytes)} (${stats.totalFilesCount} archivos)",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Libre: ${FileFormatters.formatSize(stats.freeBytes)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun CategoryGridTile(
  paneId: PaneId,
  category: FileCategory,
  targetDirPath: String?,
  supportsDrop: Boolean,
  compact: Boolean,
  storageStats: StorageStats,
  dragDropController: DragDropController,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val spec = categoryVisualSpec(category)
  val targetId = "home_tile_${paneId.name}_${category.name}"
  val isDropHovered =
    supportsDrop &&
      dragDropController.activeSession != null &&
      dragDropController.hoveredTarget?.id == targetId

  if (supportsDrop) {
    DisposableEffect(targetId) {
      onDispose { dragDropController.unregisterHomeTileTarget(targetId) }
    }
  }

  val borderColor by animateColorAsState(
    targetValue = if (isDropHovered) FilePalette.DropHighlight else MaterialTheme.colorScheme.outlineVariant,
    label = "tileBorder",
  )
  val containerColor by animateColorAsState(
    targetValue =
      if (isDropHovered) {
        FilePalette.DropHighlight.copy(alpha = 0.14f)
      } else {
        MaterialTheme.colorScheme.surface
      },
    label = "tileBg",
  )

  val subtitle =
    when (category) {
      FileCategory.TRASH ->
        if (storageStats.trashBytes > 0L) FileFormatters.formatSize(storageStats.trashBytes) else spec.subtitle
      FileCategory.MAIN_STORAGE ->
        if (storageStats.appWorkspaceBytes > 0L) FileFormatters.formatSize(storageStats.appWorkspaceBytes) else spec.subtitle
      else -> spec.subtitle
    }

  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(if (isDropHovered) 2.dp else 1.dp, borderColor),
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
      .testTag("category_tile_${paneId.name.lowercase()}_${category.name.lowercase()}")
      .then(
        if (supportsDrop) {
          Modifier.onGloballyPositioned { coords ->
            dragDropController.registerHomeTileTarget(
              DropTarget.HomeTileTarget(
                id = targetId,
                paneId = paneId,
                category = category,
                targetDirPath = targetDirPath,
                label = category.label,
                bounds = coords.boundsInRoot(),
              )
            )
          }
        } else {
          Modifier
        }
      ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(if (compact) 10.dp else 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(if (compact) 36.dp else 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(spec.color.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = spec.icon,
            contentDescription = category.label,
            tint = spec.color,
            modifier = Modifier.size(if (compact) 20.dp else 24.dp),
          )
        }
        if (isDropHovered) {
          Icon(
            imageVector = Icons.Rounded.DriveFileMove,
            contentDescription = "Soltar aquí",
            tint = FilePalette.DropHighlight,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = category.label,
          style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (isDropHovered) "Soltar aquí" else subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (isDropHovered) FilePalette.DropHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ShizukuAccessSection(
  paneId: PaneId,
  shizukuState: ShizukuState,
  androidDataPath: String,
  androidObbPath: String,
  compact: Boolean,
  dragDropController: DragDropController,
  onOpenAndroidData: () -> Unit,
  onOpenAndroidObb: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizukuApp: () -> Unit,
) {
  val statusLabel =
    when (shizukuState.status) {
      ShizukuConnectionStatus.READY -> {
        val role = if (shizukuState.uid == 0) "Root" else "Shell"
        "Conectado · $role (UID ${shizukuState.uid ?: 2000})"
      }
      ShizukuConnectionStatus.CONNECTING -> "Conectando servicio Shizuku..."
      ShizukuConnectionStatus.PERMISSION_REQUIRED -> "Shizuku activo · Permiso pendiente"
      ShizukuConnectionStatus.NOT_RUNNING -> "Servicio Shizuku inactivo"
      ShizukuConnectionStatus.NOT_INSTALLED -> "Requiere app Shizuku"
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Android/data y obb (Shizuku)",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = statusLabel,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (shizukuState.isReady) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (!shizukuState.isReady) {
        val actionText =
          when (shizukuState.status) {
            ShizukuConnectionStatus.PERMISSION_REQUIRED,
            ShizukuConnectionStatus.CONNECTING -> "Autorizar"
            ShizukuConnectionStatus.NOT_RUNNING,
            ShizukuConnectionStatus.NOT_INSTALLED -> "Abrir Shizuku"
            ShizukuConnectionStatus.READY -> "Listo"
          }
        FilledTonalButton(
          onClick = {
            if (shizukuState.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) {
              onRequestShizuku()
            } else {
              onOpenShizukuApp()
            }
          },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("shizuku_connect_button_${paneId.name.lowercase()}"),
        ) {
          Text(actionText, style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
      ShizukuFolderQuickTile(
        paneId = paneId,
        title = "Android/data",
        subtitle = "Datos de apps",
        targetDirPath = androidDataPath,
        icon = Icons.Rounded.Android,
        tint = FilePalette.Apk,
        compact = compact,
        dragDropController = dragDropController,
        onClick = onOpenAndroidData,
        testTag = "tile_android_data_${paneId.name.lowercase()}",
        modifier = Modifier.weight(1f),
      )
      ShizukuFolderQuickTile(
        paneId = paneId,
        title = "Android/obb",
        subtitle = "Recursos OBB",
        targetDirPath = androidObbPath,
        icon = Icons.Rounded.Extension,
        tint = FilePalette.Archives,
        compact = compact,
        dragDropController = dragDropController,
        onClick = onOpenAndroidObb,
        testTag = "tile_android_obb_${paneId.name.lowercase()}",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun ShizukuFolderQuickTile(
  paneId: PaneId,
  title: String,
  subtitle: String,
  targetDirPath: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: androidx.compose.ui.graphics.Color,
  compact: Boolean,
  dragDropController: DragDropController,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val targetId = "shizuku_tile_${paneId.name}_$title"
  val isDropHovered =
    dragDropController.activeSession != null &&
      dragDropController.hoveredTarget?.id == targetId

  DisposableEffect(targetId) {
    onDispose { dragDropController.unregisterFolderTarget(targetId) }
  }

  val borderColor by animateColorAsState(
    targetValue = if (isDropHovered) FilePalette.DropHighlight else MaterialTheme.colorScheme.outlineVariant,
    label = "shizukuTileBorder",
  )

  Card(
    onClick = onClick,
    colors = CardDefaults.cardColors(
      containerColor =
        if (isDropHovered) FilePalette.DropHighlight.copy(alpha = 0.14f)
        else MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(if (isDropHovered) 2.dp else 1.dp, borderColor),
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
      .testTag(testTag)
      .onGloballyPositioned { coords ->
        dragDropController.registerFolderTarget(
          DropTarget.FolderTarget(
            id = targetId,
            paneId = paneId,
            folderPath = targetDirPath,
            label = title,
            bounds = coords.boundsInRoot(),
          )
        )
      },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(if (compact) 10.dp else 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(if (compact) 36.dp else 40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = tint,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (isDropHovered) "Soltar aquí" else subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (isDropHovered) FilePalette.DropHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
