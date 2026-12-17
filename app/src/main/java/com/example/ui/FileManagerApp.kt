package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ApkInstallStatus
import com.example.data.FileCategory
import com.example.data.FileItem
import com.example.ui.components.ApkInstallerScreen
import com.example.ui.components.AudioPlayerScreen
import com.example.ui.components.BatchRenameSheet
import com.example.ui.components.ConflictResolutionSheet
import com.example.ui.components.CreateFileSheet
import com.example.ui.components.CsvTableViewerScreen
import com.example.ui.components.DragDropOverlay
import com.example.ui.components.DualPaneContainer
import com.example.ui.components.FilePaneContent
import com.example.ui.components.FontPreviewScreen
import com.example.ui.components.GlobalSearchScreen
import com.example.ui.components.HexViewerScreen
import com.example.ui.components.ImagePreviewScreen
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.components.PdfViewerEditorScreen
import com.example.ui.components.PropertiesScreen
import com.example.ui.components.SettingsScreen
import com.example.ui.components.ShizukuSetupSheet
import com.example.ui.components.TextInputSheet
import com.example.ui.components.TextViewerEditorScreen
import com.example.ui.components.VideoPlayerScreen
import com.example.ui.components.ZipInspectorScreen
import com.example.ui.state.PaneId
import com.example.ui.state.PaneLocation
import com.example.ui.state.PaneUiState
import com.example.ui.theme.FilePalette
import com.example.ui.viewmodel.FileManagerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerApp(
  viewModel: FileManagerViewModel,
) {
  val pane1 by viewModel.pane1.collectAsStateWithLifecycle()
  val pane2 by viewModel.pane2.collectAsStateWithLifecycle()
  val activePaneId by viewModel.activePaneId.collectAsStateWithLifecycle()
  val isSplitMode by viewModel.isSplitMode.collectAsStateWithLifecycle()
  val splitRatio by viewModel.splitRatio.collectAsStateWithLifecycle()
  val splitOrientation by viewModel.splitOrientation.collectAsStateWithLifecycle()
  val dragMode by viewModel.dragOperationMode.collectAsStateWithLifecycle()
  val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
  val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
  val linkedSafFolders by viewModel.linkedSafFolders.collectAsStateWithLifecycle()
  val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
  val showHidden by viewModel.showHiddenFiles.collectAsStateWithLifecycle()
  val hasAllFilesAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
  val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
  val canRequestPackageInstalls by viewModel.canRequestPackageInstalls.collectAsStateWithLifecycle()
  val shizukuState by viewModel.shizukuState.collectAsStateWithLifecycle()

  val apkInstallerInfo by viewModel.apkInstallerInfo.collectAsStateWithLifecycle()
  val apkInstallStatus by viewModel.apkInstallStatus.collectAsStateWithLifecycle()
  val previewTextItem by viewModel.previewTextItem.collectAsStateWithLifecycle()
  val previewImageItem by viewModel.previewImageItem.collectAsStateWithLifecycle()
  val previewPdfItem by viewModel.previewPdfItem.collectAsStateWithLifecycle()
  val isSavingPdf by viewModel.isSavingPdf.collectAsStateWithLifecycle()
  val pdfSaveVersion by viewModel.pdfSaveVersion.collectAsStateWithLifecycle()
  val audioPlaybackState by viewModel.audioPlaybackState.collectAsStateWithLifecycle()
  val isAudioPlayerExpanded by viewModel.isAudioPlayerExpanded.collectAsStateWithLifecycle()
  val playlists by viewModel.playlists.collectAsStateWithLifecycle()
  val playbackHistory by viewModel.playbackHistory.collectAsStateWithLifecycle()
  val autoFetchCoverArt by viewModel.autoFetchCoverArt.collectAsStateWithLifecycle()
  val autoFetchLyrics by viewModel.autoFetchLyrics.collectAsStateWithLifecycle()
  val previewVideoItem by viewModel.previewVideoItem.collectAsStateWithLifecycle()
  val previewCsvItem by viewModel.previewCsvItem.collectAsStateWithLifecycle()
  val previewFontItem by viewModel.previewFontItem.collectAsStateWithLifecycle()
  val previewZipItem by viewModel.previewZipItem.collectAsStateWithLifecycle()
  val previewHexItem by viewModel.previewHexItem.collectAsStateWithLifecycle()
  val propertiesItem by viewModel.propertiesItem.collectAsStateWithLifecycle()
  val propertiesHashes by viewModel.propertiesHashes.collectAsStateWithLifecycle()
  val isComputingHashes by viewModel.isComputingHashes.collectAsStateWithLifecycle()
  val globalSearchResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
  val pendingConflict by viewModel.pendingConflict.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  var overlayRootOffset by remember { mutableStateOf(Offset.Zero) }
  var hasRequestedNotifOnLaunch by rememberSaveable { mutableStateOf(false) }

  // Modal sheet & overlay states
  var createMenuPane by remember { mutableStateOf<PaneId?>(null) }
  var showCreateFolderForPane by remember { mutableStateOf<PaneId?>(null) }
  var showCreateFileForPane by remember { mutableStateOf<PaneId?>(null) }
  var showCreatePdfForPane by remember { mutableStateOf<PaneId?>(null) }
  var renameTarget by remember { mutableStateOf<FileItem?>(null) }
  var batchRenameTarget by remember { mutableStateOf<Pair<PaneId, List<FileItem>>?>(null) }
  var compressTarget by remember { mutableStateOf<Pair<PaneId, List<FileItem>>?>(null) }
  var showGlobalSearch by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showShizukuSheet by remember { mutableStateOf(false) }
  var pendingImportPane by remember { mutableStateOf(PaneId.PRIMARY) }

  // Permission launchers
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
      viewModel.refreshPermissionStates()
    }

  val allFilesAccessLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      viewModel.refreshPermissionStates()
    }

  val apkConfirmLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) {
      viewModel.refreshPermissionStates()
    }

  val requestUnknownSourcesPermission: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      )
      runCatching {
        allFilesAccessLauncher.launch(intent)
      }
    }
  }

  // Zero-permission PickVisualMedia & SAF launchers
  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris: List<Uri> ->
      if (uris.isNotEmpty()) {
        viewModel.importUris(pendingImportPane, uris)
      }
    }

  val documentPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
      if (uris.isNotEmpty()) {
        viewModel.importUris(pendingImportPane, uris)
      }
    }

  val folderTreeLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
      if (treeUri != null) {
        viewModel.linkSafTree(treeUri)
      }
    }

  val requestAllFilesAccess: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val appIntent = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      )
      runCatching {
        allFilesAccessLauncher.launch(appIntent)
      }.onFailure {
        runCatching {
          allFilesAccessLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
      }
    } else {
      folderTreeLauncher.launch(null)
    }
  }

  val requestNotifications: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      viewModel.refreshPermissionStates()
    }
  }

  val openShizukuAppDirect: () -> Unit = {
    val intent = viewModel.getShizukuLaunchIntent()
    if (intent != null) {
      runCatching { context.startActivity(intent) }.onFailure { showShizukuSheet = true }
    } else {
      showShizukuSheet = true
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionStates()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      !hasRequestedNotifOnLaunch &&
      !hasNotificationPermission
    ) {
      hasRequestedNotifOnLaunch = true
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.apkConfirmIntentEvents.collect { confirmIntent ->
      runCatching {
        apkConfirmLauncher.launch(confirmIntent)
      }.onFailure {
        // Fallback if confirmation intent cannot be launched via ActivityResultLauncher
        runCatching {
          confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(confirmIntent)
        }
      }
    }
  }

  LaunchedEffect(Unit) {
    viewModel.snackbarEvents.collect { event ->
      snackbarHostState.currentSnackbarData?.dismiss()
      val result =
        snackbarHostState.showSnackbar(
          message = event.message,
          actionLabel = if (event.undoAction != null) "Deshacer" else null,
          duration = SnackbarDuration.Short,
        )
      if (result == SnackbarResult.ActionPerformed && event.undoAction != null) {
        viewModel.undo(event.undoAction)
      }
    }
  }

  val activePaneState = if (activePaneId == PaneId.PRIMARY) pane1 else pane2
  BackHandler(enabled = activePaneState.canNavigateBack || isSplitMode) {
    val handled = viewModel.navigateBack(activePaneId)
    if (!handled && isSplitMode) {
      viewModel.toggleSplitMode()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .onGloballyPositioned { overlayRootOffset = it.positionInRoot() },
  ) {
    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(34.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(FilePalette.MainStorage.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Folder,
                  contentDescription = null,
                  tint = FilePalette.MainStorage,
                  modifier = Modifier.size(22.dp),
                )
              }
              Text(
                text = "Gestor de archivos +",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          actions = {
            Surface(
              onClick = { viewModel.toggleSplitMode() },
              color =
                if (isSplitMode) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondaryContainer,
              shape = CircleShape,
              modifier = Modifier
                .padding(end = 4.dp)
                .testTag("toggle_split_mode_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = if (isSplitMode) Icons.Rounded.Close else Icons.Rounded.Splitscreen,
                  contentDescription = "Multiventana",
                  tint =
                    if (isSplitMode) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (isSplitMode) "Salir dual" else "Multiventana",
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (isSplitMode) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }

            IconButton(
              onClick = { showGlobalSearch = true },
              modifier = Modifier.testTag("global_search_button"),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = "Búsqueda global")
            }

            IconButton(
              onClick = { showSettingsDialog = true },
              modifier = Modifier.testTag("settings_button"),
            ) {
              Icon(Icons.Rounded.Settings, contentDescription = "Ajustes")
            }
          },
        )
      },
      floatingActionButton = {
        val canCreateSingle =
          !isSplitMode && viewModel.resolveTargetDirForLocation(pane1.location) != null
        if (canCreateSingle) {
          Box {
            FloatingActionButton(
              onClick = { createMenuPane = PaneId.PRIMARY },
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.testTag("fab_create_menu"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "Crear o importar")
            }
            CreateAndImportDropdown(
              expanded = createMenuPane == PaneId.PRIMARY,
              onDismiss = { createMenuPane = null },
              onNewFolder = { showCreateFolderForPane = PaneId.PRIMARY },
              onNewFile = { showCreateFileForPane = PaneId.PRIMARY },
              onNewPdf = { showCreatePdfForPane = PaneId.PRIMARY },
              onImportMedia = {
                pendingImportPane = PaneId.PRIMARY
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
              },
              onImportDocs = {
                pendingImportPane = PaneId.PRIMARY
                documentPickerLauncher.launch(arrayOf("*/*"))
              },
            )
          }
        }
      },
      bottomBar = {
        if (audioPlaybackState.currentItem != null && !isAudioPlayerExpanded) {
          MiniAudioPlayerBar(
            state = audioPlaybackState,
            onExpand = { viewModel.expandAudioPlayer() },
            onTogglePlayPause = { viewModel.toggleAudioPlayPause() },
            onNext = { viewModel.skipToNextAudio() },
            onDismiss = { viewModel.dismissAudioMiniPlayer() },
          )
        }
      },
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (isSplitMode) {
          DualPaneContainer(
            splitRatio = splitRatio,
            splitOrientation = splitOrientation,
            dragOperationMode = dragMode,
            onUpdateSplitRatio = { viewModel.updateSplitRatio(it) },
            onToggleDragOperationMode = { viewModel.toggleDragOperationMode() },
            onSwapPanes = { viewModel.swapPanes() },
            onCycleOrientation = { viewModel.cycleSplitOrientation() },
            pane1Content = { mod ->
              Box(modifier = mod) {
                RenderPane(
                  paneState = pane1,
                  isActive = activePaneId == PaneId.PRIMARY,
                  isSplitMode = true,
                  viewModel = viewModel,
                  storageStats = storageStats,
                  linkedSafFolders = linkedSafFolders,
                  clipboard = clipboard,
                  dragMode = dragMode,
                  hasAllFilesAccess = hasAllFilesAccess,
                  hasNotificationPermission = hasNotificationPermission,
                  shizukuState = shizukuState,
                  onRequestAllFilesAccess = requestAllFilesAccess,
                  onRequestNotificationPermission = requestNotifications,
                  onOpenShizukuApp = { showShizukuSheet = true },
                  onRequestLinkSafFolder = { folderTreeLauncher.launch(null) },
                  onRequestRename = { renameTarget = it },
                  onRequestBatchRename = { batchRenameTarget = PaneId.PRIMARY to it },
                  onRequestCompress = { compressTarget = PaneId.PRIMARY to it },
                  onRequestCreateMenu = { createMenuPane = PaneId.PRIMARY },
                  onCloseSplitKeepThis = { viewModel.closeSplitKeepingPane(PaneId.PRIMARY) },
                )
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 12.dp)) {
                  CreateAndImportDropdown(
                    expanded = createMenuPane == PaneId.PRIMARY,
                    onDismiss = { createMenuPane = null },
                    onNewFolder = { showCreateFolderForPane = PaneId.PRIMARY },
                    onNewFile = { showCreateFileForPane = PaneId.PRIMARY },
                    onNewPdf = { showCreatePdfForPane = PaneId.PRIMARY },
                    onImportMedia = {
                      pendingImportPane = PaneId.PRIMARY
                      photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                      )
                    },
                    onImportDocs = {
                      pendingImportPane = PaneId.PRIMARY
                      documentPickerLauncher.launch(arrayOf("*/*"))
                    },
                  )
                }
              }
            },
            pane2Content = { mod ->
              Box(modifier = mod) {
                RenderPane(
                  paneState = pane2,
                  isActive = activePaneId == PaneId.SECONDARY,
                  isSplitMode = true,
                  viewModel = viewModel,
                  storageStats = storageStats,
                  linkedSafFolders = linkedSafFolders,
                  clipboard = clipboard,
                  dragMode = dragMode,
                  hasAllFilesAccess = hasAllFilesAccess,
                  hasNotificationPermission = hasNotificationPermission,
                  shizukuState = shizukuState,
                  onRequestAllFilesAccess = requestAllFilesAccess,
                  onRequestNotificationPermission = requestNotifications,
                  onOpenShizukuApp = { showShizukuSheet = true },
                  onRequestLinkSafFolder = { folderTreeLauncher.launch(null) },
                  onRequestRename = { renameTarget = it },
                  onRequestBatchRename = { batchRenameTarget = PaneId.SECONDARY to it },
                  onRequestCompress = { compressTarget = PaneId.SECONDARY to it },
                  onRequestCreateMenu = { createMenuPane = PaneId.SECONDARY },
                  onCloseSplitKeepThis = { viewModel.closeSplitKeepingPane(PaneId.SECONDARY) },
                )
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 12.dp)) {
                  CreateAndImportDropdown(
                    expanded = createMenuPane == PaneId.SECONDARY,
                    onDismiss = { createMenuPane = null },
                    onNewFolder = { showCreateFolderForPane = PaneId.SECONDARY },
                    onNewFile = { showCreateFileForPane = PaneId.SECONDARY },
                    onNewPdf = { showCreatePdfForPane = PaneId.SECONDARY },
                    onImportMedia = {
                      pendingImportPane = PaneId.SECONDARY
                      photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                      )
                    },
                    onImportDocs = {
                      pendingImportPane = PaneId.SECONDARY
                      documentPickerLauncher.launch(arrayOf("*/*"))
                    },
                  )
                }
              }
            },
          )
        } else {
          RenderPane(
            paneState = pane1,
            isActive = true,
            isSplitMode = false,
            viewModel = viewModel,
            storageStats = storageStats,
            linkedSafFolders = linkedSafFolders,
            clipboard = clipboard,
            dragMode = dragMode,
            hasAllFilesAccess = hasAllFilesAccess,
            hasNotificationPermission = hasNotificationPermission,
            shizukuState = shizukuState,
            onRequestAllFilesAccess = requestAllFilesAccess,
            onRequestNotificationPermission = requestNotifications,
            onOpenShizukuApp = { showShizukuSheet = true },
            onRequestLinkSafFolder = { folderTreeLauncher.launch(null) },
            onRequestRename = { renameTarget = it },
            onRequestBatchRename = { batchRenameTarget = PaneId.PRIMARY to it },
            onRequestCompress = { compressTarget = PaneId.PRIMARY to it },
            onRequestCreateMenu = null,
            onCloseSplitKeepThis = null,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }

    // Floating Drag & Drop Ghost Overlay
    DragDropOverlay(
      controller = viewModel.dragDropController,
      overlayRootOffset = overlayRootOffset,
    )

    // Full-screen pages (replacing floating dialogs)
    if (showGlobalSearch) {
      GlobalSearchScreen(
        results = globalSearchResults,
        onSearch = { q, type -> viewModel.runGlobalSearch(q, type) },
        onSelectResult = { item -> viewModel.openItem(activePaneId, item) },
        onClose = { showGlobalSearch = false },
      )
    }

    if (showSettingsDialog) {
      SettingsScreen(
        themeMode = themeMode,
        showHiddenFiles = showHidden,
        hasAllFilesAccess = hasAllFilesAccess,
        hasNotificationPermission = hasNotificationPermission,
        shizukuState = shizukuState,
        autoFetchCoverArt = autoFetchCoverArt,
        autoFetchLyrics = autoFetchLyrics,
        onSetThemeMode = { viewModel.setThemeMode(it) },
        onSetShowHidden = { viewModel.setShowHiddenFiles(it) },
        onSetAutoFetchCoverArt = { viewModel.setAutoFetchCoverArt(it) },
        onSetAutoFetchLyrics = { viewModel.setAutoFetchLyrics(it) },
        onRequestAllFilesAccess = requestAllFilesAccess,
        onRequestNotificationPermission = requestNotifications,
        onRequestShizuku = { viewModel.requestShizukuAccess() },
        onOpenShizukuApp = openShizukuAppDirect,
        onClose = { showSettingsDialog = false },
      )
    }

    propertiesItem?.let { item ->
      PropertiesScreen(
        item = item,
        hashes = propertiesHashes,
        isComputingHashes = isComputingHashes,
        onComputeHashes = { viewModel.computeHashesForProperties(item) },
        onInspectHex = {
          viewModel.showProperties(null)
          viewModel.openHexInspector(item)
        },
        onClose = { viewModel.showProperties(null) },
      )
    }

    previewTextItem?.let { (item, content) ->
      TextViewerEditorScreen(
        item = item,
        initialContent = content,
        onSave = { updated -> viewModel.saveTextContent(item, updated) },
        onOpenExternal = { viewModel.openWithSystemApp(item) },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeTextPreview() },
      )
    }

    previewImageItem?.let { (item, dimensions) ->
      ImagePreviewScreen(
        item = item,
        dimensions = dimensions,
        onShare = { viewModel.shareItem(item) },
        onOpenExternal = { viewModel.openWithSystemApp(item) },
        onClose = { viewModel.closeImagePreview() },
      )
    }

    previewPdfItem?.let { item ->
      PdfViewerEditorScreen(
        item = item,
        isSaving = isSavingPdf,
        saveVersion = pdfSaveVersion,
        onExportPdf = { pages, overwrite -> viewModel.exportEditedPdf(item, pages, overwrite) },
        onOpenExternal = { viewModel.openWithSystemApp(item) },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closePdfPreview() },
      )
    }

    if (isAudioPlayerExpanded && audioPlaybackState.currentItem != null) {
      val currentAudio = audioPlaybackState.currentItem!!
      AudioPlayerScreen(
        playbackState = audioPlaybackState,
        playlists = playlists,
        playbackHistory = playbackHistory,
        autoFetchCoverArt = autoFetchCoverArt,
        autoFetchLyrics = autoFetchLyrics,
        onSkipToQueueIndex = { viewModel.skipToAudioQueueIndex(it) },
        onTogglePlayPause = { viewModel.toggleAudioPlayPause() },
        onSeekTo = { viewModel.seekAudioTo(it) },
        onPrevious = { viewModel.skipToPreviousAudio() },
        onNext = { viewModel.skipToNextAudio() },
        onCycleSpeed = { viewModel.cycleAudioSpeed() },
        onToggleShuffle = { viewModel.toggleAudioShuffle() },
        onCycleRepeat = { viewModel.cycleAudioRepeat() },
        onOpenExternal = { viewModel.openWithSystemApp(currentAudio) },
        onShare = { viewModel.shareItem(currentAudio) },
        onMinimize = { viewModel.minimizeAudioPlayer() },
        onLoadLrc = { viewModel.loadLyricsForAudio(it) },
        onLoadLrcFileItem = { viewModel.loadLrcFromFileItem(it) },
        onLoadLrcUri = { viewModel.loadLrcFromUri(it) },
        onSaveLrc = { targetItem, content -> viewModel.saveLyricsForAudio(targetItem, content) },
        onAutoLookupOnline = { targetItem, meta, needCover, needLyrics ->
          viewModel.autoLookupOnlineForTrack(targetItem, meta, needCover, needLyrics)
        },
        onSearchOnlineCovers = { title, artist, album, q ->
          viewModel.searchOnlineCovers(title, artist, album, q)
        },
        onApplyOnlineCover = { targetItem, cand, saveToFolder ->
          viewModel.applyOnlineCover(targetItem, cand, saveToFolder)
        },
        onSearchOnlineLyrics = { title, artist, album, durSec, q ->
          viewModel.searchOnlineLyrics(title, artist, album, durSec, q)
        },
        onCacheOnlineLyrics = { targetItem, text, synced, src ->
          viewModel.cacheOnlineLyrics(targetItem, text, synced, src)
        },
        onCreatePlaylist = { name, tracks -> viewModel.createPlaylist(name, tracks) },
        onDeletePlaylist = { viewModel.deletePlaylist(it) },
        onAddTrackToPlaylist = { pid, trk -> viewModel.addTrackToPlaylist(pid, trk) },
        onRemoveTrackFromPlaylist = { viewModel.removeTrackFromPlaylist(it) },
        observePlaylistTracks = { viewModel.observePlaylistTracks(it) },
        onPlayPlaylist = { viewModel.playPlaylist(it) },
        onPlayHistoryEntry = { entry, resume -> viewModel.playHistoryEntry(entry, resume) },
        onClearHistory = { viewModel.clearPlaybackHistory() },
      )
    }

    previewVideoItem?.let { item ->
      VideoPlayerScreen(
        item = item,
        onOpenExternal = { viewModel.openWithSystemApp(item) },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeVideoPreview() },
      )
    }

    previewCsvItem?.let { (item, content) ->
      CsvTableViewerScreen(
        item = item,
        content = content,
        onEditRaw = { viewModel.switchCsvToTextEditor(item, content) },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeCsvPreview() },
      )
    }

    previewFontItem?.let { item ->
      FontPreviewScreen(
        item = item,
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeFontPreview() },
      )
    }

    previewZipItem?.let { (item, entries, apkSummary) ->
      ZipInspectorScreen(
        item = item,
        entries = entries,
        apkSummary = apkSummary,
        onExtractHere =
          if (!item.isSafUri && item.extension in setOf("zip", "jar")) {
            {
              viewModel.extractZipItem(activePaneId, item)
              viewModel.closeZipPreview()
            }
          } else {
            null
          },
        onInstallApk =
          if (item.extension in setOf("apk", "apks")) {
            {
              viewModel.closeZipPreview()
              viewModel.openApkInstaller(item)
            }
          } else {
            null
          },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeZipPreview() },
      )
    }

    apkInstallerInfo?.let { info ->
      ApkInstallerScreen(
        info = info,
        installStatus = apkInstallStatus,
        canRequestPackageInstalls = canRequestPackageInstalls,
        shizukuState = shizukuState,
        canLaunchInstalledApp = viewModel.canLaunchPackage(info.packageName),
        onInstallInApp = { viewModel.startInAppApkInstall() },
        onInstallWithShizuku = { viewModel.startShizukuApkInstall() },
        onRequestInstallPermission = requestUnknownSourcesPermission,
        onLaunchConfirmIntent = { viewModel.launchConfirmIntentManually() },
        onOpenInstalledApp = { viewModel.launchInstalledApp(it) },
        onOpenExternal = { viewModel.openWithSystemApp(info.item) },
        onInspectContents = {
          val target = info.item
          viewModel.closeApkInstaller()
          viewModel.openArchiveInspector(target)
        },
        onShare = { viewModel.shareItem(info.item) },
        onClose = { viewModel.closeApkInstaller() },
      )
    }

    previewHexItem?.let { (item, hexDump) ->
      HexViewerScreen(
        item = item,
        hexDump = hexDump,
        onOpenExternal = { viewModel.openWithSystemApp(item) },
        onShare = { viewModel.shareItem(item) },
        onClose = { viewModel.closeHexPreview() },
      )
    }
  }

  // Bottom sheets for quick inputs & resolutions
  showCreateFolderForPane?.let { targetPane ->
    TextInputSheet(
      title = "Nueva carpeta",
      label = "Nombre de la carpeta",
      initialValue = "",
      confirmLabel = "Crear",
      onConfirm = { name ->
        viewModel.createFolder(targetPane, name)
        showCreateFolderForPane = null
      },
      onDismiss = { showCreateFolderForPane = null },
    )
  }

  showCreateFileForPane?.let { targetPane ->
    CreateFileSheet(
      onConfirm = { name, content ->
        viewModel.createTextFile(targetPane, name, content)
        showCreateFileForPane = null
      },
      onDismiss = { showCreateFileForPane = null },
    )
  }

  showCreatePdfForPane?.let { targetPane ->
    TextInputSheet(
      title = "Nuevo documento PDF",
      label = "Nombre del archivo .pdf",
      initialValue = "Documento.pdf",
      confirmLabel = "Crear y editar",
      onConfirm = { name ->
        viewModel.createBlankPdf(targetPane, name)
        showCreatePdfForPane = null
      },
      onDismiss = { showCreatePdfForPane = null },
    )
  }

  renameTarget?.let { item ->
    TextInputSheet(
      title = "Renombrar",
      label = "Nuevo nombre",
      initialValue = item.name,
      confirmLabel = "Guardar",
      onConfirm = { newName ->
        viewModel.renameItem(item, newName)
        renameTarget = null
      },
      onDismiss = { renameTarget = null },
    )
  }

  compressTarget?.let { (pane, items) ->
    val defaultZipName =
      if (items.size == 1) items.first().name.substringBeforeLast('.')
      else "Archivo_comprimido"
    TextInputSheet(
      title = "Comprimir en ZIP",
      label = "Nombre del archivo .zip",
      initialValue = defaultZipName,
      confirmLabel = "Comprimir",
      onConfirm = { zipName ->
        viewModel.compressItems(pane, items, zipName)
        compressTarget = null
      },
      onDismiss = { compressTarget = null },
    )
  }

  batchRenameTarget?.let { (pane, items) ->
    BatchRenameSheet(
      items = items,
      previewNameProvider = { item, find, replace, prefix, counter, num ->
        viewModel.previewBatchRenameName(item, find, replace, prefix, counter, num)
      },
      onConfirm = { find, replace, prefix, counter, startNum ->
        viewModel.batchRename(pane, items, find, replace, prefix, counter, startNum)
        batchRenameTarget = null
      },
      onDismiss = { batchRenameTarget = null },
    )
  }

  pendingConflict?.let { conflict ->
    ConflictResolutionSheet(
      conflict = conflict,
      onResolve = { viewModel.resolvePendingConflict(it) },
    )
  }

  if (showShizukuSheet) {
    ShizukuSetupSheet(
      shizukuState = shizukuState,
      onRequestPermission = { viewModel.requestShizukuAccess() },
      onOpenShizukuApp = {
        val intent = viewModel.getShizukuLaunchIntent()
        if (intent != null) {
          runCatching { context.startActivity(intent) }
        }
      },
      onRefresh = { viewModel.refreshShizukuState() },
      onDismiss = { showShizukuSheet = false },
    )
  }
}

@Composable
private fun RenderPane(
  paneState: PaneUiState,
  isActive: Boolean,
  isSplitMode: Boolean,
  viewModel: FileManagerViewModel,
  storageStats: com.example.data.StorageStats,
  linkedSafFolders: List<com.example.data.SafLinkedFolder>,
  clipboard: com.example.data.ClipboardState?,
  dragMode: com.example.data.DragOperationMode,
  hasAllFilesAccess: Boolean,
  hasNotificationPermission: Boolean,
  shizukuState: com.example.shizuku.ShizukuState,
  onRequestAllFilesAccess: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenShizukuApp: () -> Unit,
  onRequestLinkSafFolder: () -> Unit,
  onRequestRename: (FileItem) -> Unit,
  onRequestBatchRename: (List<FileItem>) -> Unit,
  onRequestCompress: (List<FileItem>) -> Unit,
  onRequestCreateMenu: (() -> Unit)?,
  onCloseSplitKeepThis: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val paneId = paneState.paneId
  val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
  val includeSystemApps by viewModel.includeSystemApps.collectAsStateWithLifecycle()
  val isLoadingInstalledApps by viewModel.isLoadingInstalledApps.collectAsStateWithLifecycle()

  FilePaneContent(
    state = paneState,
    isActive = isActive,
    isSplitMode = isSplitMode,
    storageStats = storageStats,
    linkedSafFolders = linkedSafFolders,
    clipboard = clipboard,
    dragOperationMode = dragMode,
    dragDropController = viewModel.dragDropController,
    rootStoragePath = viewModel.rootStoragePath(),
    hasAllFilesAccess = hasAllFilesAccess,
    hasNotificationPermission = hasNotificationPermission,
    shizukuState = shizukuState,
    androidDataPath = viewModel.androidDataPath(),
    androidObbPath = viewModel.androidObbPath(),
    onRequestAllFilesAccess = onRequestAllFilesAccess,
    onRequestNotificationPermission = onRequestNotificationPermission,
    onOpenAndroidData = { viewModel.openAndroidRestrictedFolder(paneId, isObb = false) },
    onOpenAndroidObb = { viewModel.openAndroidRestrictedFolder(paneId, isObb = true) },
    onRequestShizuku = { viewModel.requestShizukuAccess() },
    onOpenShizukuApp = onOpenShizukuApp,
    onRetryRefresh = {
      viewModel.refreshShizukuState()
      viewModel.refreshPane(paneId)
    },
    resolveTargetDirForCategory = { viewModel.resolveTargetDirForCategory(it) },
    resolveTargetDirForLocation = { viewModel.resolveTargetDirForLocation(it) },
    onActivatePane = { viewModel.setActivePane(paneId) },
    onNavigateHome = { viewModel.navigateHome(paneId) },
    onNavigateBack = { viewModel.navigateBack(paneId) },
    onNavigateCategory = { category ->
      val dest =
        when (category) {
          FileCategory.ANALYZER -> PaneLocation.Analyzer
          FileCategory.MAIN_STORAGE -> PaneLocation.Folder(viewModel.rootStoragePath(), "Almacenamiento")
          FileCategory.DOWNLOADS -> PaneLocation.Folder(
            viewModel.resolveTargetDirForCategory(FileCategory.DOWNLOADS)!!,
            "Descargas",
          )
          else -> PaneLocation.Category(category)
        }
      viewModel.navigateTo(paneId, dest)
    },
    onNavigateBreadcrumbFolder = { path, title ->
      viewModel.navigateToBreadcrumbFolder(paneId, path, title)
    },
    onNavigateSafFolder = { saf ->
      viewModel.navigateTo(
        paneId,
        PaneLocation.SafFolder(
          treeUri = saf.treeUri,
          documentId = null,
          title = saf.displayName,
          breadcrumbs = emptyList(),
        ),
      )
    },
    onUnlinkSafFolder = { viewModel.unlinkSafTree(it) },
    onRequestLinkSafFolder = onRequestLinkSafFolder,
    onOpenItem = { viewModel.openItem(paneId, it) },
    onToggleSelection = { viewModel.toggleSelection(paneId, it) },
    onSelectAll = { viewModel.selectAll(paneId) },
    onClearSelection = { viewModel.clearSelection(paneId) },
    onToggleSearch = { viewModel.toggleSearch(paneId) },
    onUpdateSearch = { viewModel.updateSearchQuery(paneId, it) },
    onSetSort = { viewModel.setSort(paneId, it) },
    onToggleViewMode = { viewModel.toggleViewMode(paneId) },
    onPaste = { viewModel.pasteClipboard(paneId) },
    onEmptyTrash = { viewModel.emptyTrash() },
    onCopyItems = { viewModel.copyToClipboard(paneId, it, isCut = false) },
    onCutItems = { viewModel.copyToClipboard(paneId, it, isCut = true) },
    onDeleteItems = { viewModel.moveToTrash(paneId, it) },
    onDeletePermanently = { viewModel.deletePermanentlyDirect(paneId, it) },
    onRestoreItems = { viewModel.restoreFromTrash(paneId, it) },
    onRequestRename = onRequestRename,
    onRequestBatchRename = onRequestBatchRename,
    onRequestCompress = onRequestCompress,
    onExtractZip = { viewModel.extractZipItem(paneId, it) },
    onToggleFavorite = { viewModel.toggleFavorite(it) },
    onOpenWith = { viewModel.openWithSystemApp(it) },
    onShare = { viewModel.shareItem(it) },
    onShowProperties = { viewModel.showProperties(it) },
    onInspectHex = { viewModel.openHexInspector(it) },
    onInstallApk = { viewModel.openApkInstaller(it) },
    onInspectArchive = { viewModel.openArchiveInspector(it) },
    installedApps = installedApps,
    includeSystemApps = includeSystemApps,
    isLoadingInstalledApps = isLoadingInstalledApps,
    onToggleIncludeSystemApps = { viewModel.toggleIncludeSystemApps(it) },
    onLaunchInstalledApp = { viewModel.launchInstalledApp(it) },
    onExportInstalledAppApk = { viewModel.exportInstalledAppApk(it) },
    onOpenAppSystemSettings = { viewModel.openAppSystemSettings(it) },
    onRequestCreateMenu = onRequestCreateMenu,
    onCloseSplitKeepThis = onCloseSplitKeepThis,
    onDropCompleted = {
      val result = viewModel.dragDropController.endDrag()
      if (result != null) {
        viewModel.handleDragDropComplete(result.first, result.second)
      }
    },
    modifier = modifier,
  )
}

@Composable
private fun CreateAndImportDropdown(
  expanded: Boolean,
  onDismiss: () -> Unit,
  onNewFolder: () -> Unit,
  onNewFile: () -> Unit,
  onNewPdf: () -> Unit,
  onImportMedia: () -> Unit,
  onImportDocs: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = { Text("Nueva carpeta") },
      leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
      onClick = {
        onDismiss()
        onNewFolder()
      },
    )
    DropdownMenuItem(
      text = { Text("Nuevo archivo (TXT, HTML, JSON...)") },
      leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null) },
      onClick = {
        onDismiss()
        onNewFile()
      },
    )
    DropdownMenuItem(
      text = { Text("Nuevo documento PDF") },
      leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
      onClick = {
        onDismiss()
        onNewPdf()
      },
    )
    DropdownMenuItem(
      text = { Text("Importar fotos o vídeos") },
      leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null) },
      onClick = {
        onDismiss()
        onImportMedia()
      },
    )
    DropdownMenuItem(
      text = { Text("Importar archivos del dispositivo") },
      leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
      onClick = {
        onDismiss()
        onImportDocs()
      },
    )
  }
}
