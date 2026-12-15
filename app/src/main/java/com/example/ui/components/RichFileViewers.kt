package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ApkAndAppIconHelper
import com.example.data.ApkSummary
import com.example.data.ArchiveEntryInfo
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.ui.theme.FilePalette
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
  item: FileItem,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val uri = if (item.isSafUri) Uri.parse(item.path) else Uri.fromFile(File(item.path))
  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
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
        .background(Color.Black),
      contentAlignment = Alignment.Center,
    ) {
      AndroidView(
        factory = { ctx ->
          VideoView(ctx).apply {
            val controller = MediaController(ctx)
            controller.setAnchorView(this)
            setMediaController(controller)
            setVideoURI(uri)
            setOnPreparedListener { start() }
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvTableViewerScreen(
  item: FileItem,
  content: String,
  onEditRaw: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val delimiter = if (item.extension == "tsv") '\t' else ','
  val rows = remember(content, delimiter) {
    content.lines()
      .filter { it.isNotBlank() }
      .take(300)
      .map { line -> parseDelimitedLine(line, delimiter) }
  }
  val maxCols = remember(rows) { rows.maxOfOrNull { it.size } ?: 0 }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
          IconButton(onClick = onEditRaw) {
            Icon(Icons.Rounded.Edit, contentDescription = "Editar como texto")
          }
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(12.dp),
    ) {
      if (rows.isEmpty() || maxCols == 0) {
        Text("Tabla vacía", modifier = Modifier.align(Alignment.Center))
      } else {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState()),
        ) {
          rows.forEachIndexed { rowIndex, cells ->
            val isHeader = rowIndex == 0
            Row(
              modifier = Modifier.background(
                if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                else if (rowIndex % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                else Color.Transparent
              ),
            ) {
              for (col in 0 until maxCols) {
                val cellText = cells.getOrElse(col) { "" }
                Text(
                  text = cellText,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .width(136.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                )
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontPreviewScreen(
  item: FileItem,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  var specimenText by remember { mutableStateOf("El veloz murciélago hindú comía feliz cardillo y kiwi. 0123456789") }
  val composeFont = remember(item.path) {
    runCatching {
      if (!item.isSafUri) FontFamily(Typeface.createFromFile(File(item.path))) else FontFamily.Default
    }.getOrDefault(FontFamily.Default)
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
        title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(20.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Text(
        text = "Aa Bb Cc Dd Ee Ff Gg",
        fontFamily = composeFont,
        fontSize = 32.sp,
        lineHeight = 40.sp,
      )
      Text(
        text = specimenText,
        fontFamily = composeFont,
        fontSize = 20.sp,
        lineHeight = 28.sp,
      )
      Text(
        text = specimenText,
        fontFamily = composeFont,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = specimenText,
        onValueChange = { specimenText = it },
        label = { Text("Texto de prueba") },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipInspectorScreen(
  item: FileItem,
  entries: List<ArchiveEntryInfo>,
  apkSummary: ApkSummary?,
  onExtractHere: (() -> Unit)?,
  onInstallApk: (() -> Unit)? = null,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val context = LocalContext.current
  val apkBitmap by produceState<Bitmap?>(
    initialValue = if (apkSummary != null) ApkAndAppIconHelper.getCachedApkBitmap(item) else null,
    key1 = item.id,
  ) {
    if (apkSummary != null && value == null) {
      value = ApkAndAppIconHelper.loadApkIconBitmap(context, item)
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (apkBitmap != null) {
              Image(
                bitmap = apkBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
              )
            } else {
              Icon(
                imageVector = if (apkSummary != null) Icons.Rounded.Android else Icons.Rounded.FolderZip,
                contentDescription = null,
                tint = if (apkSummary != null) FilePalette.Apk else FilePalette.Archives,
              )
            }
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        },
        actions = {
          if (onInstallApk != null) {
            FilledTonalButton(
              onClick = onInstallApk,
              modifier = Modifier.padding(end = 4.dp),
            ) {
              Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Instalar")
            }
          } else if (onExtractHere != null) {
            FilledTonalButton(
              onClick = onExtractHere,
              modifier = Modifier.padding(end = 4.dp),
            ) {
              Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Extraer")
            }
          }
          IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (apkSummary != null) {
        Surface(
          color = FilePalette.Apk.copy(alpha = 0.12f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (apkBitmap != null) {
              Image(
                bitmap = apkBitmap!!.asImageBitmap(),
                contentDescription = apkSummary.appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
              )
            }
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              if (apkSummary.appName.isNotBlank()) {
                Text(apkSummary.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              }
              Text("Paquete: ${apkSummary.packageName}", style = MaterialTheme.typography.titleSmall)
              Text(
                "Versión: ${apkSummary.versionName} (${apkSummary.versionCode}) · SDK ${apkSummary.minSdk}→${apkSummary.targetSdk}",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      }

      Text(
        text = "${entries.size} entradas en el paquete · ${FileFormatters.formatSize(item.sizeBytes)}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(entries) { entry ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(10.dp),
            tonalElevation = 1.dp,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = if (entry.isDirectory) FilePalette.Folder else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              if (!entry.isDirectory) {
                Text(
                  text = FileFormatters.formatSize(entry.sizeBytes),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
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
fun HexViewerScreen(
  item: FileItem,
  hexDump: String,
  onOpenExternal: () -> Unit,
  onShare: () -> Unit,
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
        title = { Text("Hex: ${item.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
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
        .padding(14.dp)
        .verticalScroll(rememberScrollState())
        .horizontalScroll(rememberScrollState()),
    ) {
      Text(
        text = hexDump,
        style = MaterialTheme.typography.labelMedium,
      )
    }
  }
}

private fun parseDelimitedLine(line: String, delimiter: Char): List<String> {
  val cells = mutableListOf<String>()
  val current = StringBuilder()
  var inQuotes = false
  for (ch in line) {
    when {
      ch == '"' -> inQuotes = !inQuotes
      ch == delimiter && !inQuotes -> {
        cells.add(current.toString().trim())
        current.clear()
      }
      else -> current.append(ch)
    }
  }
  cells.add(current.toString().trim())
  return cells
}
