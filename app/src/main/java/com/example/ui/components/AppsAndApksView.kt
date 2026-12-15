package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApkAndAppIconHelper
import com.example.data.ApkPreviewBadgeInfo
import com.example.data.FileFormatters
import com.example.data.FileItem
import com.example.data.InstalledAppInfo
import com.example.ui.theme.FilePalette

@Composable
fun AppsAndApksBrowser(
  apkItems: List<FileItem>,
  installedApps: List<InstalledAppInfo>,
  searchQuery: String,
  includeSystemApps: Boolean,
  isLoadingApps: Boolean,
  onToggleIncludeSystem: (Boolean) -> Unit,
  onOpenApkInstaller: (FileItem) -> Unit,
  onLaunchInstalledApp: (String) -> Unit,
  onExportInstalledAppApk: (InstalledAppInfo) -> Unit,
  onOpenAppSystemSettings: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  val context = LocalContext.current

  val filteredApks = remember(apkItems, searchQuery) {
    if (searchQuery.isBlank()) apkItems
    else apkItems.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
  }

  val filteredApps = remember(installedApps, searchQuery) {
    if (searchQuery.isBlank()) installedApps
    else installedApps.filter {
      it.appName.contains(searchQuery.trim(), ignoreCase = true) ||
        it.packageName.contains(searchQuery.trim(), ignoreCase = true)
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    TabRow(selectedTabIndex = selectedTab) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        text = { Text("Archivos APK (${filteredApks.size})", maxLines = 1) },
        modifier = Modifier.testTag("apps_tab_apk_files"),
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        text = { Text("Instaladas (${filteredApps.size})", maxLines = 1) },
        modifier = Modifier.testTag("apps_tab_installed"),
      )
    }

    if (selectedTab == 0) {
      if (filteredApks.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(28.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Android,
              contentDescription = null,
              tint = FilePalette.Apk,
              modifier = Modifier.size(56.dp),
            )
            Text("No hay archivos APK", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Coloca archivos .apk o .apks en Descargas o extrae el APK de tus apps instaladas.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredApks, key = { it.id }) { item ->
            ApkFileInstallRow(
              item = item,
              onInstallClick = { onOpenApkInstaller(item) },
            )
          }
        }
      }
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = includeSystemApps,
            onClick = { onToggleIncludeSystem(!includeSystemApps) },
            label = { Text("Incluir apps del sistema") },
          )
          Text(
            text = "${filteredApps.size} apps",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (filteredApps.isEmpty() && !isLoadingApps) {
          Box(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = FilePalette.Apk,
                modifier = Modifier.size(52.dp),
              )
              Text("No se encontraron aplicaciones", style = MaterialTheme.typography.titleMedium)
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredApps, key = { it.packageName }) { app ->
              InstalledAppRow(
                app = app,
                canLaunch = remember(app.packageName) {
                  context.packageManager.getLaunchIntentForPackage(app.packageName) != null
                },
                onLaunch = { onLaunchInstalledApp(app.packageName) },
                onExportApk = { onExportInstalledAppApk(app) },
                onAppSettings = { onOpenAppSystemSettings(app.packageName) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ApkFileInstallRow(
  item: FileItem,
  onInstallClick: () -> Unit,
) {
  val context = LocalContext.current
  val meta by produceState<ApkPreviewBadgeInfo?>(
    initialValue = ApkAndAppIconHelper.getCachedApkMeta(item),
    key1 = item.id,
    key2 = item.lastModified,
  ) {
    if (value == null) {
      ApkAndAppIconHelper.loadApkIconBitmap(context, item)
      value = ApkAndAppIconHelper.getCachedApkMeta(item)
    }
  }

  Surface(
    onClick = onInstallClick,
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FileIconBadge(item = item, size = 46.dp)

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = meta?.appName?.takeIf { it.isNotBlank() } ?: item.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val subtitle =
          if (meta != null && meta!!.versionName.isNotBlank()) {
            "v${meta!!.versionName} · ${FileFormatters.formatSize(item.sizeBytes)} · ${item.name}"
          } else {
            "${FileFormatters.formatSize(item.sizeBytes)} · ${FileFormatters.formatShortDate(item.lastModified)}"
          }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      FilledTonalButton(
        onClick = onInstallClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Instalar")
      }
    }
  }
}

@Composable
private fun InstalledAppRow(
  app: InstalledAppInfo,
  canLaunch: Boolean,
  onLaunch: () -> Unit,
  onExportApk: () -> Unit,
  onAppSettings: () -> Unit,
) {
  val context = LocalContext.current
  val iconBitmap by produceState<Bitmap?>(
    initialValue = ApkAndAppIconHelper.getCachedAppBitmap(app.packageName),
    key1 = app.packageName,
  ) {
    value = ApkAndAppIconHelper.loadInstalledAppIconBitmap(context, app.packageName)
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(46.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(FilePalette.Apk.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
      ) {
        if (iconBitmap != null) {
          Image(
            bitmap = iconBitmap!!.asImageBitmap(),
            contentDescription = app.appName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .padding(3.dp)
              .clip(RoundedCornerShape(9.dp)),
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Android,
            contentDescription = app.appName,
            tint = FilePalette.Apk,
            modifier = Modifier.size(26.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = app.appName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${app.packageName} · v${app.versionName}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = FileFormatters.formatSize(app.apkSizeBytes),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        if (canLaunch) {
          IconButton(onClick = onLaunch) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "Abrir ${app.appName}")
          }
        }
        IconButton(onClick = onExportApk) {
          Icon(Icons.Rounded.Download, contentDescription = "Extraer APK de ${app.appName}")
        }
        IconButton(onClick = onAppSettings) {
          Icon(Icons.Rounded.Settings, contentDescription = "Info del sistema de ${app.appName}")
        }
      }
    }
  }
}
