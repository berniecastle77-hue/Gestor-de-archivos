package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApkDetailedInfo
import com.example.data.ApkInstallStatus
import com.example.data.FileFormatters
import com.example.shizuku.ShizukuState
import com.example.ui.theme.FilePalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkInstallerScreen(
  info: ApkDetailedInfo,
  installStatus: ApkInstallStatus,
  canRequestPackageInstalls: Boolean,
  shizukuState: ShizukuState,
  canLaunchInstalledApp: Boolean,
  onInstallInApp: () -> Unit,
  onInstallWithShizuku: () -> Unit,
  onRequestInstallPermission: () -> Unit,
  onLaunchConfirmIntent: () -> Unit,
  onOpenInstalledApp: (String) -> Unit,
  onOpenExternal: () -> Unit,
  onInspectContents: () -> Unit,
  onShare: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  var showPermissions by remember { mutableStateOf(false) }

  val isBusy =
    installStatus is ApkInstallStatus.Preparing ||
      installStatus is ApkInstallStatus.Writing ||
      installStatus is ApkInstallStatus.WaitingConfirmation ||
      installStatus is ApkInstallStatus.Installing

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
          Text(
            text = "Instalador de APK",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        actions = {
          IconButton(onClick = onInspectContents) {
            Icon(Icons.Rounded.FolderZip, contentDescription = "Explorar contenido del APK")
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
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Hero App Identity Card with Real Icon
        item {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(FilePalette.Apk.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  if (info.iconBitmap != null) {
                    Image(
                      bitmap = info.iconBitmap.asImageBitmap(),
                      contentDescription = info.appName,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Android,
                      contentDescription = info.appName,
                      tint = FilePalette.Apk,
                      modifier = Modifier.size(40.dp),
                    )
                  }
                }

                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = info.appName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = info.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "v${info.versionName} (${info.versionCode}) · ${FileFormatters.formatSize(info.item.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              val (statusLabel, statusColor) =
                when {
                  info.isUpdate ->
                    "Actualización (instalada: v${info.installedVersionName})" to FilePalette.Apk
                  info.isDowngrade ->
                    "Versión anterior (instalada: v${info.installedVersionName})" to FilePalette.Favorites
                  info.isAlreadyInstalled ->
                    "Ya instalada (v${info.installedVersionName})" to FilePalette.MainStorage
                  else ->
                    "Nueva instalación" to MaterialTheme.colorScheme.primary
                }

              Surface(
                color = statusColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
        }

        // Unknown sources permission warning if missing
        if (!canRequestPackageInstalls) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
              ),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                  )
                  Text(
                    text = "Permiso requerido para instalar",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                Text(
                  text = "Activa \"Instalar aplicaciones desconocidas\" para Gestor de archivos + para instalar APKs directamente desde la app.",
                  style = MaterialTheme.typography.bodySmall,
                )
                FilledTonalButton(
                  onClick = onRequestInstallPermission,
                  modifier = Modifier.testTag("grant_install_packages_button"),
                ) {
                  Text("Conceder permiso")
                }
              }
            }
          }
        }

        // Live Install Progress & Result Card
        if (installStatus !is ApkInstallStatus.Idle) {
          item {
            InstallProgressCard(
              status = installStatus,
              canLaunchInstalledApp = canLaunchInstalledApp,
              onLaunchConfirmIntent = onLaunchConfirmIntent,
              onOpenInstalledApp = { onOpenInstalledApp(info.packageName) },
              onRetry = onInstallInApp,
              onOpenExternal = onOpenExternal,
            )
          }
        }

        // Primary Install Action Buttons
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val installLabel =
              when {
                isBusy -> "Instalando..."
                installStatus is ApkInstallStatus.Success -> "Reinstalar aplicación"
                info.isUpdate -> "Actualizar aplicación"
                info.isAlreadyInstalled -> "Reinstalar aplicación"
                else -> "Instalar aplicación"
              }
            Button(
              onClick = {
                if (canRequestPackageInstalls) onInstallInApp()
                else onRequestInstallPermission()
              },
              enabled = !isBusy,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("install_apk_confirm_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(Icons.Rounded.InstallMobile, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (canRequestPackageInstalls) installLabel else "Permitir e instalar",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
            }

            if (shizukuState.isReady && !info.isSplitBundle) {
              FilledTonalButton(
                onClick = onInstallWithShizuku,
                enabled = !isBusy,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("install_apk_shizuku_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Instalar vía Shizuku (directo)")
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onInspectContents,
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ver contenido", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = onOpenExternal,
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Instalador sistema", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }

        // Package Technical Info
        item {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Detalles del paquete",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              ApkDetailLine("Archivo", info.item.name)
              ApkDetailLine("Versión", "${info.versionName} (código ${info.versionCode})")
              ApkDetailLine(
                "Compatibilidad SDK",
                "Mínimo Android API ${info.minSdk} · Objetivo API ${info.targetSdk}",
              )
              if (info.isSplitBundle) {
                ApkDetailLine("Paquetes divididos", "${info.splitApkFiles.size} archivos APK")
              }
              ApkDetailLine("Ruta", info.item.path)
            }
          }
        }

        // Collapsible Permissions List
        item {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { showPermissions = !showPermissions }
                  .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Permisos solicitados (${info.permissions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text =
                      if (info.permissions.isEmpty()) "No solicita permisos en el manifiesto"
                      else if (showPermissions) "Toca para ocultar"
                      else "Toca para revisar los permisos del APK",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (info.permissions.isNotEmpty()) {
                  Icon(
                    imageVector = if (showPermissions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                  )
                }
              }

              AnimatedVisibility(visible = showPermissions && info.permissions.isNotEmpty()) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                  info.permissions.forEach { perm ->
                    val shortName = perm.substringAfterLast('.')
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                      Text(
                        text = shortName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                      )
                      Text(
                        text = perm,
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
    }
  }
}

@Composable
private fun InstallProgressCard(
  status: ApkInstallStatus,
  canLaunchInstalledApp: Boolean,
  onLaunchConfirmIntent: () -> Unit,
  onOpenInstalledApp: () -> Unit,
  onRetry: () -> Unit,
  onOpenExternal: () -> Unit,
) {
  when (status) {
    ApkInstallStatus.Idle -> Unit
    is ApkInstallStatus.Preparing -> {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(status.message, style = MaterialTheme.typography.titleSmall)
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
          )
        }
      }
    }
    is ApkInstallStatus.Writing -> {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Preparando ${status.currentEntry}...",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "${(status.progress * 100).toInt()}%",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
          }
          LinearProgressIndicator(
            progress = { status.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
          )
        }
      }
    }
    is ApkInstallStatus.WaitingConfirmation -> {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Esperando confirmación de instalación...",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
          )
          if (status.confirmIntent != null) {
            FilledTonalButton(onClick = onLaunchConfirmIntent) {
              Text("Mostrar confirmación")
            }
          }
        }
      }
    }
    is ApkInstallStatus.Installing -> {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Instalando aplicación en el sistema...",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
          )
        }
      }
    }
    is ApkInstallStatus.Success -> {
      Surface(
        color = FilePalette.Apk.copy(alpha = 0.14f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, FilePalette.Apk.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("apk_install_success_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = FilePalette.Apk)
            Text(
              text = "¡${status.appName} instalada correctamente!",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = FilePalette.Apk,
            )
          }
          if (canLaunchInstalledApp) {
            Button(
              onClick = onOpenInstalledApp,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Abrir aplicación")
            }
          }
        }
      }
    }
    is ApkInstallStatus.Error -> {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
              text = "No se pudo instalar",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
          }
          Text(status.message, style = MaterialTheme.typography.bodySmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onRetry) {
              Text("Reintentar")
            }
            OutlinedButton(onClick = onOpenExternal) {
              Text("Usar sistema")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ApkDetailLine(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
