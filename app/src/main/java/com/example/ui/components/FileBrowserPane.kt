package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ClipboardState
import com.example.data.DragOperationMode
import com.example.data.FileCategory
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.FileType
import com.example.data.InstalledAppInfo
import com.example.data.SafLinkedFolder
import com.example.data.SortField
import com.example.data.StorageStats
import com.example.data.ViewMode
import com.example.shizuku.ShizukuConnectionStatus
import com.example.shizuku.ShizukuState
import com.example.ui.state.DragDropController
import com.example.ui.state.DropTarget
import com.example.ui.state.PaneId
import com.example.ui.state.PaneLocation
import com.example.ui.state.PaneUiState
import com.example.ui.theme.FilePalette
import java.io.File

@Composable
fun FilePaneContent(
  state: PaneUiState,
  isActive: Boolean,
  isSplitMode: Boolean,
  storageStats: StorageStats,
  linkedSafFolders: List<SafLinkedFolder>,
  clipboard: ClipboardState?,
  dragOperationMode: DragOperationMode,
  dragDropController: DragDropController,
  rootStoragePath: String,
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
  onRetryRefresh: () -> Unit,
  resolveTargetDirForCategory: (FileCategory) -> String?,
  resolveTargetDirForLocation: (PaneLocation) -> String?,
  onActivatePane: () -> Unit,
  onNavigateHome: () -> Unit,
  onNavigateBack: () -> Unit,
  onNavigateCategory: (FileCategory) -> Unit,
  onNavigateBreadcrumbFolder: (String, String) -> Unit,
  onNavigateSafFolder: (SafLinkedFolder) -> Unit,
  onUnlinkSafFolder: (SafLinkedFolder) -> Unit,
  onRequestLinkSafFolder: () -> Unit,
  onOpenItem: (FileItem) -> Unit,
  onToggleSelection: (String) -> Unit,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onToggleSearch: () -> Unit,
  onUpdateSearch: (String) -> Unit,
  onSetSort: (SortField) -> Unit,
  onToggleViewMode: () -> Unit,
  onPaste: () -> Unit,
  onEmptyTrash: () -> Unit,
  onCopyItems: (List<FileItem>) -> Unit,
  onCutItems: (List<FileItem>) -> Unit,
  onDeleteItems: (List<FileItem>) -> Unit,
  onDeletePermanently: (List<FileItem>) -> Unit,
  onRestoreItems: (List<FileItem>) -> Unit,
  onRequestRename: (FileItem) -> Unit,
  onRequestBatchRename: (List<FileItem>) -> Unit,
  onRequestCompress: (List<FileItem>) -> Unit,
  onExtractZip: (FileItem) -> Unit,
  onToggleFavorite: (FileItem) -> Unit,
  onOpenWith: (FileItem) -> Unit,
  onShare: (FileItem) -> Unit,
  onShowProperties: (FileItem) -> Unit,
  onInspectHex: (FileItem) -> Unit,
  onInstallApk: (FileItem) -> Unit,
  onInspectArchive: (FileItem) -> Unit,
  installedApps: List<InstalledAppInfo> = emptyList(),
  includeSystemApps: Boolean = false,
  isLoadingInstalledApps: Boolean = false,
  onToggleIncludeSystemApps: (Boolean) -> Unit = {},
  onLaunchInstalledApp: (String) -> Unit = {},
  onExportInstalledAppApk: (InstalledAppInfo) -> Unit = {},
  onOpenAppSystemSettings: (String) -> Unit = {},
  onRequestCreateMenu: (() -> Unit)? = null,
  onCloseSplitKeepThis: (() -> Unit)? = null,
  onDropCompleted: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val targetDirPath = resolveTargetDirForLocation(state.location)
  val paneAreaId = "pane_area_${state.paneId.name}"
  val isPaneDropHovered =
    dragDropController.activeSession != null &&
      dragDropController.hoveredTarget?.id == paneAreaId

  DisposableEffect(state.paneId, targetDirPath) {
    onDispose { dragDropController.unregisterPaneAreaTarget(state.paneId) }
  }

  val paneBorderColor by animateColorAsState(
    targetValue =
      when {
        isPaneDropHovered -> FilePalette.DropHighlight
        isSplitMode && isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        isSplitMode -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
      },
    label = "paneBorder",
  )

  Surface(
    color = MaterialTheme.colorScheme.background,
    shape = if (isSplitMode) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp),
    border =
      if (isSplitMode || isPaneDropHovered) {
        BorderStroke(if (isPaneDropHovered) 2.5.dp else 1.dp, paneBorderColor)
      } else {
        null
      },
    modifier = modifier
      .fillMaxSize()
      .onGloballyPositioned { coords ->
        val label =
          when (val loc = state.location) {
            is PaneLocation.Folder -> loc.title
            is PaneLocation.Category -> loc.category.label
            else -> state.paneId.label
          }
        dragDropController.registerPaneAreaTarget(
          DropTarget.PaneAreaTarget(
            id = paneAreaId,
            paneId = state.paneId,
            targetDirPath = targetDirPath,
            label = label,
            bounds = coords.boundsInRoot(),
          )
        )
      }
      .pointerInput(state.paneId) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent()
            if (event.changes.any { it.pressed }) {
              onActivatePane()
            }
          }
        }
      },
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      if (isSplitMode) {
        SplitPaneMiniHeader(
          state = state,
          isActive = isActive,
          canCreateHere = targetDirPath != null,
          onNavigateHome = onNavigateHome,
          onNavigateBack = onNavigateBack,
          onRequestCreateMenu = onRequestCreateMenu,
          onCloseSplit = onCloseSplitKeepThis,
        )
      }

      if (state.location != PaneLocation.Home && state.location != PaneLocation.Analyzer) {
        PaneBreadcrumbAndTools(
          state = state,
          isSplitMode = isSplitMode,
          rootStoragePath = rootStoragePath,
          canPaste = clipboard != null && targetDirPath != null,
          onNavigateHome = onNavigateHome,
          onNavigateBack = onNavigateBack,
          onNavigateBreadcrumbFolder = onNavigateBreadcrumbFolder,
          onToggleSearch = onToggleSearch,
          onUpdateSearch = onUpdateSearch,
          onSetSort = onSetSort,
          onToggleViewMode = onToggleViewMode,
          onPaste = onPaste,
          onEmptyTrash = onEmptyTrash,
        )
      } else if (!isSplitMode && state.location == PaneLocation.Analyzer) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onNavigateBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
          Text("Analizador de almacenamiento", style = MaterialTheme.typography.titleMedium)
        }
      }

      AnimatedVisibility(visible = state.isMultiSelect) {
        val selectedItems = state.visibleItems.filter { it.id in state.selectedIds }
        val inTrash = state.location == PaneLocation.Category(FileCategory.TRASH)
        MultiSelectActionBar(
          count = selectedItems.size,
          inTrash = inTrash,
          onSelectAll = onSelectAll,
          onCopy = { onCopyItems(selectedItems) },
          onCut = { onCutItems(selectedItems) },
          onBatchRename = { onRequestBatchRename(selectedItems) },
          onCompress = { onRequestCompress(selectedItems) },
          onRestore = { onRestoreItems(selectedItems) },
          onDelete = { onDeleteItems(selectedItems) },
          onClear = onClearSelection,
        )
      }

      if (state.isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      // Drop banner when hovering over this pane
      AnimatedVisibility(visible = isPaneDropHovered && targetDirPath != null) {
        Surface(
          color = FilePalette.DropHighlight.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DriveFileMove,
              contentDescription = null,
              tint = FilePalette.DropHighlight,
              modifier = Modifier.size(18.dp),
            )
            val destTitle = (state.location as? PaneLocation.Folder)?.title
              ?: (state.location as? PaneLocation.Category)?.category?.label
              ?: "esta carpeta"
            Text(
              text = "Soltar aquí para ${dragOperationMode.label.lowercase()} a $destTitle",
              style = MaterialTheme.typography.labelLarge,
              color = FilePalette.DropHighlight,
            )
          }
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (state.location) {
          PaneLocation.Home -> {
            HomeDashboard(
              paneId = state.paneId,
              storageStats = storageStats,
              linkedSafFolders = linkedSafFolders,
              dragDropController = dragDropController,
              isSplitMode = isSplitMode,
              hasAllFilesAccess = hasAllFilesAccess,
              hasNotificationPermission = hasNotificationPermission,
              shizukuState = shizukuState,
              androidDataPath = androidDataPath,
              androidObbPath = androidObbPath,
              onRequestAllFilesAccess = onRequestAllFilesAccess,
              onRequestNotificationPermission = onRequestNotificationPermission,
              onOpenAndroidData = onOpenAndroidData,
              onOpenAndroidObb = onOpenAndroidObb,
              onRequestShizuku = onRequestShizuku,
              onOpenShizukuApp = onOpenShizukuApp,
              onOpenCategory = onNavigateCategory,
              onOpenSafFolder = onNavigateSafFolder,
              onUnlinkSafFolder = onUnlinkSafFolder,
              onRequestLinkSafFolder = onRequestLinkSafFolder,
              resolveTargetDirForCategory = resolveTargetDirForCategory,
            )
          }

          PaneLocation.Analyzer -> {
            StorageAnalyzerView(
              stats = storageStats,
              largeFiles = state.largeFiles,
              duplicateGroups = state.duplicateGroups,
              onOpenFile = onOpenItem,
              onTrashItem = { onDeleteItems(listOf(it)) },
            )
          }

          PaneLocation.Category(FileCategory.APPS) -> {
            AppsAndApksBrowser(
              apkItems = state.items,
              installedApps = installedApps,
              searchQuery = state.searchQuery,
              includeSystemApps = includeSystemApps,
              isLoadingApps = isLoadingInstalledApps,
              onToggleIncludeSystem = onToggleIncludeSystemApps,
              onOpenApkInstaller = onInstallApk,
              onLaunchInstalledApp = onLaunchInstalledApp,
              onExportInstalledAppApk = onExportInstalledAppApk,
              onOpenAppSystemSettings = onOpenAppSystemSettings,
            )
          }

          else -> {
            val items = state.visibleItems
            if (state.errorMessage != null && !state.isLoading) {
              ShizukuErrorPlaceholder(
                message = state.errorMessage,
                shizukuState = shizukuState,
                onRequestShizuku = onRequestShizuku,
                onOpenShizukuApp = onOpenShizukuApp,
                onRetry = onRetryRefresh,
              )
            } else if (items.isEmpty() && !state.isLoading) {
              EmptyFolderPlaceholder(
                isSearch = state.searchQuery.isNotBlank(),
                isTrash = state.location == PaneLocation.Category(FileCategory.TRASH),
              )
            } else if (state.viewMode == ViewMode.LIST) {
              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                  horizontal = if (isSplitMode) 8.dp else 12.dp,
                  vertical = 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                items(items, key = { it.id }) { item ->
                  FileListRow(
                    paneId = state.paneId,
                    item = item,
                    isSelected = item.id in state.selectedIds,
                    isMultiSelect = state.isMultiSelect,
                    isSplitMode = isSplitMode,
                    inTrash = state.location == PaneLocation.Category(FileCategory.TRASH),
                    dragOperationMode = dragOperationMode,
                    dragDropController = dragDropController,
                    selectedItemsProvider = {
                      if (item.id in state.selectedIds) {
                        state.visibleItems.filter { it.id in state.selectedIds }
                      } else {
                        listOf(item)
                      }
                    },
                    onDropCompleted = onDropCompleted,
                    onClick = { onOpenItem(item) },
                    onToggleSelect = { onToggleSelection(item.id) },
                    onRename = { onRequestRename(item) },
                    onCopy = { onCopyItems(listOf(item)) },
                    onCut = { onCutItems(listOf(item)) },
                    onCompress = { onRequestCompress(listOf(item)) },
                    onExtract = { onExtractZip(item) },
                    onToggleFavorite = { onToggleFavorite(item) },
                    onOpenWith = { onOpenWith(item) },
                    onShare = { onShare(item) },
                    onProperties = { onShowProperties(item) },
                    onInspectHex = { onInspectHex(item) },
                    onInstallApk = { onInstallApk(item) },
                    onInspectArchive = { onInspectArchive(item) },
                    onDelete = { onDeleteItems(listOf(item)) },
                    onDeletePermanently = { onDeletePermanently(listOf(item)) },
                    onRestore = { onRestoreItems(listOf(item)) },
                  )
                }
              }
            } else {
              BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cols = if (maxWidth >= 540.dp) 4 else if (maxWidth >= 340.dp) 3 else 2
                LazyVerticalGrid(
                  columns = GridCells.Fixed(cols),
                  modifier = Modifier.fillMaxSize(),
                  contentPadding = PaddingValues(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(items, key = { it.id }) { item ->
                    FileGridCard(
                      paneId = state.paneId,
                      item = item,
                      isSelected = item.id in state.selectedIds,
                      isMultiSelect = state.isMultiSelect,
                      isSplitMode = isSplitMode,
                      inTrash = state.location == PaneLocation.Category(FileCategory.TRASH),
                      dragOperationMode = dragOperationMode,
                      dragDropController = dragDropController,
                      selectedItemsProvider = {
                        if (item.id in state.selectedIds) {
                          state.visibleItems.filter { it.id in state.selectedIds }
                        } else {
                          listOf(item)
                        }
                      },
                      onDropCompleted = onDropCompleted,
                      onClick = { onOpenItem(item) },
                      onToggleSelect = { onToggleSelection(item.id) },
                      onRename = { onRequestRename(item) },
                      onCopy = { onCopyItems(listOf(item)) },
                      onCut = { onCutItems(listOf(item)) },
                      onCompress = { onRequestCompress(listOf(item)) },
                      onExtract = { onExtractZip(item) },
                      onToggleFavorite = { onToggleFavorite(item) },
                      onOpenWith = { onOpenWith(item) },
                      onShare = { onShare(item) },
                      onProperties = { onShowProperties(item) },
                      onInspectHex = { onInspectHex(item) },
                      onInstallApk = { onInstallApk(item) },
                      onInspectArchive = { onInspectArchive(item) },
                      onDelete = { onDeleteItems(listOf(item)) },
                      onDeletePermanently = { onDeletePermanently(listOf(item)) },
                      onRestore = { onRestoreItems(listOf(item)) },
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

@Composable
private fun SplitPaneMiniHeader(
  state: PaneUiState,
  isActive: Boolean,
  canCreateHere: Boolean,
  onNavigateHome: () -> Unit,
  onNavigateBack: () -> Unit,
  onRequestCreateMenu: (() -> Unit)?,
  onCloseSplit: (() -> Unit)?,
) {
  val headerBg =
    if (isActive) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }

  val title =
    when (val loc = state.location) {
      PaneLocation.Home -> "Inicio"
      is PaneLocation.Folder -> loc.title
      is PaneLocation.Category -> loc.category.label
      is PaneLocation.SafFolder -> loc.title
      PaneLocation.Analyzer -> "Analizador"
    }

  Surface(color = headerBg, modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (state.canNavigateBack) {
        IconButton(onClick = onNavigateBack, modifier = Modifier.size(34.dp)) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Atrás",
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Surface(
        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        shape = CircleShape,
      ) {
        Text(
          text = state.paneId.label,
          style = MaterialTheme.typography.labelSmall,
          color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surface,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (canCreateHere && onRequestCreateMenu != null) {
        IconButton(
          onClick = onRequestCreateMenu,
          modifier = Modifier
            .size(34.dp)
            .testTag("split_add_${state.paneId.name.lowercase()}"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Nuevo o importar", modifier = Modifier.size(18.dp))
        }
      }
      IconButton(onClick = onNavigateHome, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Rounded.Home, contentDescription = "Ir a Inicio", modifier = Modifier.size(18.dp))
      }
      if (onCloseSplit != null) {
        IconButton(
          onClick = onCloseSplit,
          modifier = Modifier
            .size(34.dp)
            .testTag("close_split_${state.paneId.name.lowercase()}"),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Maximizar esta ventana", modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

@Composable
private fun PaneBreadcrumbAndTools(
  state: PaneUiState,
  isSplitMode: Boolean,
  rootStoragePath: String,
  canPaste: Boolean,
  onNavigateHome: () -> Unit,
  onNavigateBack: () -> Unit,
  onNavigateBreadcrumbFolder: (String, String) -> Unit,
  onToggleSearch: () -> Unit,
  onUpdateSearch: (String) -> Unit,
  onSetSort: (SortField) -> Unit,
  onToggleViewMode: () -> Unit,
  onPaste: () -> Unit,
  onEmptyTrash: () -> Unit,
) {
  var showSortMenu by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!isSplitMode) {
        IconButton(onClick = onNavigateBack, modifier = Modifier.size(40.dp)) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
        }
      }

      // Breadcrumb strip
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = onNavigateHome,
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Icon(Icons.Rounded.Home, contentDescription = "Inicio", modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Inicio", style = MaterialTheme.typography.labelLarge)
        }

        when (val loc = state.location) {
          is PaneLocation.Folder -> {
            val segments = buildFolderBreadcrumbs(loc.path, rootStoragePath)
            segments.forEach { (segPath, segName) ->
              Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              TextButton(
                onClick = { onNavigateBreadcrumbFolder(segPath, segName) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Text(
                  text = segName,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (segPath == loc.path) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                )
              }
            }
          }

          is PaneLocation.Category -> {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = loc.category.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp),
            )
          }

          is PaneLocation.SafFolder -> {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = loc.title,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp),
            )
          }

          else -> Unit
        }
      }

      if (canPaste) {
        IconButton(onClick = onPaste, modifier = Modifier.size(38.dp)) {
          Icon(
            Icons.Rounded.ContentPaste,
            contentDescription = "Pegar aquí",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (state.location == PaneLocation.Category(FileCategory.TRASH) && state.items.isNotEmpty()) {
        IconButton(onClick = onEmptyTrash, modifier = Modifier.size(38.dp)) {
          Icon(
            Icons.Rounded.DeleteSweep,
            contentDescription = "Vaciar papelera",
            tint = FilePalette.Trash,
          )
        }
      }

      IconButton(onClick = onToggleSearch, modifier = Modifier.size(38.dp)) {
        Icon(
          Icons.Rounded.Search,
          contentDescription = "Buscar",
          tint = if (state.isSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Box {
        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(38.dp)) {
          Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Ordenar")
        }
        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
          SortField.entries.forEach { field ->
            val selected = state.sortField == field
            DropdownMenuItem(
              text = {
                val arrow = if (selected) if (state.sortOrder == com.example.data.SortOrder.ASC) " ↑" else " ↓" else ""
                Text("${field.label}$arrow")
              },
              onClick = {
                onSetSort(field)
                showSortMenu = false
              },
            )
          }
        }
      }

      IconButton(onClick = onToggleViewMode, modifier = Modifier.size(38.dp)) {
        Icon(
          imageVector = if (state.viewMode == ViewMode.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
          contentDescription = "Cambiar vista",
        )
      }
    }

    AnimatedVisibility(visible = state.isSearchActive) {
      OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onUpdateSearch,
        placeholder = { Text("Filtrar archivos en esta vista...") },
        singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = onToggleSearch) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda")
          }
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

@Composable
private fun MultiSelectActionBar(
  count: Int,
  inTrash: Boolean,
  onSelectAll: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onBatchRename: () -> Unit,
  onCompress: () -> Unit,
  onRestore: () -> Unit,
  onDelete: () -> Unit,
  onClear: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onClear, modifier = Modifier.size(38.dp)) {
        Icon(Icons.Rounded.Close, contentDescription = "Cancelar selección")
      }
      Text(
        text = "$count sel.",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onSelectAll, modifier = Modifier.size(38.dp)) {
        Icon(Icons.Rounded.SelectAll, contentDescription = "Seleccionar todo")
      }
      if (inTrash) {
        IconButton(onClick = onRestore, modifier = Modifier.size(38.dp)) {
          Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restaurar")
        }
      } else {
        IconButton(onClick = onCopy, modifier = Modifier.size(38.dp)) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar")
        }
        IconButton(onClick = onCut, modifier = Modifier.size(38.dp)) {
          Icon(Icons.Rounded.ContentCut, contentDescription = "Cortar")
        }
        if (count >= 2) {
          IconButton(onClick = onBatchRename, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Renombrado múltiple")
          }
        }
        IconButton(onClick = onCompress, modifier = Modifier.size(38.dp)) {
          Icon(Icons.Rounded.FolderZip, contentDescription = "Comprimir")
        }
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
        Icon(Icons.Rounded.Delete, contentDescription = "Eliminar", tint = FilePalette.Trash)
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
  paneId: PaneId,
  item: FileItem,
  isSelected: Boolean,
  isMultiSelect: Boolean,
  isSplitMode: Boolean,
  inTrash: Boolean,
  dragOperationMode: DragOperationMode,
  dragDropController: DragDropController,
  selectedItemsProvider: () -> List<FileItem>,
  onDropCompleted: () -> Unit,
  onClick: () -> Unit,
  onToggleSelect: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onCompress: () -> Unit,
  onExtract: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  onInspectHex: () -> Unit,
  onInstallApk: () -> Unit,
  onInspectArchive: () -> Unit,
  onDelete: () -> Unit,
  onDeletePermanently: () -> Unit,
  onRestore: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var showMenu by remember { mutableStateOf(false) }
  var rowRootOffset by remember { mutableStateOf(Offset.Zero) }
  var handleRootOffset by remember { mutableStateOf(Offset.Zero) }

  val folderTargetId = "folder_${paneId.name}_${item.id}"
  val isFolderDropTarget = item.isDirectory && !item.isSafUri && !inTrash
  val isDropHovered =
    isFolderDropTarget &&
      dragDropController.activeSession != null &&
      dragDropController.hoveredTarget?.id == folderTargetId

  if (isFolderDropTarget) {
    DisposableEffect(folderTargetId) {
      onDispose { dragDropController.unregisterFolderTarget(folderTargetId) }
    }
  }

  val containerColor by animateColorAsState(
    targetValue =
      when {
        isDropHovered -> FilePalette.DropHighlight.copy(alpha = 0.16f)
        isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surface
      },
    label = "rowBg",
  )

  val borderColor =
    when {
      isDropHovered -> FilePalette.DropHighlight
      isSelected -> MaterialTheme.colorScheme.secondary
      else -> MaterialTheme.colorScheme.outlineVariant
    }

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(if (isDropHovered || isSelected) 1.5.dp else 1.dp, borderColor),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("file_row_${paneId.name.lowercase()}_${item.name}")
      .onGloballyPositioned { coords ->
        rowRootOffset = coords.positionInRoot()
        if (isFolderDropTarget) {
          dragDropController.registerFolderTarget(
            DropTarget.FolderTarget(
              id = folderTargetId,
              paneId = paneId,
              folderPath = item.path,
              label = item.name,
              bounds = coords.boundsInRoot(),
            )
          )
        }
      }
      .pointerInput(item.id, paneId, dragOperationMode) {
        if (!inTrash) {
          detectDragGesturesAfterLongPress(
            onDragStart = { localOffset ->
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              dragDropController.startDrag(
                sourcePaneId = paneId,
                items = selectedItemsProvider(),
                startPositionInRoot = rowRootOffset + localOffset,
                mode = dragOperationMode,
              )
            },
            onDrag = { change, _ ->
              change.consume()
              dragDropController.updateDrag(rowRootOffset + change.position)
            },
            onDragEnd = { onDropCompleted() },
            onDragCancel = { dragDropController.cancelDrag() },
          )
        }
      }
      .combinedClickable(
        onClick = onClick,
        onLongClick = {
          if (inTrash) onToggleSelect()
        },
      ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(
          horizontal = if (isSplitMode) 8.dp else 12.dp,
          vertical = if (isSplitMode) 8.dp else 10.dp,
        ),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isMultiSelect) {
        Checkbox(
          checked = isSelected,
          onCheckedChange = { onToggleSelect() },
          modifier = Modifier.size(34.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
      }

      FileIconBadge(item = item, size = if (isSplitMode) 36.dp else 44.dp)

      Spacer(modifier = Modifier.width(if (isSplitMode) 8.dp else 12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = item.name,
            style = if (isSplitMode) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (item.isFavorite) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
              Icons.Rounded.Star,
              contentDescription = "Favorito",
              tint = FilePalette.Favorites,
              modifier = Modifier.size(14.dp),
            )
          }
        }
        val subtitle =
          if (isDropHovered) {
            "Soltar aquí para ${dragOperationMode.label.lowercase()}"
          } else if (item.isDirectory) {
            "${item.childCount} elementos · ${FileFormatters.formatShortDate(item.lastModified)}"
          } else {
            "${FileFormatters.formatSize(item.sizeBytes)} · ${FileFormatters.formatShortDate(item.lastModified)}"
          }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (isDropHovered) FilePalette.DropHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (isSplitMode && !inTrash) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .onGloballyPositioned { handleRootOffset = it.positionInRoot() }
            .pointerInput(item.id, paneId, dragOperationMode) {
              detectDragGestures(
                onDragStart = { localOffset ->
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  dragDropController.startDrag(
                    sourcePaneId = paneId,
                    items = selectedItemsProvider(),
                    startPositionInRoot = handleRootOffset + localOffset,
                    mode = dragOperationMode,
                  )
                },
                onDrag = { change, _ ->
                  change.consume()
                  dragDropController.updateDrag(handleRootOffset + change.position)
                },
                onDragEnd = { onDropCompleted() },
                onDragCancel = { dragDropController.cancelDrag() },
              )
            },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.DragIndicator,
            contentDescription = "Arrastrar archivo",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Box {
        IconButton(
          onClick = { showMenu = true },
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            Icons.Rounded.MoreVert,
            contentDescription = "Opciones de ${item.name}",
            modifier = Modifier.size(20.dp),
          )
        }
        FileItemDropdownMenu(
          expanded = showMenu,
          item = item,
          inTrash = inTrash,
          onDismiss = { showMenu = false },
          onSelect = onToggleSelect,
          onRename = onRename,
          onCopy = onCopy,
          onCut = onCut,
          onCompress = onCompress,
          onExtract = onExtract,
          onToggleFavorite = onToggleFavorite,
          onOpenWith = onOpenWith,
          onShare = onShare,
          onProperties = onProperties,
          onInspectHex = onInspectHex,
          onInstallApk = onInstallApk,
          onInspectArchive = onInspectArchive,
          onDelete = onDelete,
          onDeletePermanently = onDeletePermanently,
          onRestore = onRestore,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
  paneId: PaneId,
  item: FileItem,
  isSelected: Boolean,
  isMultiSelect: Boolean,
  isSplitMode: Boolean,
  inTrash: Boolean,
  dragOperationMode: DragOperationMode,
  dragDropController: DragDropController,
  selectedItemsProvider: () -> List<FileItem>,
  onDropCompleted: () -> Unit,
  onClick: () -> Unit,
  onToggleSelect: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onCompress: () -> Unit,
  onExtract: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  onInspectHex: () -> Unit,
  onInstallApk: () -> Unit,
  onInspectArchive: () -> Unit,
  onDelete: () -> Unit,
  onDeletePermanently: () -> Unit,
  onRestore: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var showMenu by remember { mutableStateOf(false) }
  var cardRootOffset by remember { mutableStateOf(Offset.Zero) }

  val folderTargetId = "folder_${paneId.name}_${item.id}"
  val isFolderDropTarget = item.isDirectory && !item.isSafUri && !inTrash
  val isDropHovered =
    isFolderDropTarget &&
      dragDropController.activeSession != null &&
      dragDropController.hoveredTarget?.id == folderTargetId

  if (isFolderDropTarget) {
    DisposableEffect(folderTargetId) {
      onDispose { dragDropController.unregisterFolderTarget(folderTargetId) }
    }
  }

  Surface(
    color =
      when {
        isDropHovered -> FilePalette.DropHighlight.copy(alpha = 0.16f)
        isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surface
      },
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(
      width = if (isDropHovered || isSelected) 1.5.dp else 1.dp,
      color =
        when {
          isDropHovered -> FilePalette.DropHighlight
          isSelected -> MaterialTheme.colorScheme.secondary
          else -> MaterialTheme.colorScheme.outlineVariant
        },
    ),
    modifier = Modifier
      .fillMaxWidth()
      .onGloballyPositioned { coords ->
        cardRootOffset = coords.positionInRoot()
        if (isFolderDropTarget) {
          dragDropController.registerFolderTarget(
            DropTarget.FolderTarget(
              id = folderTargetId,
              paneId = paneId,
              folderPath = item.path,
              label = item.name,
              bounds = coords.boundsInRoot(),
            )
          )
        }
      }
      .pointerInput(item.id, paneId, dragOperationMode) {
        if (!inTrash) {
          detectDragGesturesAfterLongPress(
            onDragStart = { localOffset ->
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              dragDropController.startDrag(
                sourcePaneId = paneId,
                items = selectedItemsProvider(),
                startPositionInRoot = cardRootOffset + localOffset,
                mode = dragOperationMode,
              )
            },
            onDrag = { change, _ ->
              change.consume()
              dragDropController.updateDrag(cardRootOffset + change.position)
            },
            onDragEnd = { onDropCompleted() },
            onDragCancel = { dragDropController.cancelDrag() },
          )
        }
      }
      .combinedClickable(
        onClick = onClick,
        onLongClick = { if (inTrash) onToggleSelect() },
      ),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isMultiSelect) {
          IconButton(onClick = onToggleSelect, modifier = Modifier.size(26.dp)) {
            Icon(
              imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
              contentDescription = "Seleccionar",
              tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        } else if (item.isFavorite) {
          Icon(
            Icons.Rounded.Star,
            contentDescription = null,
            tint = FilePalette.Favorites,
            modifier = Modifier.size(16.dp),
          )
        } else {
          Spacer(modifier = Modifier.size(16.dp))
        }

        Box {
          IconButton(onClick = { showMenu = true }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", modifier = Modifier.size(18.dp))
          }
          FileItemDropdownMenu(
            expanded = showMenu,
            item = item,
            inTrash = inTrash,
            onDismiss = { showMenu = false },
            onSelect = onToggleSelect,
            onRename = onRename,
            onCopy = onCopy,
            onCut = onCut,
            onCompress = onCompress,
            onExtract = onExtract,
            onToggleFavorite = onToggleFavorite,
            onOpenWith = onOpenWith,
            onShare = onShare,
            onProperties = onProperties,
            onInspectHex = onInspectHex,
            onInstallApk = onInstallApk,
            onInspectArchive = onInspectArchive,
            onDelete = onDelete,
            onDeletePermanently = onDeletePermanently,
            onRestore = onRestore,
          )
        }
      }

      FileIconBadge(item = item, size = if (isSplitMode) 42.dp else 52.dp)

      Text(
        text = item.name,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = if (item.isDirectory) "${item.childCount} el." else FileFormatters.formatSize(item.sizeBytes),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun FileItemDropdownMenu(
  expanded: Boolean,
  item: FileItem,
  inTrash: Boolean,
  onDismiss: () -> Unit,
  onSelect: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onCut: () -> Unit,
  onCompress: () -> Unit,
  onExtract: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenWith: () -> Unit,
  onShare: () -> Unit,
  onProperties: () -> Unit,
  onInspectHex: () -> Unit,
  onInstallApk: () -> Unit,
  onInspectArchive: () -> Unit,
  onDelete: () -> Unit,
  onDeletePermanently: () -> Unit,
  onRestore: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    if (inTrash) {
      DropdownMenuItem(
        text = { Text("Restaurar") },
        leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
        onClick = {
          onDismiss()
          onRestore()
        },
      )
      DropdownMenuItem(
        text = { Text("Eliminar definitivamente") },
        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = FilePalette.Trash) },
        onClick = {
          onDismiss()
          onDelete()
        },
      )
    } else {
      if (!item.isDirectory && item.fileType == FileType.APK && item.extension in setOf("apk", "apks")) {
        DropdownMenuItem(
          text = { Text("Instalar APK") },
          leadingIcon = { Icon(Icons.Rounded.InstallMobile, contentDescription = null, tint = FilePalette.Apk) },
          onClick = {
            onDismiss()
            onInstallApk()
          },
        )
        DropdownMenuItem(
          text = { Text("Explorar contenido del APK") },
          leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
          onClick = {
            onDismiss()
            onInspectArchive()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Seleccionar") },
        leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
        onClick = {
          onDismiss()
          onSelect()
        },
      )
      if (!item.isSafUri) {
        DropdownMenuItem(
          text = { Text("Renombrar") },
          onClick = {
            onDismiss()
            onRename()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Copiar") },
        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
        onClick = {
          onDismiss()
          onCopy()
        },
      )
      if (!item.isSafUri) {
        DropdownMenuItem(
          text = { Text("Cortar") },
          leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
          onClick = {
            onDismiss()
            onCut()
          },
        )
        DropdownMenuItem(
          text = { Text("Comprimir en ZIP") },
          leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
          onClick = {
            onDismiss()
            onCompress()
          },
        )
        if (item.extension == "zip") {
          DropdownMenuItem(
            text = { Text("Extraer ZIP aquí") },
            onClick = {
              onDismiss()
              onExtract()
            },
          )
        }
      }
      DropdownMenuItem(
        text = { Text(if (item.isFavorite) "Quitar de favoritos" else "Añadir a favoritos") },
        leadingIcon = {
          Icon(
            if (item.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = null,
            tint = FilePalette.Favorites,
          )
        },
        onClick = {
          onDismiss()
          onToggleFavorite()
        },
      )
      if (!item.isDirectory) {
        DropdownMenuItem(
          text = { Text("Abrir con...") },
          onClick = {
            onDismiss()
            onOpenWith()
          },
        )
        DropdownMenuItem(
          text = { Text("Compartir") },
          onClick = {
            onDismiss()
            onShare()
          },
        )
        DropdownMenuItem(
          text = { Text("Inspector binario (Hex)") },
          onClick = {
            onDismiss()
            onInspectHex()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Propiedades y hashes") },
        onClick = {
          onDismiss()
          onProperties()
        },
      )
      if (!item.isSafUri) {
        DropdownMenuItem(
          text = { Text("Mover a papelera") },
          leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = FilePalette.Trash) },
          onClick = {
            onDismiss()
            onDelete()
          },
        )
        if (item.isShizukuPath) {
          DropdownMenuItem(
            text = { Text("Eliminar definitivo") },
            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = FilePalette.Trash) },
            onClick = {
              onDismiss()
              onDeletePermanently()
            },
          )
        }
      }
    }
  }
}

@Composable
private fun ShizukuErrorPlaceholder(
  message: String,
  shizukuState: ShizukuState,
  onRequestShizuku: () -> Unit,
  onOpenShizukuApp: () -> Unit,
  onRetry: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.FolderOpen,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(54.dp),
      )
      Text(
        text = "Acceso con Shizuku requerido",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onRetry) {
          Text("Reintentar")
        }
        if (shizukuState.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) {
          androidx.compose.material3.Button(onClick = onRequestShizuku) {
            Text("Autorizar Shizuku")
          }
        } else {
          androidx.compose.material3.Button(onClick = onOpenShizukuApp) {
            Text("Abrir Shizuku")
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyFolderPlaceholder(
  isSearch: Boolean,
  isTrash: Boolean,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (isTrash) Icons.Rounded.Delete else Icons.Rounded.FolderOpen,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.size(56.dp),
      )
      Text(
        text =
          when {
            isSearch -> "Sin coincidencias"
            isTrash -> "La papelera está vacía"
            else -> "Carpeta vacía"
          },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text =
          when {
            isSearch -> "Prueba con otro término de búsqueda."
            isTrash -> "Los archivos eliminados aparecerán aquí para poder restaurarlos."
            else -> "Usa el botón + para crear carpetas, notas o importar archivos, o arrastra archivos desde otra ventana."
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
      )
    }
  }
}

private fun buildFolderBreadcrumbs(
  fullPath: String,
  rootPath: String,
): List<Pair<String, String>> {
  val normFull = fullPath.replace('\\', '/').trimEnd('/')
  val dataMarker = "/Android/data"
  val obbMarker = "/Android/obb"
  val anchorInfo: Pair<String, String>? =
    when {
      normFull.contains(dataMarker, ignoreCase = true) -> {
        val idx = normFull.lowercase().indexOf(dataMarker.lowercase())
        normFull.substring(0, idx + dataMarker.length) to "Android/data"
      }
      normFull.contains(obbMarker, ignoreCase = true) -> {
        val idx = normFull.lowercase().indexOf(obbMarker.lowercase())
        normFull.substring(0, idx + obbMarker.length) to "Android/obb"
      }
      else -> null
    }
  if (anchorInfo != null) {
    val (anchorPath, anchorLabel) = anchorInfo
    val result = mutableListOf(anchorPath to anchorLabel)
    val rel = normFull.removePrefix(anchorPath).trimStart('/')
    if (rel.isNotEmpty()) {
      var running = anchorPath
      rel.split('/').forEach { seg ->
        running = "$running/$seg"
        result.add(running to seg)
      }
    }
    return result
  }

  val rootFile = File(rootPath)
  val currentFile = File(fullPath)
  if (!fullPath.startsWith(rootPath)) {
    return listOf(fullPath to currentFile.name.ifEmpty { "Carpeta" })
  }
  val rel = fullPath.removePrefix(rootPath).trimStart(File.separatorChar)
  val result = mutableListOf(rootFile.absolutePath to "Almacenamiento")
  if (rel.isNotEmpty()) {
    var running = rootFile
    rel.split(File.separatorChar).forEach { seg ->
      running = File(running, seg)
      result.add(running.absolutePath to seg)
    }
  }
  return result
}
