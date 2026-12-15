package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.FileType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchRenameSheet(
  items: List<FileItem>,
  previewNameProvider: (FileItem, String, String, String, Boolean, Int) -> String,
  onConfirm: (findText: String, replaceText: String, prefix: String, useCounter: Boolean, startNumber: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var findText by remember { mutableStateOf("") }
  var replaceText by remember { mutableStateOf("") }
  var prefix by remember { mutableStateOf("") }
  var useCounter by remember { mutableStateOf(true) }
  var startText by remember { mutableStateOf("1") }
  val startNumber = startText.toIntOrNull() ?: 1
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp)
        .navigationBarsPadding()
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Renombrado múltiple (${items.size})",
        style = MaterialTheme.typography.titleLarge,
      )
      OutlinedTextField(
        value = prefix,
        onValueChange = { prefix = it },
        label = { Text("Añadir prefijo") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = findText,
          onValueChange = { findText = it },
          label = { Text("Buscar") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = replaceText,
          onValueChange = { replaceText = it },
          label = { Text("Reemplazar") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = useCounter, onCheckedChange = { useCounter = it })
          Text("Numerar (_1, _2...)", style = MaterialTheme.typography.bodyMedium)
        }
        if (useCounter) {
          OutlinedTextField(
            value = startText,
            onValueChange = { if (it.all(Char::isDigit)) startText = it },
            label = { Text("Inicio") },
            singleLine = true,
            modifier = Modifier.width(84.dp),
          )
        }
      }
      Text(
        text = "Vista previa:",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 120.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(items.take(5)) { item ->
          val idx = items.indexOf(item)
          val newName = previewNameProvider(item, findText, replaceText, prefix, useCounter, startNumber + idx)
          Text(
            text = "${item.name} → $newName",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) { Text("Cancelar") }
        Spacer(modifier = Modifier.width(8.dp))
        Button(onClick = { onConfirm(findText, replaceText, prefix, useCounter, startNumber) }) {
          Text("Renombrar")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
  results: List<FileItem>,
  onSearch: (String, FileType?) -> Unit,
  onSelectResult: (FileItem) -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  var query by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf<FileType?>(null) }

  LaunchedEffect(query, selectedType) {
    onSearch(query, selectedType)
  }

  val filterOptions = listOf(
    null to "Todos",
    FileType.IMAGE to "Imágenes",
    FileType.DOCUMENT to "Docs",
    FileType.PDF to "PDF",
    FileType.CODE to "Código",
    FileType.SPREADSHEET to "Tablas",
    FileType.AUDIO to "Audio",
    FileType.VIDEO to "Vídeo",
    FileType.ARCHIVE to "ZIP",
    FileType.APK to "APK",
  )

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar en todo...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
              if (query.isNotEmpty()) {
                IconButton(onClick = { query = "" }) {
                  Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(end = 8.dp)
              .testTag("global_search_input"),
          )
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        filterOptions.forEach { (type, label) ->
          FilterChip(
            selected = selectedType == type,
            onClick = { selectedType = type },
            label = { Text(label) },
          )
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (results.isEmpty()) {
          item {
            Text(
              text = "Sin resultados para esta búsqueda",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        } else {
          items(results, key = { it.id }) { item ->
            Surface(
              onClick = {
                onClose()
                onSelectResult(item)
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FileIconBadge(item = item, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = item.parentPath.substringAfter("Almacenamiento", item.parentPath).ifEmpty { "/" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (!item.isDirectory) {
                  Text(
                    text = FileFormatters.formatSize(item.sizeBytes),
                    style = MaterialTheme.typography.labelMedium,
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
