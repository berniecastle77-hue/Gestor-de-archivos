package com.example.ui.state

import com.example.data.DuplicateGroup
import com.example.data.FileCategory
import com.example.data.FileItem
import com.example.data.SortField
import com.example.data.SortOrder
import com.example.data.ViewMode

enum class PaneId(val label: String) {
  PRIMARY("Ventana 1"),
  SECONDARY("Ventana 2"),
}

sealed interface PaneLocation {
  data object Home : PaneLocation

  data class Folder(
    val path: String,
    val title: String,
  ) : PaneLocation

  data class Category(
    val category: FileCategory,
  ) : PaneLocation

  data class SafFolder(
    val treeUri: String,
    val documentId: String?,
    val title: String,
    val breadcrumbs: List<Pair<String?, String>>,
  ) : PaneLocation

  data object Analyzer : PaneLocation
}

data class PaneUiState(
  val paneId: PaneId,
  val location: PaneLocation = PaneLocation.Home,
  val backStack: List<PaneLocation> = emptyList(),
  val items: List<FileItem> = emptyList(),
  val largeFiles: List<FileItem> = emptyList(),
  val duplicateGroups: List<DuplicateGroup> = emptyList(),
  val isLoading: Boolean = false,
  val searchQuery: String = "",
  val isSearchActive: Boolean = false,
  val sortField: SortField = SortField.NAME,
  val sortOrder: SortOrder = SortOrder.ASC,
  val viewMode: ViewMode = ViewMode.LIST,
  val selectedIds: Set<String> = emptySet(),
  val errorMessage: String? = null,
) {
  val isMultiSelect: Boolean
    get() = selectedIds.isNotEmpty()

  val canNavigateBack: Boolean
    get() = backStack.isNotEmpty() || location != PaneLocation.Home

  val visibleItems: List<FileItem>
    get() {
      val queried =
        if (searchQuery.isBlank()) {
          items
        } else {
          items.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
        }
      return sortItems(queried, sortField, sortOrder)
    }

  private fun sortItems(
    list: List<FileItem>,
    field: SortField,
    order: SortOrder,
  ): List<FileItem> {
    val comparator =
      Comparator<FileItem> { a, b ->
        // Always keep folders before files
        if (a.isDirectory != b.isDirectory) {
          return@Comparator if (a.isDirectory) -1 else 1
        }
        val base =
          when (field) {
            SortField.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
            SortField.DATE -> a.lastModified.compareTo(b.lastModified)
            SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
            SortField.TYPE -> a.fileType.name.compareTo(b.fileType.name)
          }
        if (order == SortOrder.ASC) base else -base
      }
    return list.sortedWith(comparator)
  }
}
