package com.example.ui.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.data.DragOperationMode
import com.example.data.FileCategory
import com.example.data.FileItem
import java.io.File

sealed interface DropTarget {
  val id: String
  val paneId: PaneId
  val bounds: Rect
  val label: String

  data class FolderTarget(
    override val id: String,
    override val paneId: PaneId,
    val folderPath: String,
    override val label: String,
    override val bounds: Rect,
  ) : DropTarget

  data class HomeTileTarget(
    override val id: String,
    override val paneId: PaneId,
    val category: FileCategory,
    val targetDirPath: String?,
    override val label: String,
    override val bounds: Rect,
  ) : DropTarget

  data class PaneAreaTarget(
    override val id: String,
    override val paneId: PaneId,
    val targetDirPath: String?,
    override val label: String,
    override val bounds: Rect,
  ) : DropTarget
}

data class ActiveDragSession(
  val sourcePaneId: PaneId,
  val items: List<FileItem>,
  val pointerPositionInRoot: Offset,
  val mode: DragOperationMode,
)

@Stable
class DragDropController {
  var activeSession by mutableStateOf<ActiveDragSession?>(null)
    private set

  private val folderTargets = mutableStateMapOf<String, DropTarget.FolderTarget>()
  private val homeTileTargets = mutableStateMapOf<String, DropTarget.HomeTileTarget>()
  private val paneAreaTargets = mutableStateMapOf<PaneId, DropTarget.PaneAreaTarget>()

  var hoveredTarget by mutableStateOf<DropTarget?>(null)
    private set

  fun registerFolderTarget(target: DropTarget.FolderTarget) {
    folderTargets[target.id] = target
  }

  fun unregisterFolderTarget(id: String) {
    folderTargets.remove(id)
  }

  fun registerHomeTileTarget(target: DropTarget.HomeTileTarget) {
    homeTileTargets[target.id] = target
  }

  fun unregisterHomeTileTarget(id: String) {
    homeTileTargets.remove(id)
  }

  fun registerPaneAreaTarget(target: DropTarget.PaneAreaTarget) {
    paneAreaTargets[target.paneId] = target
  }

  fun unregisterPaneAreaTarget(paneId: PaneId) {
    paneAreaTargets.remove(paneId)
  }

  fun startDrag(
    sourcePaneId: PaneId,
    items: List<FileItem>,
    startPositionInRoot: Offset,
    mode: DragOperationMode,
  ) {
    if (items.isEmpty()) return
    activeSession = ActiveDragSession(
      sourcePaneId = sourcePaneId,
      items = items,
      pointerPositionInRoot = startPositionInRoot,
      mode = mode,
    )
    updateHoveredTarget()
  }

  fun updateDrag(positionInRoot: Offset) {
    val current = activeSession ?: return
    activeSession = current.copy(pointerPositionInRoot = positionInRoot)
    updateHoveredTarget()
  }

  fun updateMode(mode: DragOperationMode) {
    val current = activeSession ?: return
    activeSession = current.copy(mode = mode)
    updateHoveredTarget()
  }

  fun endDrag(): Pair<ActiveDragSession, DropTarget?>? {
    val session = activeSession ?: return null
    val target = hoveredTarget
    activeSession = null
    hoveredTarget = null
    return session to target
  }

  fun cancelDrag() {
    activeSession = null
    hoveredTarget = null
  }

  private fun updateHoveredTarget() {
    val session = activeSession ?: run {
      hoveredTarget = null
      return
    }
    val point = session.pointerPositionInRoot
    val draggedPaths = session.items.map { it.path }.toSet()

    // 1. Specific Folder item (highest precision)
    val folderHit = folderTargets.values.firstOrNull { target ->
      target.bounds.contains(point) && isValidDestination(session, target.folderPath, draggedPaths)
    }
    if (folderHit != null) {
      hoveredTarget = folderHit
      return
    }

    // 2. Home category tile (e.g. Descargas, Documentos, Papelera)
    val tileHit = homeTileTargets.values.firstOrNull { target ->
      target.bounds.contains(point) &&
        (target.category == FileCategory.TRASH ||
          (target.targetDirPath != null && isValidDestination(session, target.targetDirPath, draggedPaths)))
    }
    if (tileHit != null) {
      hoveredTarget = tileHit
      return
    }

    // 3. Pane area drop target
    val paneHit = paneAreaTargets.values.firstOrNull { target ->
      target.bounds.contains(point) &&
        target.targetDirPath != null &&
        isValidDestination(session, target.targetDirPath, draggedPaths)
    }
    hoveredTarget = paneHit
  }

  private fun isValidDestination(
    session: ActiveDragSession,
    destPath: String,
    draggedPaths: Set<String>,
  ): Boolean {
    if (destPath in draggedPaths) return false
    val destCanonical = runCatching { File(destPath).canonicalPath }.getOrDefault(destPath)
    for (item in session.items) {
      if (!item.isSafUri && item.isDirectory) {
        val srcCanonical = runCatching { File(item.path).canonicalPath }.getOrDefault(item.path)
        if (destCanonical == srcCanonical || destCanonical.startsWith("$srcCanonical${File.separator}")) {
          return false
        }
      }
      if (session.mode == DragOperationMode.MOVE && !item.isSafUri && item.parentPath == destPath) {
        return false
      }
    }
    return true
  }
}
