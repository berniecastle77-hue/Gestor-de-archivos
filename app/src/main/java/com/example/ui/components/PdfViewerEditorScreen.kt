package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileItem
import com.example.data.PdfAnnotation
import com.example.data.PdfAnnotationGeometry
import com.example.data.PdfPageModel
import com.example.data.PdfShapeType
import com.example.data.PdfTool
import java.io.File
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val pdfInkPalette = listOf(
  0xFF111827L, // Negro
  0xFF2563EBL, // Azul
  0xFFDC2626L, // Rojo
  0xFF16A34AL, // Verde
  0xFFFACC15L, // Amarillo resaltador
  0xFF9333EAL, // Morado
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerEditorScreen(
  item: FileItem,
  isSaving: Boolean,
  saveVersion: Int,
  onExportPdf: (pages: List<PdfPageModel>, overwriteOriginal: Boolean) -> Unit,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val context = LocalContext.current

  var pages by remember(item.id, saveVersion) { mutableStateOf<List<PdfPageModel>>(emptyList()) }
  var currentPageIdx by remember(item.id, saveVersion) { mutableIntStateOf(0) }
  var isEditing by remember { mutableStateOf(false) }
  var activeTool by remember { mutableStateOf(PdfTool.VIEW_PAN) }
  var selectedColorArgb by remember { mutableStateOf(pdfInkPalette[0]) }
  var strokeSizeLevel by remember { mutableIntStateOf(1) } // 0 = fino, 1 = medio, 2 = grueso
  var hasUnsavedChanges by remember(item.id, saveVersion) { mutableStateOf(false) }

  var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var pageAspectRatio by remember { mutableFloatStateOf(595f / 842f) }
  var loadError by remember { mutableStateOf<String?>(null) }

  var zoom by remember { mutableFloatStateOf(1f) }
  var panOffset by remember { mutableStateOf(Offset.Zero) }

  // Active in-progress drawing state
  var liveStrokePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
  var liveShapeStart by remember { mutableStateOf<Pair<Float, Float>?>(null) }
  var liveShapeEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }

  // Sheets
  var pendingTextLocation by remember { mutableStateOf<Pair<Float, Float>?>(null) }
  var editingTextAnnotation by remember { mutableStateOf<PdfAnnotation.TextNote?>(null) }
  var showSignaturePad by remember { mutableStateOf(false) }
  var activeSignatureStrokes by remember { mutableStateOf<List<List<Pair<Float, Float>>>?>(null) }
  var showPageManager by remember { mutableStateOf(false) }
  var showSaveSheet by remember { mutableStateOf(false) }

  // Load initial page list from PDF
  LaunchedEffect(item.id, saveVersion) {
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    try {
      pfd =
        if (item.isSafUri) context.contentResolver.openFileDescriptor(Uri.parse(item.path), "r")
        else ParcelFileDescriptor.open(File(item.path), ParcelFileDescriptor.MODE_READ_ONLY)
      if (pfd != null) {
        renderer = PdfRenderer(pfd)
        val count = renderer.pageCount
        pages = List(count) { idx -> PdfPageModel(sourcePageIndex = idx) }
        currentPageIdx = currentPageIdx.coerceIn(0, (count - 1).coerceAtLeast(0))
        loadError = if (count == 0) "El PDF no tiene páginas" else null
      } else {
        loadError = "No se pudo abrir el archivo PDF"
      }
    } catch (e: Exception) {
      loadError = e.message ?: "No se pudo leer el PDF"
    } finally {
      runCatching { renderer?.close() }
      runCatching { pfd?.close() }
    }
  }

  val currentPage = pages.getOrNull(currentPageIdx)

  // Render active page bitmap when page index or rotation changes
  DisposableEffect(item.id, saveVersion, currentPage?.id, currentPage?.sourcePageIndex, currentPage?.rotationDegrees) {
    val pageModel = currentPage
    if (pageModel == null || pageModel.sourcePageIndex == null) {
      renderedBitmap = null
      val rot = ((pageModel?.rotationDegrees ?: 0) % 360 + 360) % 360
      pageAspectRatio = if (rot == 90 || rot == 270) 842f / 595f else 595f / 842f
      return@DisposableEffect onDispose {}
    }

    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    var srcPage: PdfRenderer.Page? = null
    try {
      pfd =
        if (item.isSafUri) context.contentResolver.openFileDescriptor(Uri.parse(item.path), "r")
        else ParcelFileDescriptor.open(File(item.path), ParcelFileDescriptor.MODE_READ_ONLY)
      if (pfd != null) {
        renderer = PdfRenderer(pfd)
        val safeSrc = pageModel.sourcePageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
        srcPage = renderer.openPage(safeSrc)
        val targetW = (srcPage.width * 2).coerceIn(720, 1600)
        val targetH = (srcPage.height * (targetW.toFloat() / srcPage.width.coerceAtLeast(1))).toInt().coerceAtLeast(120)
        val baseBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        baseBmp.eraseColor(android.graphics.Color.WHITE)
        srcPage.render(baseBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

        val normRot = ((pageModel.rotationDegrees % 360) + 360) % 360
        val finalBmp =
          if (normRot != 0) {
            val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
            val rotated = Bitmap.createBitmap(baseBmp, 0, 0, baseBmp.width, baseBmp.height, matrix, true)
            baseBmp.recycle()
            rotated
          } else {
            baseBmp
          }
        renderedBitmap = finalBmp
        pageAspectRatio = finalBmp.width.toFloat() / finalBmp.height.coerceAtLeast(1).toFloat()
      }
    } catch (e: Exception) {
      loadError = e.message ?: "Error al renderizar página"
    }
    onDispose {
      runCatching { srcPage?.close() }
      runCatching { renderer?.close() }
      runCatching { pfd?.close() }
    }
  }

  fun updateCurrentPage(transform: (PdfPageModel) -> PdfPageModel) {
    if (currentPageIdx !in pages.indices) return
    pages = pages.toMutableList().also { list ->
      list[currentPageIdx] = transform(list[currentPageIdx])
    }
    hasUnsavedChanges = true
  }

  fun addAnnotation(ann: PdfAnnotation) {
    updateCurrentPage { page ->
      page.copy(annotations = page.annotations + ann, redoStack = emptyList())
    }
  }

  fun undoAnnotation() {
    updateCurrentPage { page ->
      if (page.annotations.isEmpty()) page
      else {
        val removed = page.annotations.last()
        page.copy(
          annotations = page.annotations.dropLast(1),
          redoStack = page.redoStack + removed,
        )
      }
    }
  }

  fun redoAnnotation() {
    updateCurrentPage { page ->
      if (page.redoStack.isEmpty()) page
      else {
        val restored = page.redoStack.last()
        page.copy(
          annotations = page.annotations + restored,
          redoStack = page.redoStack.dropLast(1),
        )
      }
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
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val pageStr = if (pages.isNotEmpty()) "Pág. ${currentPageIdx + 1}/${pages.size}" else "Cargando..."
            val unsavedStr = if (hasUnsavedChanges) " · Editado" else ""
            Text(
              text = "$pageStr$unsavedStr",
              style = MaterialTheme.typography.labelSmall,
              color =
                if (hasUnsavedChanges) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          if (isEditing && currentPage != null) {
            IconButton(
              onClick = { undoAnnotation() },
              enabled = currentPage.annotations.isNotEmpty(),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Deshacer")
            }
            IconButton(
              onClick = { redoAnnotation() },
              enabled = currentPage.redoStack.isNotEmpty(),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Rehacer")
            }
            FilledTonalButton(
              onClick = { showSaveSheet = true },
              enabled = !isSaving && pages.isNotEmpty(),
              modifier = Modifier.padding(end = 4.dp).testTag("pdf_save_button"),
            ) {
              if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
              }
              Spacer(modifier = Modifier.width(4.dp))
              Text("Guardar")
            }
          } else {
            FilledTonalButton(
              onClick = {
                isEditing = true
                if (activeTool == PdfTool.VIEW_PAN) {
                  activeTool = PdfTool.PEN
                }
              },
              enabled = pages.isNotEmpty(),
              modifier = Modifier.padding(end = 4.dp).testTag("pdf_edit_mode_button"),
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Editar")
            }
            IconButton(onClick = onShare) {
              Icon(Icons.Rounded.Share, contentDescription = "Compartir")
            }
            IconButton(onClick = onOpenExternal) {
              Icon(Icons.Rounded.OpenInNew, contentDescription = "Abrir con")
            }
          }
        },
      )
    },
    bottomBar = {
      if (pages.isNotEmpty()) {
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding(),
          ) {
            if (isEditing) {
              // Contextual options bar (colors + thickness / tool hint)
              if (activeTool in setOf(PdfTool.PEN, PdfTool.HIGHLIGHTER, PdfTool.RECTANGLE, PdfTool.CIRCLE, PdfTool.ARROW, PdfTool.TEXT)) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  pdfInkPalette.forEach { argb ->
                    val isSelected = selectedColorArgb == argb
                    Box(
                      modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                          width = if (isSelected) 2.5.dp else 1.dp,
                          color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                          shape = CircleShape,
                        )
                        .clickable { selectedColorArgb = argb },
                    )
                  }
                  if (activeTool != PdfTool.TEXT) {
                    Spacer(modifier = Modifier.width(6.dp))
                    listOf("Fino" to 0, "Medio" to 1, "Grueso" to 2).forEach { (label, level) ->
                      FilterChip(
                        selected = strokeSizeLevel == level,
                        onClick = { strokeSizeLevel = level },
                        label = { Text(label) },
                      )
                    }
                  } else {
                    Text(
                      text = "Toca la página para añadir texto o arrastra uno existente",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(start = 6.dp),
                    )
                  }
                }
              } else if (activeTool == PdfTool.SIGNATURE) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text =
                      if (activeSignatureStrokes == null) "Dibuja tu firma para estamparla en el PDF"
                      else "Toca en la página para colocar la firma (o arrastra para mover)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = { showSignaturePad = true }) {
                    Text(if (activeSignatureStrokes == null) "Crear firma" else "Cambiar firma")
                  }
                }
              } else if (activeTool == PdfTool.ERASER) {
                Text(
                  text = "Toca o desliza sobre trazos, formas, firmas o textos para borrarlos",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
              }

              HorizontalDivider()

              // Tool selector row
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                PdfToolChip(
                  icon = Icons.Rounded.PanTool,
                  label = "Navegar",
                  selected = activeTool == PdfTool.VIEW_PAN,
                  onClick = { activeTool = PdfTool.VIEW_PAN },
                )
                PdfToolChip(
                  icon = Icons.Rounded.Edit,
                  label = "Lápiz",
                  selected = activeTool == PdfTool.PEN,
                  onClick = { activeTool = PdfTool.PEN },
                )
                PdfToolChip(
                  icon = Icons.Rounded.Brush,
                  label = "Resaltar",
                  selected = activeTool == PdfTool.HIGHLIGHTER,
                  onClick = {
                    activeTool = PdfTool.HIGHLIGHTER
                    if (selectedColorArgb == pdfInkPalette[0]) {
                      selectedColorArgb = pdfInkPalette[4] // default yellow highlighter
                    }
                  },
                )
                PdfToolChip(
                  icon = Icons.Rounded.TextFields,
                  label = "Texto",
                  selected = activeTool == PdfTool.TEXT,
                  onClick = { activeTool = PdfTool.TEXT },
                )
                PdfToolChip(
                  icon = Icons.Rounded.Gesture,
                  label = "Firma",
                  selected = activeTool == PdfTool.SIGNATURE,
                  onClick = {
                    activeTool = PdfTool.SIGNATURE
                    if (activeSignatureStrokes == null) {
                      showSignaturePad = true
                    }
                  },
                )
                PdfToolChip(
                  icon = Icons.Rounded.CropSquare,
                  label = "Recuadro",
                  selected = activeTool == PdfTool.RECTANGLE,
                  onClick = { activeTool = PdfTool.RECTANGLE },
                )
                PdfToolChip(
                  icon = Icons.Rounded.NorthEast,
                  label = "Flecha",
                  selected = activeTool == PdfTool.ARROW,
                  onClick = { activeTool = PdfTool.ARROW },
                )
                PdfToolChip(
                  icon = Icons.Rounded.RadioButtonUnchecked,
                  label = "Círculo",
                  selected = activeTool == PdfTool.CIRCLE,
                  onClick = { activeTool = PdfTool.CIRCLE },
                )
                PdfToolChip(
                  icon = Icons.Rounded.AutoFixHigh,
                  label = "Borrador",
                  selected = activeTool == PdfTool.ERASER,
                  onClick = { activeTool = PdfTool.ERASER },
                )
                PdfToolChip(
                  icon = Icons.Rounded.Layers,
                  label = "Páginas (${pages.size})",
                  selected = showPageManager,
                  onClick = { showPageManager = true },
                )
                TextButton(onClick = {
                  isEditing = false
                  activeTool = PdfTool.VIEW_PAN
                }) {
                  Text("Listo")
                }
              }
            }

            // Bottom Page Switcher Bar (always available)
            HorizontalDivider()
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { if (currentPageIdx > 0) currentPageIdx-- },
                  enabled = currentPageIdx > 0,
                ) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Página anterior")
                }
                Text(
                  text = "Página ${currentPageIdx + 1} de ${pages.size}",
                  style = MaterialTheme.typography.titleSmall,
                )
                IconButton(
                  onClick = { if (currentPageIdx < pages.lastIndex) currentPageIdx++ },
                  enabled = currentPageIdx < pages.lastIndex,
                ) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Página siguiente")
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    if (zoom > 1.05f) {
                      zoom = 1f
                      panOffset = Offset.Zero
                    } else {
                      zoom = 2f
                    }
                  },
                ) {
                  Icon(Icons.Rounded.ZoomIn, contentDescription = "Alternar zoom")
                }
                IconButton(
                  onClick = {
                    updateCurrentPage { page ->
                      page.copy(
                        rotationDegrees = (page.rotationDegrees + 90) % 360,
                        annotations = page.annotations.map { PdfAnnotationGeometry.rotateAnnotationClockwise(it) },
                      )
                    }
                  },
                ) {
                  Icon(Icons.Rounded.RotateRight, contentDescription = "Rotar página 90°")
                }
                IconButton(onClick = { showPageManager = true }) {
                  Icon(Icons.Rounded.Layers, contentDescription = "Gestionar páginas")
                }
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .clipToBounds()
        .padding(12.dp),
      contentAlignment = Alignment.Center,
    ) {
      if (loadError != null) {
        Text(loadError ?: "", color = MaterialTheme.colorScheme.error)
      } else if (currentPage == null) {
        CircularProgressIndicator()
      } else {
        // Compute page box modifier fitted to available viewport while preserving exact PDF aspect ratio
        val viewportRatio =
          if (maxHeight > 0.dp) maxWidth.value / maxHeight.value else pageAspectRatio
        val pageModifier =
          if (pageAspectRatio >= viewportRatio) {
            Modifier.fillMaxWidth().aspectRatio(pageAspectRatio)
          } else {
            Modifier.fillMaxSize().aspectRatio(pageAspectRatio, matchHeightConstraintsFirst = true)
          }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .then(
              if (activeTool == PdfTool.VIEW_PAN) {
                Modifier.pointerInput(currentPage.id) {
                  detectTransformGestures { _, pan, gestureZoom, _ ->
                    val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                    zoom = nextZoom
                    panOffset =
                      if (nextZoom <= 1.01f) Offset.Zero
                      else panOffset + pan
                  }
                }
              } else Modifier
            ),
          contentAlignment = Alignment.Center,
        ) {
          // Exact PDF Page Surface
          Box(
            modifier = pageModifier
              .graphicsLayer(
                scaleX = zoom,
                scaleY = zoom,
                translationX = panOffset.x,
                translationY = panOffset.y,
              )
              .clip(RoundedCornerShape(8.dp))
              .background(Color.White)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
              .pointerInput(currentPage.id, activeTool, selectedColorArgb, strokeSizeLevel, activeSignatureStrokes) {
                if (activeTool == PdfTool.TEXT) {
                  detectTapGestures(
                    onTap = { tap ->
                      val nx = (tap.x / size.width).coerceIn(0.02f, 0.95f)
                      val ny = (tap.y / size.height).coerceIn(0.04f, 0.96f)
                      val hit = currentPage.annotations.lastOrNull { ann ->
                        ann is PdfAnnotation.TextNote && PdfAnnotationGeometry.hitTest(ann, nx, ny, threshold = 0.055f)
                      } as? PdfAnnotation.TextNote
                      if (hit != null) {
                        editingTextAnnotation = hit
                      } else {
                        pendingTextLocation = nx to ny
                      }
                    },
                  )
                } else if (activeTool == PdfTool.SIGNATURE) {
                  detectTapGestures(
                    onTap = { tap ->
                      val sig = activeSignatureStrokes
                      if (sig == null) {
                        showSignaturePad = true
                      } else {
                        val nx = (tap.x / size.width).coerceIn(0.14f, 0.86f)
                        val ny = (tap.y / size.height).coerceIn(0.08f, 0.92f)
                        addAnnotation(
                          PdfAnnotation.Signature(
                            strokes = sig,
                            centerX = nx,
                            centerY = ny,
                            colorArgb = selectedColorArgb,
                          )
                        )
                      }
                    },
                  )
                } else if (activeTool == PdfTool.ERASER) {
                  detectTapGestures(
                    onTap = { tap ->
                      val nx = (tap.x / size.width).coerceIn(0f, 1f)
                      val ny = (tap.y / size.height).coerceIn(0f, 1f)
                      val hit = currentPage.annotations.lastOrNull {
                        PdfAnnotationGeometry.hitTest(it, nx, ny)
                      }
                      if (hit != null) {
                        updateCurrentPage { page ->
                          page.copy(annotations = page.annotations.filterNot { it.id == hit.id })
                        }
                      }
                    },
                  )
                }
              }
              .pointerInput(currentPage.id, activeTool, selectedColorArgb, strokeSizeLevel) {
                when (activeTool) {
                  PdfTool.PEN, PdfTool.HIGHLIGHTER -> {
                    detectDragGestures(
                      onDragStart = { offset ->
                        val p = (offset.x / size.width).coerceIn(0f, 1f) to
                          (offset.y / size.height).coerceIn(0f, 1f)
                        liveStrokePoints = listOf(p)
                      },
                      onDrag = { change, _ ->
                        change.consume()
                        val p = (change.position.x / size.width).coerceIn(0f, 1f) to
                          (change.position.y / size.height).coerceIn(0f, 1f)
                        liveStrokePoints = liveStrokePoints + p
                      },
                      onDragEnd = {
                        if (liveStrokePoints.isNotEmpty()) {
                          val baseWidth = when (strokeSizeLevel) {
                            0 -> 0.003f
                            1 -> 0.006f
                            else -> 0.011f
                          }
                          val finalWidth =
                            if (activeTool == PdfTool.HIGHLIGHTER) baseWidth * 3.5f else baseWidth
                          addAnnotation(
                            PdfAnnotation.Stroke(
                              points = liveStrokePoints,
                              colorArgb = selectedColorArgb,
                              strokeWidthFraction = finalWidth,
                              isHighlighter = activeTool == PdfTool.HIGHLIGHTER,
                            )
                          )
                        }
                        liveStrokePoints = emptyList()
                      },
                      onDragCancel = { liveStrokePoints = emptyList() },
                    )
                  }
                  PdfTool.RECTANGLE, PdfTool.CIRCLE, PdfTool.ARROW -> {
                    detectDragGestures(
                      onDragStart = { offset ->
                        val p = (offset.x / size.width).coerceIn(0f, 1f) to
                          (offset.y / size.height).coerceIn(0f, 1f)
                        liveShapeStart = p
                        liveShapeEnd = p
                      },
                      onDrag = { change, _ ->
                        change.consume()
                        liveShapeEnd = (change.position.x / size.width).coerceIn(0f, 1f) to
                          (change.position.y / size.height).coerceIn(0f, 1f)
                      },
                      onDragEnd = {
                        val s = liveShapeStart
                        val e = liveShapeEnd
                        if (s != null && e != null) {
                          val shapeType = when (activeTool) {
                            PdfTool.RECTANGLE -> PdfShapeType.RECTANGLE
                            PdfTool.CIRCLE -> PdfShapeType.CIRCLE
                            else -> PdfShapeType.ARROW
                          }
                          val strokeW = when (strokeSizeLevel) {
                            0 -> 0.0035f
                            1 -> 0.006f
                            else -> 0.01f
                          }
                          addAnnotation(
                            PdfAnnotation.Shape(
                              shapeType = shapeType,
                              startX = s.first,
                              startY = s.second,
                              endX = e.first,
                              endY = e.second,
                              colorArgb = selectedColorArgb,
                              strokeWidthFraction = strokeW,
                            )
                          )
                        }
                        liveShapeStart = null
                        liveShapeEnd = null
                      },
                      onDragCancel = {
                        liveShapeStart = null
                        liveShapeEnd = null
                      },
                    )
                  }
                  PdfTool.ERASER -> {
                    detectDragGestures(
                      onDrag = { change, _ ->
                        change.consume()
                        val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                        val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                        val hit = currentPage.annotations.lastOrNull {
                          PdfAnnotationGeometry.hitTest(it, nx, ny)
                        }
                        if (hit != null) {
                          updateCurrentPage { page ->
                            page.copy(annotations = page.annotations.filterNot { it.id == hit.id })
                          }
                        }
                      },
                    )
                  }
                  PdfTool.TEXT, PdfTool.SIGNATURE -> {
                    var draggedAnnotationId: String? = null
                    detectDragGestures(
                      onDragStart = { offset ->
                        val nx = (offset.x / size.width).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height).coerceIn(0f, 1f)
                        draggedAnnotationId = currentPage.annotations.lastOrNull { ann ->
                          (ann is PdfAnnotation.TextNote || ann is PdfAnnotation.Signature) &&
                            PdfAnnotationGeometry.hitTest(ann, nx, ny, threshold = 0.06f)
                        }?.id
                      },
                      onDrag = { change, dragAmount ->
                        val targetId = draggedAnnotationId ?: return@detectDragGestures
                        change.consume()
                        val dx = dragAmount.x / size.width
                        val dy = dragAmount.y / size.height
                        updateCurrentPage { page ->
                          page.copy(
                            annotations = page.annotations.map { ann ->
                              if (ann.id == targetId) PdfAnnotationGeometry.translateAnnotation(ann, dx, dy)
                              else ann
                            },
                          )
                        }
                      },
                      onDragEnd = { draggedAnnotationId = null },
                      onDragCancel = { draggedAnnotationId = null },
                    )
                  }
                  PdfTool.VIEW_PAN -> Unit
                }
              },
          ) {
            // Base PDF Bitmap (or crisp blank page)
            renderedBitmap?.let { bmp ->
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Página ${currentPageIdx + 1}",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
              )
            }

            // Vector Annotation Canvas Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
              currentPage.annotations.forEach { ann ->
                drawPdfAnnotation(ann)
              }

              // Live stroke preview
              if (liveStrokePoints.isNotEmpty()) {
                val baseWidth = when (strokeSizeLevel) {
                  0 -> 0.003f
                  1 -> 0.006f
                  else -> 0.011f
                }
                val finalWidth =
                  if (activeTool == PdfTool.HIGHLIGHTER) baseWidth * 3.5f else baseWidth
                drawPdfAnnotation(
                  PdfAnnotation.Stroke(
                    points = liveStrokePoints,
                    colorArgb = selectedColorArgb,
                    strokeWidthFraction = finalWidth,
                    isHighlighter = activeTool == PdfTool.HIGHLIGHTER,
                  )
                )
              }

              // Live shape preview
              val s = liveShapeStart
              val e = liveShapeEnd
              if (s != null && e != null) {
                val shapeType = when (activeTool) {
                  PdfTool.RECTANGLE -> PdfShapeType.RECTANGLE
                  PdfTool.CIRCLE -> PdfShapeType.CIRCLE
                  else -> PdfShapeType.ARROW
                }
                drawPdfAnnotation(
                  PdfAnnotation.Shape(
                    shapeType = shapeType,
                    startX = s.first,
                    startY = s.second,
                    endX = e.first,
                    endY = e.second,
                    colorArgb = selectedColorArgb,
                    strokeWidthFraction = 0.006f,
                  )
                )
              }
            }
          }
        }
      }
    }
  }

  // Bottom Sheet: Add Text Annotation
  pendingTextLocation?.let { (nx, ny) ->
    PdfTextNoteSheet(
      initialText = "",
      initialColorArgb = selectedColorArgb,
      initialSizeFraction = 0.032f,
      isEditingExisting = false,
      onConfirm = { txt, col, sizeFrac ->
        addAnnotation(
          PdfAnnotation.TextNote(
            x = nx,
            y = ny,
            text = txt,
            colorArgb = col,
            fontSizeFraction = sizeFrac,
          )
        )
        pendingTextLocation = null
      },
      onDelete = null,
      onDismiss = { pendingTextLocation = null },
    )
  }

  // Bottom Sheet: Edit Existing Text Annotation
  editingTextAnnotation?.let { existing ->
    PdfTextNoteSheet(
      initialText = existing.text,
      initialColorArgb = existing.colorArgb,
      initialSizeFraction = existing.fontSizeFraction,
      isEditingExisting = true,
      onConfirm = { txt, col, sizeFrac ->
        updateCurrentPage { page ->
          page.copy(
            annotations = page.annotations.map { ann ->
              if (ann.id == existing.id) {
                existing.copy(text = txt, colorArgb = col, fontSizeFraction = sizeFrac)
              } else ann
            },
          )
        }
        editingTextAnnotation = null
      },
      onDelete = {
        updateCurrentPage { page ->
          page.copy(annotations = page.annotations.filterNot { it.id == existing.id })
        }
        editingTextAnnotation = null
      },
      onDismiss = { editingTextAnnotation = null },
    )
  }

  // Bottom Sheet: Handwritten Signature Pad
  if (showSignaturePad) {
    PdfSignaturePadSheet(
      initialColorArgb = selectedColorArgb,
      onConfirm = { strokes, colorArgb ->
        activeSignatureStrokes = strokes
        selectedColorArgb = colorArgb
        activeTool = PdfTool.SIGNATURE
        showSignaturePad = false
      },
      onDismiss = { showSignaturePad = false },
    )
  }

  // Bottom Sheet: Page Manager (Add Blank, Reorder, Rotate, Duplicate, Delete)
  if (showPageManager) {
    PdfPageManagerSheet(
      pages = pages,
      currentPageIndex = currentPageIdx,
      onSelectPage = { idx ->
        currentPageIdx = idx
        showPageManager = false
      },
      onAddBlankPage = {
        val insertAt = (currentPageIdx + 1).coerceIn(0, pages.size)
        val mutable = pages.toMutableList()
        mutable.add(insertAt, PdfPageModel(sourcePageIndex = null))
        pages = mutable
        currentPageIdx = insertAt
        hasUnsavedChanges = true
      },
      onDuplicatePage = { idx ->
        val src = pages[idx]
        val copy = src.copy(id = UUID.randomUUID().toString(), redoStack = emptyList())
        val mutable = pages.toMutableList()
        mutable.add(idx + 1, copy)
        pages = mutable
        currentPageIdx = idx + 1
        hasUnsavedChanges = true
      },
      onRotatePage = { idx ->
        val mutable = pages.toMutableList()
        val p = mutable[idx]
        mutable[idx] = p.copy(
          rotationDegrees = (p.rotationDegrees + 90) % 360,
          annotations = p.annotations.map { PdfAnnotationGeometry.rotateAnnotationClockwise(it) },
        )
        pages = mutable
        hasUnsavedChanges = true
      },
      onMovePage = { from, to ->
        if (from in pages.indices && to in pages.indices) {
          val mutable = pages.toMutableList()
          val moved = mutable.removeAt(from)
          mutable.add(to, moved)
          pages = mutable
          if (currentPageIdx == from) currentPageIdx = to
          else if (currentPageIdx == to) currentPageIdx = from
          hasUnsavedChanges = true
        }
      },
      onDeletePage = { idx ->
        if (pages.size > 1) {
          val mutable = pages.toMutableList()
          mutable.removeAt(idx)
          pages = mutable
          currentPageIdx = currentPageIdx.coerceIn(0, pages.lastIndex)
          hasUnsavedChanges = true
        }
      },
      onDismiss = { showPageManager = false },
    )
  }

  // Bottom Sheet: Save Options
  if (showSaveSheet) {
    PdfSaveOptionsSheet(
      isSafReadOnly = item.isSafUri,
      onOverwrite = {
        showSaveSheet = false
        onExportPdf(pages, true)
      },
      onSaveCopy = {
        showSaveSheet = false
        onExportPdf(pages, false)
      },
      onDismiss = { showSaveSheet = false },
    )
  }
}

@Composable
private fun PdfToolChip(
  icon: ImageVector,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
    label = { Text(label) },
  )
}

private fun DrawScope.drawPdfAnnotation(annotation: PdfAnnotation) {
  when (annotation) {
    is PdfAnnotation.Stroke -> {
      if (annotation.points.isEmpty()) return
      val color = Color(annotation.colorArgb).copy(alpha = if (annotation.isHighlighter) 0.36f else 1f)
      val strokePx = (annotation.strokeWidthFraction * size.width).coerceAtLeast(3f)
      if (annotation.points.size == 1) {
        val p = annotation.points.first()
        drawCircle(color = color, radius = strokePx / 2f, center = Offset(p.first * size.width, p.second * size.height))
      } else {
        val path = Path().apply {
          moveTo(annotation.points.first().first * size.width, annotation.points.first().second * size.height)
          for (i in 1 until annotation.points.size) {
            lineTo(annotation.points[i].first * size.width, annotation.points[i].second * size.height)
          }
        }
        drawPath(
          path = path,
          color = color,
          style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
    }

    is PdfAnnotation.TextNote -> {
      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color(annotation.colorArgb).toArgb()
        textSize = (annotation.fontSizeFraction * size.width).coerceAtLeast(18f)
        isFakeBoldText = true
      }
      val lineHeight = paint.textSize * 1.25f
      annotation.text.lines().forEachIndexed { idx, line ->
        drawContext.canvas.nativeCanvas.drawText(
          line,
          annotation.x * size.width,
          annotation.y * size.height + idx * lineHeight,
          paint,
        )
      }
    }

    is PdfAnnotation.Shape -> {
      val color = Color(annotation.colorArgb)
      val strokePx = (annotation.strokeWidthFraction * size.width).coerceAtLeast(3f)
      val sx = annotation.startX * size.width
      val sy = annotation.startY * size.height
      val ex = annotation.endX * size.width
      val ey = annotation.endY * size.height
      val topLeft = Offset(min(sx, ex), min(sy, ey))
      val boxSize = Size(kotlin.math.abs(ex - sx), kotlin.math.abs(ey - sy))
      when (annotation.shapeType) {
        PdfShapeType.RECTANGLE ->
          drawRect(color = color, topLeft = topLeft, size = boxSize, style = Stroke(width = strokePx))
        PdfShapeType.CIRCLE ->
          drawOval(color = color, topLeft = topLeft, size = boxSize, style = Stroke(width = strokePx))
        PdfShapeType.ARROW -> {
          drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = strokePx, cap = StrokeCap.Round)
          val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
          val headLen = (strokePx * 4.5f).coerceIn(18f, 44f)
          val a1 = angle - Math.toRadians(28.0)
          val a2 = angle + Math.toRadians(28.0)
          drawLine(
            color = color,
            start = Offset(ex, ey),
            end = Offset((ex - headLen * cos(a1)).toFloat(), (ey - headLen * sin(a1)).toFloat()),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = color,
            start = Offset(ex, ey),
            end = Offset((ex - headLen * cos(a2)).toFloat(), (ey - headLen * sin(a2)).toFloat()),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
          )
        }
      }
    }

    is PdfAnnotation.Signature -> {
      val color = Color(annotation.colorArgb)
      val strokePx = (0.0045f * size.width).coerceAtLeast(3f)
      val boxW = annotation.widthFraction * size.width
      val boxH = annotation.heightFraction * size.height
      val left = annotation.centerX * size.width - boxW / 2f
      val top = annotation.centerY * size.height - boxH / 2f
      annotation.strokes.forEach { stroke ->
        if (stroke.size >= 2) {
          val path = Path().apply {
            moveTo(left + stroke.first().first * boxW, top + stroke.first().second * boxH)
            for (i in 1 until stroke.size) {
              lineTo(left + stroke[i].first * boxW, top + stroke[i].second * boxH)
            }
          }
          drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfTextNoteSheet(
  initialText: String,
  initialColorArgb: Long,
  initialSizeFraction: Float,
  isEditingExisting: Boolean,
  onConfirm: (text: String, colorArgb: Long, fontSizeFraction: Float) -> Unit,
  onDelete: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  var text by remember { mutableStateOf(initialText) }
  var colorArgb by remember { mutableStateOf(initialColorArgb) }
  var sizeFrac by remember { mutableFloatStateOf(initialSizeFraction) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp)
        .navigationBarsPadding()
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (isEditingExisting) "Editar texto en PDF" else "Añadir texto al PDF",
        style = MaterialTheme.typography.titleLarge,
      )
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text("Texto") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        pdfInkPalette.take(4).forEach { argb ->
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(Color(argb))
              .border(
                width = if (colorArgb == argb) 2.5.dp else 1.dp,
                color = if (colorArgb == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
              )
              .clickable { colorArgb = argb },
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        listOf("Pequeño" to 0.022f, "Normal" to 0.032f, "Grande" to 0.046f).forEach { (label, frac) ->
          FilterChip(
            selected = kotlin.math.abs(sizeFrac - frac) < 0.005f,
            onClick = { sizeFrac = frac },
            label = { Text(label) },
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (onDelete != null) {
          TextButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Eliminar")
          }
        } else {
          Spacer(modifier = Modifier.width(1.dp))
        }
        Row {
          TextButton(onClick = onDismiss) { Text("Cancelar") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = { onConfirm(text.trim(), colorArgb, sizeFrac) },
            enabled = text.trim().isNotEmpty(),
          ) {
            Text(if (isEditingExisting) "Actualizar" else "Insertar")
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfSignaturePadSheet(
  initialColorArgb: Long,
  onConfirm: (strokes: List<List<Pair<Float, Float>>>, colorArgb: Long) -> Unit,
  onDismiss: () -> Unit,
) {
  val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
  var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
  var inkColor by remember { mutableStateOf(if (initialColorArgb == pdfInkPalette[4]) pdfInkPalette[0] else initialColorArgb) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Dibuja tu firma", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          pdfInkPalette.take(3).forEach { argb ->
            Box(
              modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(argb))
                .border(
                  width = if (inkColor == argb) 2.5.dp else 1.dp,
                  color = if (inkColor == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                  shape = CircleShape,
                )
                .clickable { inkColor = argb },
            )
          }
        }
      }

      Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
          .fillMaxWidth()
          .height(190.dp),
      ) {
        Canvas(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { offset ->
                  val p = (offset.x / size.width).coerceIn(0f, 1f) to
                    (offset.y / size.height).coerceIn(0f, 1f)
                  activeStroke = listOf(p)
                },
                onDrag = { change, _ ->
                  change.consume()
                  val p = (change.position.x / size.width).coerceIn(0f, 1f) to
                    (change.position.y / size.height).coerceIn(0f, 1f)
                  activeStroke = activeStroke + p
                },
                onDragEnd = {
                  if (activeStroke.size >= 2) {
                    strokes.add(activeStroke)
                  }
                  activeStroke = emptyList()
                },
                onDragCancel = { activeStroke = emptyList() },
              )
            },
        ) {
          // Guide line for signature
          drawLine(
            color = Color(0xFFE2E8F0),
            start = Offset(size.width * 0.08f, size.height * 0.78f),
            end = Offset(size.width * 0.92f, size.height * 0.78f),
            strokeWidth = 2f,
          )
          val color = Color(inkColor)
          (strokes + listOf(activeStroke)).forEach { stroke ->
            if (stroke.size >= 2) {
              val path = Path().apply {
                moveTo(stroke.first().first * size.width, stroke.first().second * size.height)
                for (i in 1 until stroke.size) {
                  lineTo(stroke[i].first * size.width, stroke[i].second * size.height)
                }
              }
              drawPath(
                path = path,
                color = color,
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TextButton(onClick = { strokes.clear() }) { Text("Limpiar") }
        Row {
          TextButton(onClick = onDismiss) { Text("Cancelar") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = { onConfirm(strokes.toList(), inkColor) },
            enabled = strokes.isNotEmpty(),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Usar firma")
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfPageManagerSheet(
  pages: List<PdfPageModel>,
  currentPageIndex: Int,
  onSelectPage: (Int) -> Unit,
  onAddBlankPage: () -> Unit,
  onDuplicatePage: (Int) -> Unit,
  onRotatePage: (Int) -> Unit,
  onMovePage: (from: Int, to: Int) -> Unit,
  onDeletePage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Páginas (${pages.size})", style = MaterialTheme.typography.titleLarge)
        FilledTonalButton(onClick = onAddBlankPage) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Página en blanco")
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
      ) {
        itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
          val isCurrent = idx == currentPageIndex
          Surface(
            onClick = { onSelectPage(idx) },
            shape = RoundedCornerShape(14.dp),
            color =
              if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Página ${idx + 1}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                val origin = if (page.sourcePageIndex == null) "En blanco" else "Original #${page.sourcePageIndex + 1}"
                val rot = if (page.rotationDegrees != 0) " · ${page.rotationDegrees}°" else ""
                val anns = if (page.annotations.isNotEmpty()) " · ${page.annotations.size} anot." else ""
                Text(
                  text = "$origin$rot$anns",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { onMovePage(idx, idx - 1) }, enabled = idx > 0) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir página")
              }
              IconButton(onClick = { onMovePage(idx, idx + 1) }, enabled = idx < pages.lastIndex) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar página")
              }
              IconButton(onClick = { onRotatePage(idx) }) {
                Icon(Icons.Rounded.RotateRight, contentDescription = "Rotar página")
              }
              IconButton(onClick = { onDuplicatePage(idx) }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar página")
              }
              IconButton(onClick = { onDeletePage(idx) }, enabled = pages.size > 1) {
                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar página")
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
private fun PdfSaveOptionsSheet(
  isSafReadOnly: Boolean,
  onOverwrite: () -> Unit,
  onSaveCopy: () -> Unit,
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
      Text("Guardar PDF editado", style = MaterialTheme.typography.titleLarge)
      Text(
        text = "Se generará un archivo PDF real con todas tus anotaciones, textos, firmas y organización de páginas.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onSaveCopy,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Guardar como copia nueva (_editado.pdf)")
        }
        if (!isSafReadOnly) {
          OutlinedButton(
            onClick = onOverwrite,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sobrescribir archivo original")
          }
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.align(Alignment.End),
        ) {
          Text("Cancelar")
        }
      }
    }
  }
}
