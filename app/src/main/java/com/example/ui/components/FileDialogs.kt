package com.example.ui.components

import android.net.Uri
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ConflictStrategy
import com.example.data.FileFormatters
import com.example.data.FileHashes
import com.example.data.FileItem
import com.example.data.ThemeMode
import com.example.shizuku.ShizukuConnectionStatus
import com.example.shizuku.ShizukuState
import com.example.ui.viewmodel.PendingConflict
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextInputSheet(
  title: String,
  label: String,
  initialValue: String = "",
  confirmLabel: String = "Aceptar",
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var value by remember { mutableStateOf(initialValue) }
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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleLarge)
      OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) { Text("Cancelar") }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = { onConfirm(value) },
          enabled = value.trim().isNotEmpty(),
        ) {
          Text(confirmLabel)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateFileSheet(
  onConfirm: (name: String, content: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf("Nota.txt") }
  var contentValue by remember { mutableStateOf(TextFieldValue("")) }
  val isHtml = remember(name) { HtmlEditorAssist.isHtmlFileName(name) }
  val activeSuggestion = remember(isHtml, contentValue) {
    if (isHtml && contentValue.selection.collapsed) {
      HtmlEditorAssist.findSuggestionAtCursor(contentValue.text, contentValue.selection.start)
    } else null
  }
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
      Text("Nuevo archivo de texto", style = MaterialTheme.typography.titleLarge)
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Nombre (.txt, .html, .json, .csv...)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      if (isHtml) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (activeSuggestion != null) {
            AssistChip(
              onClick = {
                contentValue = HtmlEditorAssist.applySuggestion(contentValue, activeSuggestion)
              },
              leadingIcon = {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              label = { Text("${activeSuggestion.definition.label} (${activeSuggestion.definition.description})") },
            )
          } else {
            AssistChip(
              onClick = {
                contentValue = HtmlEditorAssist.insertSnippetAtSelection(
                  contentValue,
                  HtmlEditorAssist.snippets.first(),
                )
              },
              leadingIcon = {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              label = { Text("Insertar estructura HTML5 (! + Enter)") },
            )
          }
        }
      }
      OutlinedTextField(
        value = contentValue,
        onValueChange = { next ->
          if (isHtml) {
            val expanded = HtmlEditorAssist.handleAutoExpandOnEnter(contentValue, next)
            contentValue = expanded?.updatedValue ?: next
          } else {
            contentValue = next
          }
        },
        label = {
          Text(if (isHtml) "Contenido HTML (escribe ! y Enter para estructura base)" else "Contenido")
        },
        minLines = 4,
        maxLines = 8,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) { Text("Cancelar") }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = { onConfirm(name, contentValue.text) },
          enabled = name.trim().isNotEmpty(),
        ) {
          Text("Crear")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextViewerEditorScreen(
  item: FileItem,
  initialContent: String,
  onSave: (String) -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  var isEditing by remember { mutableStateOf(false) }
  var isHtmlPreview by remember { mutableStateOf(false) }
  var editedField by remember(initialContent) { mutableStateOf(TextFieldValue(initialContent)) }
  var lastUndoBeforeExpand by remember { mutableStateOf<TextFieldValue?>(null) }
  var showFind by remember { mutableStateOf(false) }
  var findQuery by remember { mutableStateOf("") }

  val isHtmlFile = remember(item.extension) { HtmlEditorAssist.isHtmlExtension(item.extension) }
  val canEditDirect = !item.isSafUri && item.extension !in setOf("docx", "odt", "pptx", "epub")

  val editedText = editedField.text
  val lineCount = remember(editedText) { if (editedText.isEmpty()) 0 else editedText.lines().size }
  val wordCount = remember(editedText) {
    editedText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
  }
  val matchCount = remember(editedText, findQuery) {
    if (findQuery.isBlank()) 0
    else Regex(Regex.escape(findQuery), RegexOption.IGNORE_CASE).findAll(editedText).count()
  }
  val htmlSuggestion = remember(isEditing, isHtmlFile, editedField) {
    if (isEditing && isHtmlFile && editedField.selection.collapsed) {
      HtmlEditorAssist.findSuggestionAtCursor(editedField.text, editedField.selection.start)
    } else {
      null
    }
  }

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
          Column {
            Text(
              text = item.name,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "$lineCount líneas · $wordCount palabras",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          if (isHtmlFile) {
            IconButton(
              onClick = { isHtmlPreview = !isHtmlPreview },
              modifier = Modifier.testTag("html_preview_toggle"),
            ) {
              Icon(
                imageVector = if (isHtmlPreview) Icons.Rounded.Code else Icons.Rounded.Visibility,
                contentDescription = if (isHtmlPreview) "Ver código" else "Vista previa HTML",
              )
            }
          }
          if (!isHtmlPreview) {
            IconButton(onClick = { showFind = !showFind }) {
              Icon(Icons.Rounded.Search, contentDescription = "Buscar en archivo")
            }
          }
          if (canEditDirect) {
            if (isEditing) {
              FilledTonalButton(
                onClick = {
                  onSave(editedText)
                  isEditing = false
                  lastUndoBeforeExpand = null
                },
                modifier = Modifier.padding(end = 4.dp),
              ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Guardar")
              }
            } else {
              IconButton(
                onClick = {
                  isHtmlPreview = false
                  isEditing = true
                },
                modifier = Modifier.testTag("edit_text_button"),
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Editar texto")
              }
            }
          }
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
          IconButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "Abrir con")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isHtmlPreview && isHtmlFile) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxSize(),
        ) {
          AndroidView(
            factory = { ctx ->
              WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
              }
            },
            update = { webView ->
              webView.loadDataWithBaseURL(null, editedText, "text/html", "utf-8", null)
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      } else {
        AnimatedVisibility(visible = showFind) {
          OutlinedTextField(
            value = findQuery,
            onValueChange = { findQuery = it },
            label = { Text("Buscar en el texto ($matchCount coinc.)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (isEditing) {
          if (isHtmlFile) {
            AnimatedVisibility(visible = htmlSuggestion != null || lastUndoBeforeExpand != null) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  val match = htmlSuggestion
                  if (match != null) {
                    Row(
                      modifier = Modifier
                        .weight(1f)
                        .clickable {
                          lastUndoBeforeExpand = editedField
                          editedField = HtmlEditorAssist.applySuggestion(editedField, match)
                        },
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                      Column {
                        Text(
                          text = "Sugerencia: ${match.definition.label}",
                          style = MaterialTheme.typography.labelLarge,
                          fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                          text = "${match.definition.description} (toca o pulsa Enter)",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    FilledTonalButton(
                      onClick = {
                        lastUndoBeforeExpand = editedField
                        editedField = HtmlEditorAssist.applySuggestion(editedField, match)
                      },
                      modifier = Modifier.testTag("html_apply_suggestion_button"),
                    ) {
                      Text("Insertar")
                    }
                  } else if (lastUndoBeforeExpand != null) {
                    Text(
                      text = "Estructura HTML insertada",
                      style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(
                      onClick = {
                        editedField = lastUndoBeforeExpand ?: editedField
                        lastUndoBeforeExpand = null
                      },
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Deshacer")
                    }
                  }
                }
              }
            }
          }

          OutlinedTextField(
            value = editedField,
            onValueChange = { next ->
              if (isHtmlFile) {
                val expanded = HtmlEditorAssist.handleAutoExpandOnEnter(editedField, next)
                if (expanded != null) {
                  lastUndoBeforeExpand = next
                  editedField = expanded.updatedValue
                } else {
                  lastUndoBeforeExpand = null
                  editedField = next
                }
              } else {
                editedField = next
              }
            },
            placeholder = {
              if (isHtmlFile) {
                Text("Escribe ! y pulsa Enter para insertar la estructura HTML5 base...")
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .then(if (!isHtmlFile) Modifier.imePadding() else Modifier)
              .testTag("text_editor_field"),
            textStyle = MaterialTheme.typography.labelMedium,
          )

          if (isHtmlFile) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              HtmlEditorAssist.quickBarSnippets.forEach { snippet ->
                AssistChip(
                  onClick = {
                    lastUndoBeforeExpand = editedField
                    editedField = HtmlEditorAssist.insertSnippetAtSelection(editedField, snippet)
                  },
                  label = { Text(snippet.label) },
                )
              }
            }
          }
        } else {
          val displayedLines = remember(editedText, findQuery) {
            val allLines = editedText.lines()
            if (findQuery.isBlank()) allLines.take(800)
            else allLines.filter { it.contains(findQuery, ignoreCase = true) }.take(800)
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState()),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              if (displayedLines.isEmpty()) {
                Text("(Sin contenido o sin coincidencias)", style = MaterialTheme.typography.bodyMedium)
              } else {
                displayedLines.forEachIndexed { idx, line ->
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                      text = "${idx + 1}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                      modifier = Modifier.width(32.dp),
                    )
                    Text(
                      text = line,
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagePreviewScreen(
  item: FileItem,
  dimensions: Pair<Int, Int>?,
  onShare: () -> Unit,
  onOpenExternal: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val modelData: Any = if (item.isSafUri) Uri.parse(item.path) else File(item.path)
  var scale by remember { mutableFloatStateOf(1f) }
  var rotation by remember { mutableFloatStateOf(0f) }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = Color(0xFF0B0E14),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color(0xFF11151E),
          titleContentColor = Color.White,
          navigationIconContentColor = Color.White,
          actionIconContentColor = Color.White,
        ),
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = {
          Column {
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dimText = if (dimensions != null) " · ${dimensions.first}×${dimensions.second} px" else ""
            Text(
              text = "${FileFormatters.formatSize(item.sizeBytes)}$dimText",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.7f),
            )
          }
        },
        actions = {
          IconButton(onClick = { rotation = (rotation + 90f) % 360f }) {
            Icon(Icons.Rounded.RotateRight, contentDescription = "Rotar 90°")
          }
          IconButton(onClick = { scale = if (scale > 1.2f) 1f else 2f }) {
            Icon(Icons.Rounded.ZoomIn, contentDescription = "Alternar zoom")
          }
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
          IconButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "Abrir con")
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .clipToBounds()
        .pointerInput(Unit) {
          detectTransformGestures { _, _, zoom, _ ->
            scale = (scale * zoom).coerceIn(1f, 4f)
          }
        },
      contentAlignment = Alignment.Center,
    ) {
      AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(modelData).crossfade(true).build(),
        contentDescription = item.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer(
            scaleX = scale,
            scaleY = scale,
            rotationZ = rotation,
          ),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesScreen(
  item: FileItem,
  hashes: FileHashes?,
  isComputingHashes: Boolean,
  onComputeHashes: () -> Unit,
  onInspectHex: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val clipboardManager = LocalClipboardManager.current

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = { Text("Propiedades", maxLines = 1, overflow = TextOverflow.Ellipsis) },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(18.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        FileIconBadge(item = item, size = 52.dp)
        Column {
          Text(item.name, style = MaterialTheme.typography.titleMedium)
          Text(
            "${item.fileType.label} (${item.extension.uppercase().ifEmpty { "DIR" }})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider()

      PropertyRow("MIME", FileFormatters.guessMimeType(item.name))
      PropertyRow(
        "Tamaño",
        if (item.isDirectory) "${item.childCount} elementos"
        else "${FileFormatters.formatSize(item.sizeBytes)} (${item.sizeBytes} bytes)",
      )
      PropertyRow("Modificado", FileFormatters.formatDate(item.lastModified))
      PropertyRow("Ruta", item.path)
      if (item.originalPathForTrash != null) {
        PropertyRow("Ruta original", item.originalPathForTrash)
      }

      if (!item.isDirectory) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onComputeHashes,
            enabled = !isComputingHashes && hashes == null,
          ) {
            if (isComputingHashes) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (hashes == null) "Calcular MD5/SHA" else "Hashes listos")
          }
          OutlinedButton(onClick = onInspectHex) {
            Text("Ver Hex")
          }
        }

        if (hashes != null) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              HashRow("MD5", hashes.md5) {
                clipboardManager.setText(AnnotatedString(hashes.md5))
              }
              HashRow("SHA-1", hashes.sha1) {
                clipboardManager.setText(AnnotatedString(hashes.sha1))
              }
              HashRow("SHA-256", hashes.sha256) {
                clipboardManager.setText(AnnotatedString(hashes.sha256))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HashRow(label: String, value: String, onCopy: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.labelMedium)
    }
    IconButton(onClick = onCopy) {
      Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar $label")
    }
  }
}

@Composable
private fun PropertyRow(label: String, value: String) {
  Column {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictResolutionSheet(
  conflict: PendingConflict,
  onResolve: (ConflictStrategy) -> Unit,
) {
  val previewNames = conflict.conflictingNames.take(3).joinToString(", ")
  val extraCount = (conflict.conflictingNames.size - 3).coerceAtLeast(0)
  val suffix = if (extraCount > 0) " y $extraCount más" else ""

  ModalBottomSheet(
    onDismissRequest = { onResolve(ConflictStrategy.CANCEL) },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Archivo ya existente", style = MaterialTheme.typography.titleLarge)
      Text(
        "Ya existe en el destino: $previewNames$suffix. ¿Cómo deseas continuar?",
        style = MaterialTheme.typography.bodyMedium,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      ) {
        TextButton(onClick = { onResolve(ConflictStrategy.CANCEL) }) {
          Text("Cancelar")
        }
        OutlinedButton(onClick = { onResolve(ConflictStrategy.KEEP_BOTH) }) {
          Text("Mantener ambos")
        }
        Button(onClick = { onResolve(ConflictStrategy.OVERWRITE) }) {
          Text("Reemplazar")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  themeMode: ThemeMode,
  showHiddenFiles: Boolean,
  hasAllFilesAccess: Boolean,
  hasNotificationPermission: Boolean,
  shizukuState: ShizukuState,
  autoFetchCoverArt: Boolean = true,
  autoFetchLyrics: Boolean = true,
  onSetThemeMode: (ThemeMode) -> Unit,
  onSetShowHidden: (Boolean) -> Unit,
  onSetAutoFetchCoverArt: (Boolean) -> Unit = {},
  onSetAutoFetchLyrics: (Boolean) -> Unit = {},
  onRequestAllFilesAccess: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onRequestShizuku: () -> Unit,
  onOpenShizukuApp: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = { Text("Ajustes") },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(18.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("Apariencia", style = MaterialTheme.typography.titleMedium)
      Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(8.dp)) {
          ThemeMode.entries.forEach { mode ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onSetThemeMode(mode) }
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = themeMode == mode,
                onClick = { onSetThemeMode(mode) },
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(mode.label, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      }

      Text("Explorador", style = MaterialTheme.typography.titleMedium)
      Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSetShowHidden(!showHiddenFiles) }
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Mostrar archivos ocultos", style = MaterialTheme.typography.titleSmall)
            Text(
              "Archivos cuyo nombre empieza por punto (.)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(checked = showHiddenFiles, onCheckedChange = onSetShowHidden)
        }
      }

      Text("Reproductor y búsquedas en línea", style = MaterialTheme.typography.titleMedium)
      Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSetAutoFetchCoverArt(!autoFetchCoverArt) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Buscar carátulas automáticamente", style = MaterialTheme.typography.titleSmall)
              Text(
                "Consulta iTunes y Cover Art Archive si el archivo no tiene portada",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = autoFetchCoverArt, onCheckedChange = onSetAutoFetchCoverArt)
          }

          HorizontalDivider()

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSetAutoFetchLyrics(!autoFetchLyrics) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Buscar letras (.lrc) automáticamente", style = MaterialTheme.typography.titleSmall)
              Text(
                "Consulta LRCLIB si no existe un archivo .lrc local",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = autoFetchLyrics, onCheckedChange = onSetAutoFetchLyrics)
          }
        }
      }

      Text("Permisos del sistema", style = MaterialTheme.typography.titleMedium)
      Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Acceso a todos los archivos", style = MaterialTheme.typography.titleSmall)
              Text(
                if (hasAllFilesAccess) "Concedido (acceso completo al dispositivo)"
                else "Pendiente — necesario para explorar todo el almacenamiento",
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (hasAllFilesAccess) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (hasAllFilesAccess) {
              OutlinedButton(onClick = onRequestAllFilesAccess) { Text("Configurar") }
            } else {
              Button(onClick = onRequestAllFilesAccess) { Text("Permitir") }
            }
          }

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Notificaciones", style = MaterialTheme.typography.titleSmall)
              Text(
                if (hasNotificationPermission) "Concedido (avisos de operaciones activos)"
                else "Pendiente — avisos de copias, ZIP y PDF",
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (hasNotificationPermission) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!hasNotificationPermission) {
              Button(onClick = onRequestNotificationPermission) { Text("Activar") }
            }
          }

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Shizuku (Android/data y obb)", style = MaterialTheme.typography.titleSmall)
              val shizukuDesc =
                when (shizukuState.status) {
                  ShizukuConnectionStatus.READY ->
                    "Conectado (UID ${shizukuState.uid ?: 2000}) — acceso activo a data y obb"
                  ShizukuConnectionStatus.CONNECTING ->
                    "Conectando servicio privilegiado..."
                  ShizukuConnectionStatus.PERMISSION_REQUIRED ->
                    "Shizuku activo — falta conceder permiso a esta app"
                  ShizukuConnectionStatus.NOT_RUNNING ->
                    "Inicia el servicio Shizuku desde la app Shizuku"
                  ShizukuConnectionStatus.NOT_INSTALLED ->
                    "Instala e inicia Shizuku para explorar Android/data y obb"
                }
              Text(
                text = shizukuDesc,
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (shizukuState.isReady) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!shizukuState.isReady) {
              Button(
                onClick = {
                  if (shizukuState.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) {
                    onRequestShizuku()
                  } else {
                    onOpenShizukuApp()
                  }
                },
              ) {
                Text(
                  if (shizukuState.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) "Autorizar"
                  else "Abrir",
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuSetupSheet(
  shizukuState: ShizukuState,
  onRequestPermission: () -> Unit,
  onOpenShizukuApp: () -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Acceso a Android/data y Android/obb con Shizuku", style = MaterialTheme.typography.titleLarge)
      val body =
        when (shizukuState.status) {
          ShizukuConnectionStatus.NOT_INSTALLED ->
            "No se detectó la app Shizuku en el dispositivo. Instala Shizuku, inicia el servicio mediante Depuración inalámbrica o Root y vuelve aquí para autorizarlo."
          ShizukuConnectionStatus.NOT_RUNNING ->
            "Shizuku está instalado pero su servicio no está ejecutándose. Ábrelo, inicia Shizuku (Depuración inalámbrica o Root) y luego pulsa Reintentar."
          ShizukuConnectionStatus.PERMISSION_REQUIRED ->
            "El servicio Shizuku está activo. Pulsa 'Autorizar Shizuku' para dar acceso de archivos a Android/data y Android/obb."
          ShizukuConnectionStatus.CONNECTING ->
            "Conectando con el servicio privilegiado de Shizuku..."
          ShizukuConnectionStatus.READY ->
            "Shizuku está conectado correctamente (UID ${shizukuState.uid ?: 2000})."
        }
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      ) {
        TextButton(onClick = onRefresh) {
          Text("Reintentar")
        }
        if (shizukuState.status == ShizukuConnectionStatus.PERMISSION_REQUIRED) {
          Button(onClick = onRequestPermission) {
            Text("Autorizar Shizuku")
          }
        } else {
          Button(onClick = onOpenShizukuApp) {
            Text("Abrir app Shizuku")
          }
        }
      }
    }
  }
}
