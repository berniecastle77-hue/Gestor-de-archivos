package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApkDetailedInfo
import com.example.data.ApkInstallResultBus
import com.example.data.ApkInstallStatus
import com.example.data.ApkInstallerEngine
import com.example.data.ApkSummary
import com.example.data.AppNotificationManager
import com.example.data.ArchiveEntryInfo
import com.example.data.AudioLibraryRepository
import com.example.data.AudioTrackMetadata
import com.example.data.ClipboardState
import com.example.data.ConflictStrategy
import com.example.data.DragOperationMode
import com.example.data.FileCategory
import com.example.data.FileFormatters
import com.example.data.FileHashes
import com.example.data.FileItem
import com.example.data.FileRepository
import com.example.data.FileType
import com.example.data.InstalledAppInfo
import com.example.data.LrcLoadResult
import com.example.data.OnlineAutoLookupResult
import com.example.data.OnlineCoverCandidate
import com.example.data.OnlineLyricsCandidate
import com.example.data.OnlineMediaLookupRepository
import com.example.data.PdfPageModel
import com.example.data.PlaybackHistoryEntity
import com.example.data.PlaylistTrackEntity
import com.example.data.PlaylistWithCount
import com.example.data.PreferencesRepository
import com.example.data.SafLinkedFolder
import com.example.data.SortField
import com.example.data.SortOrder
import com.example.data.SplitOrientation
import com.example.data.StorageStats
import com.example.data.ThemeMode
import com.example.data.TransferResult
import com.example.data.UndoAction
import com.example.data.ViewMode
import com.example.media.AudioPlaybackController
import com.example.media.AudioPlaybackService
import com.example.media.AudioPlaybackUiState
import com.example.shizuku.ShizukuBridgeManager
import com.example.shizuku.ShizukuConnectionStatus
import com.example.shizuku.ShizukuState
import com.example.ui.state.ActiveDragSession
import com.example.ui.state.DragDropController
import com.example.ui.state.DropTarget
import com.example.ui.state.PaneId
import com.example.ui.state.PaneLocation
import com.example.ui.state.PaneUiState
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingConflict(
  val conflictingNames: List<String>,
  val items: List<FileItem>,
  val targetDir: String,
  val isMove: Boolean,
)

data class SnackbarEvent(
  val message: String,
  val undoAction: UndoAction? = null,
)

class FileManagerViewModel(application: Application) : AndroidViewModel(application) {

  private val prefs = PreferencesRepository(application)
  private val repo = FileRepository(application, prefs)
  private val audioLibraryRepo = AudioLibraryRepository(application)
  private val onlineMediaRepo = OnlineMediaLookupRepository()
  private val audioPlaybackController = AudioPlaybackController(application, viewModelScope, prefs, audioLibraryRepo)
  private val notificationManager = AppNotificationManager(application)
  private val apkEngine = ApkInstallerEngine(application)

  private val autoCheckedTrackKeys = mutableSetOf<String>()

  val dragDropController = DragDropController()

  private val _pane1 = MutableStateFlow(PaneUiState(paneId = PaneId.PRIMARY))
  val pane1: StateFlow<PaneUiState> = _pane1.asStateFlow()

  private val _pane2 =
    MutableStateFlow(
      PaneUiState(
        paneId = PaneId.SECONDARY,
        location = PaneLocation.Folder(repo.rootDir.absolutePath, "Almacenamiento"),
      )
    )
  val pane2: StateFlow<PaneUiState> = _pane2.asStateFlow()

  private val _activePaneId = MutableStateFlow(PaneId.PRIMARY)
  val activePaneId: StateFlow<PaneId> = _activePaneId.asStateFlow()

  private val _isSplitMode = MutableStateFlow(false)
  val isSplitMode: StateFlow<Boolean> = _isSplitMode.asStateFlow()

  private val _splitRatio = MutableStateFlow(0.5f)
  val splitRatio: StateFlow<Float> = _splitRatio.asStateFlow()

  private val _splitOrientation = MutableStateFlow(SplitOrientation.AUTO)
  val splitOrientation: StateFlow<SplitOrientation> = _splitOrientation.asStateFlow()

  private val _dragOperationMode = MutableStateFlow(DragOperationMode.MOVE)
  val dragOperationMode: StateFlow<DragOperationMode> = _dragOperationMode.asStateFlow()

  private val _storageStats = MutableStateFlow(StorageStats())
  val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

  private val _clipboard = MutableStateFlow<ClipboardState?>(null)
  val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

  private val _hasAllFilesAccess = MutableStateFlow(repo.hasAllFilesAccess())
  val hasAllFilesAccess: StateFlow<Boolean> = _hasAllFilesAccess.asStateFlow()

  private val _hasNotificationPermission = MutableStateFlow(notificationManager.hasNotificationPermission())
  val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

  private val _canRequestPackageInstalls = MutableStateFlow(apkEngine.canRequestPackageInstalls())
  val canRequestPackageInstalls: StateFlow<Boolean> = _canRequestPackageInstalls.asStateFlow()

  val shizukuState: StateFlow<ShizukuState> = repo.shizuku.state

  val favorites: StateFlow<Set<String>> =
    prefs.favoritesFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

  val themeMode: StateFlow<ThemeMode> =
    prefs.themeModeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

  val showHiddenFiles: StateFlow<Boolean> =
    prefs.showHiddenFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

  val linkedSafFolders: StateFlow<List<SafLinkedFolder>> =
    prefs.linkedSafUrisFlow
      .map { entries ->
        entries.mapNotNull { entry ->
          val sep = entry.indexOf('|')
          if (sep > 0) SafLinkedFolder(entry.substring(0, sep), entry.substring(sep + 1)) else null
        }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  private val _previewTextItem = MutableStateFlow<Pair<FileItem, String>?>(null)
  val previewTextItem: StateFlow<Pair<FileItem, String>?> = _previewTextItem.asStateFlow()

  private val _previewImageItem = MutableStateFlow<Pair<FileItem, Pair<Int, Int>?>?>(null)
  val previewImageItem: StateFlow<Pair<FileItem, Pair<Int, Int>?>?> = _previewImageItem.asStateFlow()

  private val _previewPdfItem = MutableStateFlow<FileItem?>(null)
  val previewPdfItem: StateFlow<FileItem?> = _previewPdfItem.asStateFlow()

  private val _isSavingPdf = MutableStateFlow(false)
  val isSavingPdf: StateFlow<Boolean> = _isSavingPdf.asStateFlow()

  private val _pdfSaveVersion = MutableStateFlow(0)
  val pdfSaveVersion: StateFlow<Int> = _pdfSaveVersion.asStateFlow()

  val audioPlaybackState: StateFlow<AudioPlaybackUiState> = audioPlaybackController.uiState

  private val _isAudioPlayerExpanded = MutableStateFlow(false)
  val isAudioPlayerExpanded: StateFlow<Boolean> = _isAudioPlayerExpanded.asStateFlow()

  val playlists: StateFlow<List<PlaylistWithCount>> =
    audioLibraryRepo.playlistsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val playbackHistory: StateFlow<List<PlaybackHistoryEntity>> =
    audioLibraryRepo.recentHistoryFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val autoFetchCoverArt: StateFlow<Boolean> =
    prefs.autoFetchCoverArtFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

  val autoFetchLyrics: StateFlow<Boolean> =
    prefs.autoFetchLyricsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

  private val _previewVideoItem = MutableStateFlow<FileItem?>(null)
  val previewVideoItem: StateFlow<FileItem?> = _previewVideoItem.asStateFlow()

  private val _previewCsvItem = MutableStateFlow<Pair<FileItem, String>?>(null)
  val previewCsvItem: StateFlow<Pair<FileItem, String>?> = _previewCsvItem.asStateFlow()

  private val _previewFontItem = MutableStateFlow<FileItem?>(null)
  val previewFontItem: StateFlow<FileItem?> = _previewFontItem.asStateFlow()

  private val _previewZipItem =
    MutableStateFlow<Triple<FileItem, List<ArchiveEntryInfo>, ApkSummary?>?>(null)
  val previewZipItem: StateFlow<Triple<FileItem, List<ArchiveEntryInfo>, ApkSummary?>?> =
    _previewZipItem.asStateFlow()

  private val _previewHexItem = MutableStateFlow<Pair<FileItem, String>?>(null)
  val previewHexItem: StateFlow<Pair<FileItem, String>?> = _previewHexItem.asStateFlow()

  private val _propertiesItem = MutableStateFlow<FileItem?>(null)
  val propertiesItem: StateFlow<FileItem?> = _propertiesItem.asStateFlow()

  private val _propertiesHashes = MutableStateFlow<FileHashes?>(null)
  val propertiesHashes: StateFlow<FileHashes?> = _propertiesHashes.asStateFlow()

  private val _isComputingHashes = MutableStateFlow(false)
  val isComputingHashes: StateFlow<Boolean> = _isComputingHashes.asStateFlow()

  private val _globalSearchResults = MutableStateFlow<List<FileItem>>(emptyList())
  val globalSearchResults: StateFlow<List<FileItem>> = _globalSearchResults.asStateFlow()

  private val _apkInstallerInfo = MutableStateFlow<ApkDetailedInfo?>(null)
  val apkInstallerInfo: StateFlow<ApkDetailedInfo?> = _apkInstallerInfo.asStateFlow()

  private val _apkInstallStatus = MutableStateFlow<ApkInstallStatus>(ApkInstallStatus.Idle)
  val apkInstallStatus: StateFlow<ApkInstallStatus> = _apkInstallStatus.asStateFlow()

  private var activeInstallSessionId: Int = -1

  private val _apkConfirmIntentEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
  val apkConfirmIntentEvents = _apkConfirmIntentEvents.asSharedFlow()

  private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
  val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

  private val _includeSystemApps = MutableStateFlow(false)
  val includeSystemApps: StateFlow<Boolean> = _includeSystemApps.asStateFlow()

  private val _isLoadingInstalledApps = MutableStateFlow(false)
  val isLoadingInstalledApps: StateFlow<Boolean> = _isLoadingInstalledApps.asStateFlow()

  private val _pendingConflict = MutableStateFlow<PendingConflict?>(null)
  val pendingConflict: StateFlow<PendingConflict?> = _pendingConflict.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
  val snackbarEvents = _snackbarEvents.asSharedFlow()

  init {
    viewModelScope.launch {
      repo.ensureInitialized()
      if (notificationManager.hasNotificationPermission()) {
        notificationManager.ensureChannel()
      }
      refreshAll()

      launch {
        ApkInstallResultBus.events.collect { event ->
          if (activeInstallSessionId != -1 && event.sessionId != activeInstallSessionId) return@collect
          val currentInfo = _apkInstallerInfo.value
          when (event.status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
              _apkInstallStatus.value = ApkInstallStatus.WaitingConfirmation(event.sessionId, event.confirmIntent)
              event.confirmIntent?.let { _apkConfirmIntentEvents.tryEmit(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
              val pkg = event.packageName ?: currentInfo?.packageName.orEmpty()
              val name = currentInfo?.appName ?: pkg
              _apkInstallStatus.value = ApkInstallStatus.Success(packageName = pkg, appName = name)
              notificationManager.notifyOperation("Aplicación instalada", name)
              refreshInstalledApps()
              currentInfo?.let { info ->
                apkEngine.prepareAndInspectApk(info.item, repo).onSuccess { refreshed ->
                  _apkInstallerInfo.value = refreshed
                }
              }
            }
            else -> {
              val errMsg = apkEngine.translateInstallError(event.status, event.message)
              _apkInstallStatus.value = ApkInstallStatus.Error(errMsg)
            }
          }
        }
      }

      launch {
        shizukuState
          .map { it.status == ShizukuConnectionStatus.READY }
          .collect { isReady ->
            if (isReady) refreshAll()
          }
      }

      combine(favorites, showHiddenFiles) { _, _ -> Unit }.collect {
        refreshAll()
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    audioPlaybackController.release()
    (repo.shizuku as? ShizukuBridgeManager)?.dispose()
  }

  fun androidDataPath(): String = repo.androidDataDirPath

  fun androidObbPath(): String = repo.androidObbDirPath

  fun refreshShizukuState() {
    repo.shizuku.refreshState()
  }

  fun requestShizukuAccess() {
    repo.shizuku.requestPermissionOrBind()
  }

  fun getShizukuLaunchIntent(): Intent? =
    (repo.shizuku as? ShizukuBridgeManager)?.launchShizukuAppIntent()

  fun openAndroidRestrictedFolder(paneId: PaneId, isObb: Boolean) {
    val path = if (isObb) repo.androidObbDirPath else repo.androidDataDirPath
    val title = if (isObb) "Android/obb" else "Android/data"
    if (shizukuState.value.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) {
      requestShizukuAccess()
    } else if (shizukuState.value.status == ShizukuConnectionStatus.NOT_RUNNING) {
      refreshShizukuState()
    }
    navigateTo(paneId, PaneLocation.Folder(path, title))
  }

  fun refreshPermissionStates() {
    val prevAllFiles = _hasAllFilesAccess.value
    val nextAllFiles = repo.hasAllFilesAccess()
    val nextNotif = notificationManager.hasNotificationPermission()
    _hasAllFilesAccess.value = nextAllFiles
    _hasNotificationPermission.value = nextNotif
    _canRequestPackageInstalls.value = apkEngine.canRequestPackageInstalls()
    repo.shizuku.refreshState()

    if (nextNotif) {
      notificationManager.ensureChannel()
    }

    if (prevAllFiles != nextAllFiles) {
      val newRoot = repo.rootDir.absolutePath
      // Re-anchor panes if they were showing storage folders or switching storage root
      if (nextAllFiles) {
        updatePaneState(PaneId.SECONDARY) { state ->
          if (state.location is PaneLocation.Folder && !FileRepository.isShizukuTargetPath(state.location.path)) {
            state.copy(location = PaneLocation.Folder(newRoot, "Almacenamiento"), backStack = emptyList())
          } else state
        }
        emitMessage("Acceso a todos los archivos activado")
      }
      refreshAll()
    }
  }

  fun rootStoragePath(): String = repo.rootDir.absolutePath

  fun resolveTargetDirForCategory(category: FileCategory): String? =
    when (category) {
      FileCategory.MAIN_STORAGE -> repo.rootDir.absolutePath
      FileCategory.DOWNLOADS -> repo.downloadsDir.absolutePath
      FileCategory.IMAGES -> repo.imagesDir.absolutePath
      FileCategory.AUDIO -> repo.musicDir.absolutePath
      FileCategory.VIDEOS -> repo.videosDir.absolutePath
      FileCategory.DOCUMENTS -> repo.documentsDir.absolutePath
      else -> null
    }

  fun resolveTargetDirForLocation(location: PaneLocation): String? =
    when (location) {
      is PaneLocation.Folder -> location.path
      is PaneLocation.Category -> resolveTargetDirForCategory(location.category)
      else -> null
    }

  fun setActivePane(paneId: PaneId) {
    _activePaneId.value = paneId
  }

  fun toggleSplitMode() {
    val entering = !_isSplitMode.value
    _isSplitMode.value = entering
    if (entering) {
      // Ensure Pane 2 starts in a complementary location
      val p1Loc = _pane1.value.location
      val p2Loc = _pane2.value.location
      if (p1Loc == p2Loc || p2Loc == PaneLocation.Home) {
        val target =
          if (p1Loc == PaneLocation.Folder(repo.rootDir.absolutePath, "Almacenamiento")) {
            PaneLocation.Folder(repo.documentsDir.absolutePath, "Documentos")
          } else {
            PaneLocation.Folder(repo.rootDir.absolutePath, "Almacenamiento")
          }
        navigateTo(PaneId.SECONDARY, target, clearBackStack = true)
      } else {
        refreshPane(PaneId.SECONDARY)
      }
    } else {
      // Keep active pane content in Pane 1 when exiting split mode
      if (_activePaneId.value == PaneId.SECONDARY) {
        val p2 = _pane2.value
        _pane1.value = p2.copy(paneId = PaneId.PRIMARY)
      }
      _activePaneId.value = PaneId.PRIMARY
    }
  }

  fun closeSplitKeepingPane(keepPaneId: PaneId) {
    if (keepPaneId == PaneId.SECONDARY) {
      _pane1.value = _pane2.value.copy(paneId = PaneId.PRIMARY)
    }
    _activePaneId.value = PaneId.PRIMARY
    _isSplitMode.value = false
  }

  fun swapPanes() {
    val p1 = _pane1.value
    val p2 = _pane2.value
    _pane1.value = p2.copy(paneId = PaneId.PRIMARY)
    _pane2.value = p1.copy(paneId = PaneId.SECONDARY)
    _activePaneId.value = if (_activePaneId.value == PaneId.PRIMARY) PaneId.SECONDARY else PaneId.PRIMARY
  }

  fun cycleSplitOrientation() {
    _splitOrientation.value =
      when (_splitOrientation.value) {
        SplitOrientation.AUTO -> SplitOrientation.VERTICAL
        SplitOrientation.VERTICAL -> SplitOrientation.HORIZONTAL
        SplitOrientation.HORIZONTAL -> SplitOrientation.AUTO
      }
  }

  fun updateSplitRatio(deltaFraction: Float) {
    _splitRatio.value = (_splitRatio.value + deltaFraction).coerceIn(0.28f, 0.72f)
  }

  fun toggleDragOperationMode() {
    val next =
      if (_dragOperationMode.value == DragOperationMode.MOVE) {
        DragOperationMode.COPY
      } else {
        DragOperationMode.MOVE
      }
    _dragOperationMode.value = next
    dragDropController.updateMode(next)
  }

  fun navigateTo(
    paneId: PaneId,
    destination: PaneLocation,
    clearBackStack: Boolean = false,
  ) {
    _activePaneId.value = paneId
    updatePaneState(paneId) { state ->
      val newStack = if (clearBackStack) emptyList() else state.backStack + state.location
      state.copy(
        location = destination,
        backStack = newStack,
        selectedIds = emptySet(),
        searchQuery = "",
        isSearchActive = false,
      )
    }
    refreshPane(paneId)
  }

  fun navigateHome(paneId: PaneId) {
    _activePaneId.value = paneId
    updatePaneState(paneId) { state ->
      state.copy(
        location = PaneLocation.Home,
        backStack = emptyList(),
        selectedIds = emptySet(),
        searchQuery = "",
        isSearchActive = false,
      )
    }
    refreshStats()
  }

  fun navigateToBreadcrumbFolder(paneId: PaneId, folderPath: String, title: String) {
    navigateTo(paneId, PaneLocation.Folder(folderPath, title))
  }

  fun navigateBack(paneId: PaneId): Boolean {
    val state = getPaneState(paneId)
    if (state.isMultiSelect) {
      clearSelection(paneId)
      return true
    }
    if (state.isSearchActive) {
      toggleSearch(paneId, false)
      return true
    }
    if (state.backStack.isNotEmpty()) {
      val previous = state.backStack.last()
      val remaining = state.backStack.dropLast(1)
      updatePaneState(paneId) {
        it.copy(
          location = previous,
          backStack = remaining,
          selectedIds = emptySet(),
          searchQuery = "",
          isSearchActive = false,
        )
      }
      refreshPane(paneId)
      return true
    }
    if (state.location != PaneLocation.Home) {
      navigateHome(paneId)
      return true
    }
    return false
  }

  fun openItem(paneId: PaneId, item: FileItem) {
    _activePaneId.value = paneId
    val state = getPaneState(paneId)
    if (state.isMultiSelect) {
      toggleSelection(paneId, item.id)
      return
    }
    if (item.isDirectory) {
      if (item.isSafUri && item.safTreeUri != null) {
        val currentLoc = state.location as? PaneLocation.SafFolder
        val crumbs = (currentLoc?.breadcrumbs ?: emptyList()) + (item.safDocumentId to item.name)
        navigateTo(
          paneId,
          PaneLocation.SafFolder(
            treeUri = item.safTreeUri,
            documentId = item.safDocumentId,
            title = item.name,
            breadcrumbs = crumbs,
          ),
        )
      } else {
        navigateTo(paneId, PaneLocation.Folder(item.path, item.name))
      }
      return
    }

    // Route every file type to its built-in rich viewer or inspector
    when (item.fileType) {
      FileType.IMAGE -> {
        if (item.extension == "svg") {
          viewModelScope.launch {
            repo.readTextContent(item).onSuccess { content ->
              _previewTextItem.value = item to content
            }.onFailure { openImageWithDimensions(item) }
          }
        } else {
          openImageWithDimensions(item)
        }
      }
      FileType.PDF -> openStagedOrDirect(item) { _previewPdfItem.value = it }
      FileType.AUDIO -> {
        val paneAudio = getPaneState(paneId).visibleItems.filter { !it.isDirectory && it.fileType == FileType.AUDIO }
        val searchAudio = _globalSearchResults.value.filter { !it.isDirectory && it.fileType == FileType.AUDIO }
        val queue = when {
          paneAudio.any { it.id == item.id } -> paneAudio
          searchAudio.any { it.id == item.id } -> searchAudio
          else -> listOf(item)
        }
        openStagedOrDirect(item) { staged ->
          val finalQueue = queue.map { q -> if (q.id == item.id) staged else q }
          audioPlaybackController.playTrack(staged, finalQueue)
          _isAudioPlayerExpanded.value = true
        }
      }
      FileType.VIDEO -> openStagedOrDirect(item) { _previewVideoItem.value = it }
      FileType.FONT -> openStagedOrDirect(item) { _previewFontItem.value = it }
      FileType.SPREADSHEET -> {
        if (item.extension in setOf("csv", "tsv")) {
          viewModelScope.launch {
            repo.readTextContent(item).onSuccess { content ->
              _previewCsvItem.value = item to content
            }.onFailure { openWithSystemApp(item) }
          }
        } else if (item.extension in setOf("xlsx", "ods")) {
          openArchiveInspector(item)
        } else {
          openWithSystemApp(item)
        }
      }
      FileType.CODE -> {
        viewModelScope.launch {
          repo.readTextContent(item).onSuccess { content ->
            _previewTextItem.value = item to content
          }.onFailure { openHexInspector(item) }
        }
      }
      FileType.DOCUMENT -> {
        if (item.extension in setOf("docx", "odt", "pptx", "epub")) {
          viewModelScope.launch {
            repo.extractOfficeTextPreview(item).onSuccess { text ->
              _previewTextItem.value = item to text
            }.onFailure { openArchiveInspector(item) }
          }
        } else if (FileFormatters.isTextReadableExtension(item.extension)) {
          viewModelScope.launch {
            repo.readTextContent(item).onSuccess { content ->
              _previewTextItem.value = item to content
            }.onFailure { openWithSystemApp(item) }
          }
        } else {
          openWithSystemApp(item)
        }
      }
      FileType.APK -> {
        if (item.extension in setOf("apk", "apks")) {
          openApkInstaller(item)
        } else {
          openArchiveInspector(item)
        }
      }
      FileType.ARCHIVE -> {
        if (item.extension in setOf("zip", "jar")) {
          openArchiveInspector(item)
        } else {
          openHexInspector(item)
        }
      }
      else -> openHexInspector(item)
    }
  }

  fun openApkInstaller(item: FileItem) {
    viewModelScope.launch {
      _apkInstallStatus.value = ApkInstallStatus.Preparing("Analizando paquete ${item.name}...")
      apkEngine.prepareAndInspectApk(item, repo)
        .onSuccess { detailed ->
          _apkInstallerInfo.value = detailed
          _apkInstallStatus.value = ApkInstallStatus.Idle
          _canRequestPackageInstalls.value = apkEngine.canRequestPackageInstalls()
        }
        .onFailure { err ->
          _apkInstallStatus.value = ApkInstallStatus.Idle
          emitMessage(err.message ?: "No se pudo abrir el APK")
          openArchiveInspector(item)
        }
    }
  }

  fun closeApkInstaller() {
    _apkInstallerInfo.value = null
    _apkInstallStatus.value = ApkInstallStatus.Idle
    activeInstallSessionId = -1
  }

  fun startInAppApkInstall() {
    val info = _apkInstallerInfo.value ?: return
    if (!apkEngine.canRequestPackageInstalls()) {
      _canRequestPackageInstalls.value = false
      return
    }
    viewModelScope.launch {
      activeInstallSessionId = -1
      _apkInstallStatus.value = ApkInstallStatus.Writing(0f, info.item.name)
      apkEngine.installViaPackageInstaller(
        info = info,
        onProgress = { progress, entry ->
          _apkInstallStatus.value = ApkInstallStatus.Writing(progress, entry)
        },
      ).onSuccess { sessionId ->
        activeInstallSessionId = sessionId
        _apkInstallStatus.value = ApkInstallStatus.Installing(sessionId)
      }.onFailure { err ->
        _apkInstallStatus.value = ApkInstallStatus.Error(
          err.message ?: "Error al iniciar el instalador interno"
        )
      }
    }
  }

  fun startShizukuApkInstall() {
    val info = _apkInstallerInfo.value ?: return
    viewModelScope.launch {
      _apkInstallStatus.value = ApkInstallStatus.Preparing("Instalando vía Shizuku...")
      apkEngine.installViaShizuku(info, repo.shizuku)
        .onSuccess {
          _apkInstallStatus.value = ApkInstallStatus.Success(info.packageName, info.appName)
          notificationManager.notifyOperation("Aplicación instalada (Shizuku)", info.appName)
          refreshInstalledApps()
          apkEngine.prepareAndInspectApk(info.item, repo).onSuccess { refreshed ->
            _apkInstallerInfo.value = refreshed
          }
        }
        .onFailure { err ->
          _apkInstallStatus.value = ApkInstallStatus.Error(
            err.message ?: "No se pudo instalar con Shizuku"
          )
        }
    }
  }

  fun launchConfirmIntentManually() {
    val status = _apkInstallStatus.value as? ApkInstallStatus.WaitingConfirmation ?: return
    status.confirmIntent?.let { _apkConfirmIntentEvents.tryEmit(it) }
  }

  fun canLaunchPackage(packageName: String): Boolean =
    getApplication<Application>().packageManager.getLaunchIntentForPackage(packageName) != null

  fun launchInstalledApp(packageName: String) {
    val app = getApplication<Application>()
    val launchIntent = app.packageManager.getLaunchIntentForPackage(packageName)
    if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { app.startActivity(launchIntent) }
        .onFailure { emitMessage("No se pudo abrir la aplicación") }
    } else {
      emitMessage("Esta aplicación no tiene pantalla de inicio")
    }
  }

  fun openAppSystemSettings(packageName: String) {
    val app = getApplication<Application>()
    val intent = Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:$packageName"),
    ).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { app.startActivity(intent) }
      .onFailure { emitMessage("No se pudo abrir la información de la app") }
  }

  fun toggleIncludeSystemApps(include: Boolean) {
    _includeSystemApps.value = include
    refreshInstalledApps()
  }

  fun refreshInstalledApps() {
    viewModelScope.launch {
      _isLoadingInstalledApps.value = true
      _installedApps.value = repo.listInstalledApps(includeSystem = _includeSystemApps.value)
      _isLoadingInstalledApps.value = false
    }
  }

  fun exportInstalledAppApk(app: InstalledAppInfo) {
    val activeLocation = getPaneState(_activePaneId.value).location
    val destDir = resolveTargetDirForLocation(activeLocation) ?: repo.downloadsDir.absolutePath
    viewModelScope.launch {
      repo.exportInstalledAppApk(app, destDir)
        .onSuccess { outFile ->
          refreshAll()
          emitMessage("APK exportado: ${outFile.name}")
          notificationManager.notifyOperation("APK extraído", outFile.name)
        }
        .onFailure { err ->
          emitMessage(err.message ?: "No se pudo extraer el APK")
        }
    }
  }

  private fun openStagedOrDirect(item: FileItem, onReady: (FileItem) -> Unit) {
    if (!item.isShizukuPath && !FileRepository.isShizukuTargetPath(item.path)) {
      onReady(item)
      return
    }
    viewModelScope.launch {
      repo.stageItemForPreview(item).onSuccess(onReady).onFailure {
        emitMessage(it.message ?: "No se pudo abrir ${item.name}")
      }
    }
  }

  private fun openImageWithDimensions(item: FileItem) {
    viewModelScope.launch {
      val effective = repo.stageItemForPreview(item).getOrElse {
        emitMessage(it.message ?: "No se pudo abrir la imagen")
        return@launch
      }
      val dims = repo.getImageDimensions(effective)
      _previewImageItem.value = effective to dims
    }
  }

  fun openArchiveInspector(item: FileItem) {
    viewModelScope.launch {
      val entries = repo.inspectZipEntries(item).getOrElse { emptyList() }
      val apkInfo = if (item.fileType == FileType.APK) repo.inspectApk(item) else null
      if (entries.isEmpty() && apkInfo == null) {
        openWithSystemApp(item)
      } else {
        _previewZipItem.value = Triple(item, entries, apkInfo)
      }
    }
  }

  fun openHexInspector(item: FileItem) {
    viewModelScope.launch {
      repo.readHexPreview(item).onSuccess { hex ->
        _previewHexItem.value = item to hex
      }.onFailure {
        openWithSystemApp(item)
      }
    }
  }

  fun openWithSystemApp(item: FileItem) {
    viewModelScope.launch {
      val uri = repo.getShareUriAsync(item) ?: return@launch
      val mime = FileFormatters.guessMimeType(item.name)
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, mime)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching {
        getApplication<Application>().startActivity(intent)
      }.onFailure {
        emitMessage("No hay una aplicación instalada para abrir ${item.name}")
      }
    }
  }

  fun shareItem(item: FileItem) {
    viewModelScope.launch {
      val uri = repo.getShareUriAsync(item) ?: return@launch
      val mime = FileFormatters.guessMimeType(item.name)
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = mime
          putExtra(Intent.EXTRA_STREAM, uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser =
        Intent.createChooser(shareIntent, "Compartir ${item.name}").apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching {
        getApplication<Application>().startActivity(chooser)
      }
    }
  }

  fun toggleSelection(paneId: PaneId, itemId: String) {
    _activePaneId.value = paneId
    updatePaneState(paneId) { state ->
      val next = if (itemId in state.selectedIds) state.selectedIds - itemId else state.selectedIds + itemId
      state.copy(selectedIds = next)
    }
  }

  fun selectAll(paneId: PaneId) {
    updatePaneState(paneId) { state ->
      val allIds = state.visibleItems.map { it.id }.toSet()
      val next = if (state.selectedIds.size == allIds.size) emptySet() else allIds
      state.copy(selectedIds = next)
    }
  }

  fun clearSelection(paneId: PaneId) {
    updatePaneState(paneId) { it.copy(selectedIds = emptySet()) }
  }

  fun toggleSearch(paneId: PaneId, active: Boolean? = null) {
    updatePaneState(paneId) { state ->
      val nextActive = active ?: !state.isSearchActive
      state.copy(
        isSearchActive = nextActive,
        searchQuery = if (nextActive) state.searchQuery else "",
      )
    }
  }

  fun updateSearchQuery(paneId: PaneId, query: String) {
    updatePaneState(paneId) { it.copy(searchQuery = query) }
  }

  fun setSort(paneId: PaneId, field: SortField) {
    updatePaneState(paneId) { state ->
      val nextOrder =
        if (state.sortField == field) {
          if (state.sortOrder == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC
        } else {
          SortOrder.ASC
        }
      state.copy(sortField = field, sortOrder = nextOrder)
    }
  }

  fun toggleViewMode(paneId: PaneId) {
    updatePaneState(paneId) { state ->
      val next = if (state.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
      state.copy(viewMode = next)
    }
  }

  fun refreshAll() {
    refreshStats()
    refreshPane(PaneId.PRIMARY)
    if (_isSplitMode.value) {
      refreshPane(PaneId.SECONDARY)
    }
  }

  fun refreshStats() {
    viewModelScope.launch {
      _storageStats.value = repo.getStorageStats()
    }
  }

  fun refreshPane(paneId: PaneId) {
    viewModelScope.launch {
      val state = getPaneState(paneId)
      val favs = favorites.first()
      val hidden = showHiddenFiles.first()
      updatePaneState(paneId) { it.copy(isLoading = true, errorMessage = null) }

      when (val loc = state.location) {
        PaneLocation.Home -> {
          updatePaneState(paneId) { it.copy(items = emptyList(), isLoading = false) }
        }
        is PaneLocation.Folder -> {
          repo.listDirectoryResult(loc.path, favs, hidden)
            .onSuccess { items ->
              updatePaneState(paneId) { it.copy(items = items, isLoading = false, errorMessage = null) }
            }
            .onFailure { err ->
              updatePaneState(paneId) {
                it.copy(
                  items = emptyList(),
                  isLoading = false,
                  errorMessage = err.message ?: "No se pudo leer la carpeta",
                )
              }
            }
        }
        is PaneLocation.Category -> {
          if (loc.category == FileCategory.APPS) {
            refreshInstalledApps()
          }
          val items = repo.listCategory(loc.category, favs, hidden)
          updatePaneState(paneId) { it.copy(items = items, isLoading = false) }
        }
        is PaneLocation.SafFolder -> {
          val items = repo.listSafDirectory(loc.treeUri, loc.documentId, favs)
          updatePaneState(paneId) { it.copy(items = items, isLoading = false) }
        }
        PaneLocation.Analyzer -> {
          val large = repo.getLargeFiles(minBytes = 1L, favorites = favs)
          val dups = repo.findDuplicates(favs, hidden)
          updatePaneState(paneId) { it.copy(largeFiles = large, duplicateGroups = dups, isLoading = false) }
        }
      }
    }
  }

  fun createFolder(paneId: PaneId, name: String) {
    val targetDir = resolveTargetDirForLocation(getPaneState(paneId).location) ?: return
    viewModelScope.launch {
      repo.createFolder(targetDir, name).onSuccess {
        emitMessage("Carpeta \"$name\" creada")
        refreshAll()
      }.onFailure {
        emitMessage(it.message ?: "No se pudo crear la carpeta")
      }
    }
  }

  fun createTextFile(paneId: PaneId, name: String, content: String) {
    val targetDir = resolveTargetDirForLocation(getPaneState(paneId).location) ?: return
    viewModelScope.launch {
      repo.createTextFile(targetDir, name, content).onSuccess { file ->
        emitMessage("Archivo \"${file.name}\" creado")
        refreshAll()
      }.onFailure {
        emitMessage(it.message ?: "No se pudo crear el archivo")
      }
    }
  }

  fun saveTextContent(item: FileItem, newContent: String) {
    viewModelScope.launch {
      repo.writeTextContent(item, newContent).onSuccess {
        _previewTextItem.value = item to newContent
        emitMessage("Archivo guardado")
        refreshAll()
      }.onFailure {
        emitMessage(it.message ?: "Error al guardar")
      }
    }
  }

  fun closeTextPreview() {
    _previewTextItem.value = null
  }

  fun closeImagePreview() {
    _previewImageItem.value = null
  }

  fun closePdfPreview() {
    _previewPdfItem.value = null
  }

  fun createBlankPdf(paneId: PaneId, name: String) {
    val targetDir = resolveTargetDirForLocation(getPaneState(paneId).location) ?: return
    viewModelScope.launch {
      repo.createBlankPdf(targetDir, name).onSuccess { file ->
        refreshAll()
        val favs = favorites.first()
        val items = repo.listDirectory(targetDir, favs, showHiddenFiles.first())
        val createdItem = items.firstOrNull { it.path == file.absolutePath }
        if (createdItem != null) {
          val staged = repo.stageItemForPreview(createdItem).getOrDefault(createdItem)
          _previewPdfItem.value = staged
        }
        emitMessage("PDF \"${file.name}\" creado")
      }.onFailure {
        emitMessage(it.message ?: "No se pudo crear el PDF")
      }
    }
  }

  fun exportEditedPdf(
    sourceItem: FileItem,
    pages: List<PdfPageModel>,
    overwriteOriginal: Boolean,
  ) {
    viewModelScope.launch {
      _isSavingPdf.value = true
      repo.saveEditedPdf(sourceItem, pages, overwriteOriginal).onSuccess { outFile ->
        refreshAll()
        if (overwriteOriginal) {
          if (sourceItem.shizukuOriginalPath != null) {
            val restaged = repo.stageItemForPreview(sourceItem).getOrDefault(sourceItem)
            _previewPdfItem.value = restaged
          }
          _pdfSaveVersion.value += 1
          emitMessage("PDF actualizado")
          notificationManager.notifyOperation("PDF actualizado", sourceItem.name)
        } else {
          val favs = favorites.first()
          val hidden = showHiddenFiles.first()
          val parentDir = outFile.parentFile?.absolutePath
          val updatedItem =
            if (parentDir != null) {
              repo.listDirectory(parentDir, favs, hidden).firstOrNull { it.path == outFile.absolutePath }
            } else null
          if (updatedItem != null) {
            val staged = repo.stageItemForPreview(updatedItem).getOrDefault(updatedItem)
            _previewPdfItem.value = staged
          }
          _pdfSaveVersion.value += 1
          emitMessage("Copia guardada: ${outFile.name}")
          notificationManager.notifyOperation("PDF guardado", outFile.name)
        }
      }.onFailure {
        emitMessage(it.message ?: "Error al guardar el PDF")
      }
      _isSavingPdf.value = false
    }
  }

  fun handleIncomingIntent(intent: Intent?) {
    if (intent?.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_AUDIO_PLAYER, false) == true) {
      if (audioPlaybackState.value.currentItem != null) {
        _isAudioPlayerExpanded.value = true
      }
    }
  }

  fun expandAudioPlayer() {
    if (audioPlaybackState.value.currentItem != null) {
      _isAudioPlayerExpanded.value = true
    }
  }

  fun minimizeAudioPlayer() {
    _isAudioPlayerExpanded.value = false
  }

  fun dismissAudioMiniPlayer() {
    _isAudioPlayerExpanded.value = false
    audioPlaybackController.stopAndDismiss()
  }

  fun toggleAudioPlayPause() = audioPlaybackController.togglePlayPause()

  fun seekAudioTo(positionMs: Long) = audioPlaybackController.seekTo(positionMs)

  fun skipToPreviousAudio() = audioPlaybackController.skipToPrevious()

  fun skipToNextAudio() = audioPlaybackController.skipToNext()

  fun skipToAudioQueueIndex(index: Int) = audioPlaybackController.skipToQueueIndex(index)

  fun cycleAudioSpeed() = audioPlaybackController.cyclePlaybackSpeed()

  fun toggleAudioShuffle() = audioPlaybackController.toggleShuffle()

  fun cycleAudioRepeat() = audioPlaybackController.cycleRepeatMode()

  suspend fun loadLyricsForAudio(item: FileItem): LrcLoadResult = repo.loadLyricsForAudio(item)

  suspend fun loadLrcFromFileItem(item: FileItem): Result<String> = repo.readTextContent(item)

  suspend fun loadLrcFromUri(uri: Uri): Result<String> = repo.readUriText(uri)

  suspend fun saveLyricsForAudio(item: FileItem, lrcContent: String): Result<String> {
    val result = repo.saveLyricsForAudio(item, lrcContent)
    result.onSuccess { savedLabel ->
      audioLibraryRepo.saveCachedLyrics(item, lrcContent, true, savedLabel)
      emitMessage("Letra guardada: $savedLabel")
      refreshAll()
    }.onFailure { err ->
      emitMessage(err.message ?: "No se pudo guardar el archivo .lrc")
    }
    return result
  }

  suspend fun autoLookupOnlineForTrack(
    item: FileItem,
    metadata: AudioTrackMetadata?,
    needCover: Boolean,
    needLyrics: Boolean,
  ): OnlineAutoLookupResult {
    val cached = audioLibraryRepo.getCachedEntry(item)
    var lyricsText = if (needLyrics) cached?.cachedLyrics?.takeIf { it.isNotBlank() } else null
    var lyricsSynced = cached?.lyricsSynced ?: false
    var lyricsSource = cached?.lyricsSource
    var coverUpdated = false

    val stillNeedCover = needCover && cached?.coverLocalPath == null
    val stillNeedLyrics = needLyrics && lyricsText == null
    val cacheKey = audioLibraryRepo.trackCacheKey(item)
    if ((!stillNeedCover && !stillNeedLyrics) || cacheKey in autoCheckedTrackKeys) {
      return OnlineAutoLookupResult(
        lyricsText = lyricsText,
        lyricsSynced = lyricsSynced,
        lyricsSource = lyricsSource,
        coverUpdated = false,
      )
    }
    autoCheckedTrackKeys.add(cacheKey)

    val parsed = OnlineMediaLookupRepository.parseTrackQuery(item.name, metadata)
    coroutineScope {
      val coverTask = if (stillNeedCover) {
        async {
          val list = onlineMediaRepo.searchCoverArt(parsed.title, parsed.artist, parsed.album).getOrDefault(emptyList())
          for (cand in list.take(3)) {
            val bytes = onlineMediaRepo.downloadImageBytes(cand.artworkUrl).getOrNull() ?: continue
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            audioLibraryRepo.saveCachedCover(item, bytes, cand.artworkUrl, cand.source)
            audioPlaybackController.updateActiveCoverArt(item, bmp)
            return@async true
          }
          false
        }
      } else null

      val lyricsTask = if (stillNeedLyrics) {
        async {
          val durationSec = metadata?.durationMs?.takeIf { it > 0L }?.let { (it / 1000L).toInt() }
          val list = onlineMediaRepo.searchLyrics(
            title = parsed.title,
            artist = parsed.artist,
            album = parsed.album,
            durationSec = durationSec,
          ).getOrDefault(emptyList())
          val best = list.firstOrNull()
          if (best != null && best.bestText.isNotBlank()) {
            audioLibraryRepo.saveCachedLyrics(item, best.bestText, best.hasSynced, best.source)
            Triple(best.bestText, best.hasSynced, "${best.source} (en línea)")
          } else {
            null
          }
        }
      } else null

      coverUpdated = coverTask?.await() ?: false
      val fetchedLyrics = lyricsTask?.await()
      if (fetchedLyrics != null) {
        lyricsText = fetchedLyrics.first
        lyricsSynced = fetchedLyrics.second
        lyricsSource = fetchedLyrics.third
      }
    }

    return OnlineAutoLookupResult(
      lyricsText = lyricsText,
      lyricsSynced = lyricsSynced,
      lyricsSource = lyricsSource,
      coverUpdated = coverUpdated,
    )
  }

  suspend fun searchOnlineCovers(
    title: String?,
    artist: String?,
    album: String?,
    freeQuery: String?,
  ): Result<List<OnlineCoverCandidate>> = onlineMediaRepo.searchCoverArt(title, artist, album, freeQuery)

  suspend fun applyOnlineCover(
    item: FileItem,
    candidate: OnlineCoverCandidate,
    saveToFolder: Boolean,
  ): Result<String> {
    val bytesResult = onlineMediaRepo.downloadImageBytes(candidate.artworkUrl)
    val bytes = bytesResult.getOrElse { return Result.failure(it) }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      ?: return Result.failure(IllegalStateException("No se pudo decodificar la imagen"))

    audioLibraryRepo.saveCachedCover(item, bytes, candidate.artworkUrl, candidate.source)
    audioPlaybackController.updateActiveCoverArt(item, bmp)

    return if (saveToFolder) {
      repo.saveCoverArtForAudio(item, bytes).onSuccess {
        refreshAll()
      }.map { saved ->
        "Portada guardada: $saved"
      }
    } else {
      Result.success("Portada aplicada desde ${candidate.source}")
    }
  }

  suspend fun searchOnlineLyrics(
    title: String?,
    artist: String?,
    album: String?,
    durationSec: Int?,
    freeQuery: String?,
  ): Result<List<OnlineLyricsCandidate>> = onlineMediaRepo.searchLyrics(title, artist, album, durationSec, freeQuery)

  suspend fun cacheOnlineLyrics(item: FileItem, text: String, isSynced: Boolean, source: String) {
    audioLibraryRepo.saveCachedLyrics(item, text, isSynced, source)
  }

  fun createPlaylist(name: String, tracks: List<FileItem>) {
    viewModelScope.launch {
      audioLibraryRepo.createPlaylist(name, tracks)
        .onSuccess { emitMessage("Lista \"$name\" guardada") }
        .onFailure { emitMessage(it.message ?: "No se pudo crear la lista") }
    }
  }

  fun deletePlaylist(playlistId: Long) {
    viewModelScope.launch {
      audioLibraryRepo.deletePlaylist(playlistId)
      emitMessage("Lista eliminada")
    }
  }

  fun addTrackToPlaylist(playlistId: Long, item: FileItem) {
    viewModelScope.launch {
      audioLibraryRepo.addTracksToPlaylist(playlistId, listOf(item))
      emitMessage("Añadida a la lista")
    }
  }

  fun removeTrackFromPlaylist(entryId: Long) {
    viewModelScope.launch {
      audioLibraryRepo.removeTrackFromPlaylist(entryId)
    }
  }

  fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>> =
    audioLibraryRepo.tracksForPlaylistFlow(playlistId)

  fun playPlaylist(playlistId: Long) {
    viewModelScope.launch {
      val tracks = audioLibraryRepo.getPlaylistTracksOnce(playlistId)
      if (tracks.isEmpty()) {
        emitMessage("La lista está vacía")
        return@launch
      }
      val first = tracks.first()
      openStagedOrDirect(first) { staged ->
        val queue = tracks.map { if (it.id == first.id) staged else it }
        audioPlaybackController.playQueue(queue, 0, 0L)
        _isAudioPlayerExpanded.value = true
      }
    }
  }

  fun playHistoryEntry(entry: PlaybackHistoryEntity, resumeSavedPosition: Boolean) {
    val item = with(audioLibraryRepo) { entry.toFileItem() }
    val pos = if (resumeSavedPosition) entry.lastPositionMs else 0L
    openStagedOrDirect(item) { staged ->
      audioPlaybackController.playTrack(staged, listOf(staged), pos)
      _isAudioPlayerExpanded.value = true
    }
  }

  fun clearPlaybackHistory() {
    viewModelScope.launch {
      audioLibraryRepo.clearHistory()
      emitMessage("Historial limpiado")
    }
  }

  fun closeVideoPreview() {
    _previewVideoItem.value = null
  }

  fun closeCsvPreview() {
    _previewCsvItem.value = null
  }

  fun closeFontPreview() {
    _previewFontItem.value = null
  }

  fun closeZipPreview() {
    _previewZipItem.value = null
  }

  fun closeHexPreview() {
    _previewHexItem.value = null
  }

  fun switchCsvToTextEditor(item: FileItem, content: String) {
    _previewCsvItem.value = null
    _previewTextItem.value = item to content
  }

  fun showProperties(item: FileItem?) {
    _propertiesItem.value = item
    _propertiesHashes.value = null
  }

  fun computeHashesForProperties(item: FileItem) {
    viewModelScope.launch {
      _isComputingHashes.value = true
      repo.computeFileHashes(item).onSuccess {
        _propertiesHashes.value = it
      }.onFailure {
        emitMessage("No se pudieron calcular los hashes")
      }
      _isComputingHashes.value = false
    }
  }

  fun runGlobalSearch(query: String, filterType: FileType?) {
    viewModelScope.launch {
      val favs = favorites.first()
      val hidden = showHiddenFiles.first()
      _globalSearchResults.value = repo.searchAllFiles(query, filterType, favs, hidden)
    }
  }

  fun batchRename(
    paneId: PaneId,
    items: List<FileItem>,
    findText: String,
    replaceText: String,
    prefix: String,
    useCounter: Boolean,
    startNumber: Int,
  ) {
    viewModelScope.launch {
      repo.batchRename(items, findText, replaceText, prefix, useCounter, startNumber).onSuccess { count ->
        clearSelection(paneId)
        refreshAll()
        emitMessage("$count archivo(s) renombrados")
      }.onFailure {
        emitMessage("Error en el renombrado múltiple")
      }
    }
  }

  fun previewBatchRenameName(
    item: FileItem,
    findText: String,
    replaceText: String,
    prefix: String,
    useCounter: Boolean,
    number: Int,
  ): String = repo.computeBatchNewName(item.name, item.isDirectory, findText, replaceText, prefix, useCounter, number)

  fun renameItem(item: FileItem, newName: String) {
    viewModelScope.launch {
      repo.renameItem(item, newName).onSuccess {
        emitMessage("Renombrado a $newName")
        refreshAll()
      }.onFailure {
        emitMessage(it.message ?: "No se pudo renombrar")
      }
    }
  }

  fun toggleFavorite(item: FileItem) {
    viewModelScope.launch {
      prefs.toggleFavorite(item.path)
    }
  }

  fun copyToClipboard(paneId: PaneId, items: List<FileItem>, isCut: Boolean) {
    if (items.isEmpty()) return
    _clipboard.value = ClipboardState(items = items, isCut = isCut)
    clearSelection(paneId)
    val actionWord = if (isCut) "cortado(s)" else "copiado(s)"
    emitMessage("${items.size} elemento(s) $actionWord al portapapeles")
  }

  fun pasteClipboard(paneId: PaneId) {
    val clip = _clipboard.value ?: return
    val targetDir = resolveTargetDirForLocation(getPaneState(paneId).location) ?: run {
      emitMessage("Abre una carpeta local para pegar aquí")
      return
    }
    executeTransfer(clip.items, targetDir, isMove = clip.isCut)
    if (clip.isCut) _clipboard.value = null
  }

  fun clearClipboard() {
    _clipboard.value = null
  }

  fun handleDragDropComplete(session: ActiveDragSession, target: DropTarget?) {
    if (target == null) return
    val isMove = session.mode == DragOperationMode.MOVE

    when (target) {
      is DropTarget.FolderTarget -> {
        executeTransfer(session.items, target.folderPath, isMove = isMove)
      }
      is DropTarget.HomeTileTarget -> {
        if (target.category == FileCategory.TRASH) {
          moveToTrash(session.sourcePaneId, session.items)
        } else if (target.targetDirPath != null) {
          executeTransfer(session.items, target.targetDirPath, isMove = isMove)
        }
      }
      is DropTarget.PaneAreaTarget -> {
        val destDir = target.targetDirPath ?: return
        executeTransfer(session.items, destDir, isMove = isMove)
      }
    }
    clearSelection(session.sourcePaneId)
  }

  private fun executeTransfer(
    items: List<FileItem>,
    targetDir: String,
    isMove: Boolean,
    conflictStrategy: ConflictStrategy? = null,
  ) {
    viewModelScope.launch {
      when (val result = repo.transferItems(items, targetDir, isMove, conflictStrategy)) {
        is TransferResult.Success -> {
          refreshAll()
          notificationManager.notifyOperation("Transferencia completada", result.undoAction.description)
          _snackbarEvents.emit(
            SnackbarEvent(
              message = result.undoAction.description,
              undoAction = result.undoAction,
            )
          )
        }
        is TransferResult.Conflict -> {
          _pendingConflict.value =
            PendingConflict(
              conflictingNames = result.conflictingNames,
              items = result.items,
              targetDir = result.targetDir,
              isMove = result.isMove,
            )
        }
        is TransferResult.Error -> {
          emitMessage(result.message)
        }
      }
    }
  }

  fun resolvePendingConflict(strategy: ConflictStrategy) {
    val conflict = _pendingConflict.value ?: return
    _pendingConflict.value = null
    if (strategy != ConflictStrategy.CANCEL) {
      executeTransfer(conflict.items, conflict.targetDir, conflict.isMove, strategy)
    }
  }

  fun moveToTrash(paneId: PaneId, items: List<FileItem>) {
    if (items.isEmpty()) return
    val state = getPaneState(paneId)
    val inTrash = state.location == PaneLocation.Category(FileCategory.TRASH)
    viewModelScope.launch {
      if (inTrash) {
        repo.deletePermanently(items).onSuccess { count ->
          clearSelection(paneId)
          refreshAll()
          emitMessage("$count elemento(s) eliminados permanentemente")
        }.onFailure {
          emitMessage(it.message ?: "No se pudo eliminar")
        }
      } else {
        repo.moveToTrash(items).onSuccess { undo ->
          clearSelection(paneId)
          refreshAll()
          _snackbarEvents.emit(SnackbarEvent(undo.description, undo))
        }.onFailure {
          emitMessage(it.message ?: "No se pudo enviar a la papelera")
        }
      }
    }
  }

  fun deletePermanentlyDirect(paneId: PaneId, items: List<FileItem>) {
    if (items.isEmpty()) return
    viewModelScope.launch {
      repo.deletePermanently(items).onSuccess { count ->
        clearSelection(paneId)
        refreshAll()
        emitMessage("$count elemento(s) eliminados permanentemente")
      }.onFailure {
        emitMessage(it.message ?: "Error al eliminar")
      }
    }
  }

  fun restoreFromTrash(paneId: PaneId, items: List<FileItem>) {
    viewModelScope.launch {
      repo.restoreFromTrash(items).onSuccess { count ->
        clearSelection(paneId)
        refreshAll()
        emitMessage("$count elemento(s) restaurados")
      }
    }
  }

  fun emptyTrash() {
    viewModelScope.launch {
      repo.emptyTrash().onSuccess { count ->
        refreshAll()
        emitMessage("Papelera vaciada ($count elementos)")
      }
    }
  }

  fun compressItems(paneId: PaneId, items: List<FileItem>, zipName: String) {
    val state = getPaneState(paneId)
    val targetDir = resolveTargetDirForLocation(state.location) ?: items.firstOrNull()?.parentPath ?: return
    viewModelScope.launch {
      repo.compressToZip(items, targetDir, zipName).onSuccess { file ->
        clearSelection(paneId)
        refreshAll()
        emitMessage("Comprimido en ${file.name}")
        notificationManager.notifyOperation("Archivo ZIP creado", file.name)
      }.onFailure {
        emitMessage(it.message ?: "Error al comprimir")
      }
    }
  }

  fun extractZipItem(paneId: PaneId, zipItem: FileItem) {
    val targetDir = resolveTargetDirForLocation(getPaneState(paneId).location) ?: zipItem.parentPath
    viewModelScope.launch {
      repo.extractZip(zipItem, targetDir).onSuccess { folder ->
        refreshAll()
        emitMessage("Extraído en ${folder.name}/")
        notificationManager.notifyOperation("ZIP extraído", "Extraído en ${folder.name}/")
      }.onFailure {
        emitMessage(it.message ?: "No se pudo extraer el ZIP")
      }
    }
  }

  fun undo(action: UndoAction) {
    viewModelScope.launch {
      repo.undoAction(action).onSuccess {
        refreshAll()
        emitMessage("Acción deshecha")
      }
    }
  }

  fun importUris(paneId: PaneId, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val targetDir =
      resolveTargetDirForLocation(getPaneState(paneId).location) ?: repo.downloadsDir.absolutePath
    viewModelScope.launch {
      repo.importUris(uris, targetDir).onSuccess { count ->
        refreshAll()
        emitMessage("$count archivo(s) importados")
        notificationManager.notifyOperation("Importación completada", "$count archivo(s) importados")
      }.onFailure {
        emitMessage("Error al importar archivos")
      }
    }
  }

  fun linkSafTree(treeUri: Uri) {
    val app = getApplication<Application>()
    runCatching {
      val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
      app.contentResolver.takePersistableUriPermission(treeUri, flags)
    }
    val name = repo.resolveTreeDisplayName(treeUri)
    viewModelScope.launch {
      prefs.addLinkedSafUri("${treeUri}|$name")
      emitMessage("Carpeta \"$name\" vinculada")
    }
  }

  fun unlinkSafTree(folder: SafLinkedFolder) {
    viewModelScope.launch {
      prefs.removeLinkedSafUri("${folder.treeUri}|${folder.displayName}")
      emitMessage("Carpeta \"${folder.displayName}\" desvinculada")
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { prefs.setThemeMode(mode) }
  }

  fun setShowHiddenFiles(show: Boolean) {
    viewModelScope.launch { prefs.setShowHidden(show) }
  }

  fun setAutoFetchCoverArt(enabled: Boolean) {
    viewModelScope.launch { prefs.setAutoFetchCoverArt(enabled) }
  }

  fun setAutoFetchLyrics(enabled: Boolean) {
    viewModelScope.launch { prefs.setAutoFetchLyrics(enabled) }
  }

  private fun getPaneState(paneId: PaneId): PaneUiState =
    if (paneId == PaneId.PRIMARY) _pane1.value else _pane2.value

  private inline fun updatePaneState(
    paneId: PaneId,
    transform: (PaneUiState) -> PaneUiState,
  ) {
    if (paneId == PaneId.PRIMARY) {
      _pane1.update(transform)
    } else {
      _pane2.update(transform)
    }
  }

  private fun emitMessage(message: String) {
    _snackbarEvents.tryEmit(SnackbarEvent(message))
  }
}
