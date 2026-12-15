package com.example.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import com.example.shizuku.ShizukuOperations
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

data class ApkDetailedInfo(
  val item: FileItem,
  val appName: String,
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val permissions: List<String>,
  val iconBitmap: Bitmap?,
  val installedVersionName: String?,
  val installedVersionCode: Long?,
  val isSplitBundle: Boolean,
  val splitApkFiles: List<File>,
  val stagedPrimaryApk: File,
) {
  val isAlreadyInstalled: Boolean
    get() = installedVersionCode != null

  val isUpdate: Boolean
    get() = installedVersionCode != null && versionCode > installedVersionCode

  val isDowngrade: Boolean
    get() = installedVersionCode != null && versionCode < installedVersionCode
}

sealed interface ApkInstallStatus {
  data object Idle : ApkInstallStatus
  data class Preparing(val message: String) : ApkInstallStatus
  data class Writing(val progress: Float, val currentEntry: String) : ApkInstallStatus
  data class WaitingConfirmation(val sessionId: Int, val confirmIntent: Intent?) : ApkInstallStatus
  data class Installing(val sessionId: Int) : ApkInstallStatus
  data class Success(val packageName: String, val appName: String) : ApkInstallStatus
  data class Error(val message: String) : ApkInstallStatus
}

data class ApkInstallBroadcastEvent(
  val sessionId: Int,
  val status: Int,
  val message: String?,
  val packageName: String?,
  val confirmIntent: Intent?,
)

object ApkInstallResultBus {
  private val _events = MutableSharedFlow<ApkInstallBroadcastEvent>(extraBufferCapacity = 16)
  val events: SharedFlow<ApkInstallBroadcastEvent> = _events.asSharedFlow()

  fun emit(event: ApkInstallBroadcastEvent) {
    _events.tryEmit(event)
  }
}

class ApkInstallResultReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
    val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
    val confirmIntent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_INTENT)
      }

    ApkInstallResultBus.emit(
      ApkInstallBroadcastEvent(
        sessionId = sessionId,
        status = status,
        message = message,
        packageName = packageName,
        confirmIntent = confirmIntent,
      )
    )
  }
}

class ApkInstallerEngine(
  private val context: Context,
) {
  fun canRequestPackageInstalls(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }

  suspend fun prepareAndInspectApk(
    item: FileItem,
    repo: FileRepository,
  ): Result<ApkDetailedInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val staged = repo.stageItemForPreview(item).getOrThrow()
      val stageRoot = File(context.cacheDir, "apk_install_stage").apply { mkdirs() }

      val localSourceFile =
        if (staged.isSafUri) {
          val safeDest = File(stageRoot, "saf_${System.currentTimeMillis()}_${staged.name}")
          context.contentResolver.openInputStream(Uri.parse(staged.path))?.use { input ->
            FileOutputStream(safeDest, false).use { out -> input.copyTo(out) }
          } ?: error("No se pudo leer el archivo APK desde SAF")
          safeDest
        } else {
          File(staged.path).also { check(it.exists()) { "Archivo APK no encontrado" } }
        }

      val isSplitBundle = item.extension == "apks"
      val splitFiles: List<File>
      val primaryApk: File

      if (isSplitBundle) {
        val bundleDir = File(stageRoot, "bundle_${item.name.hashCode()}_${System.currentTimeMillis()}").apply {
          mkdirs()
        }
        val extracted = mutableListOf<File>()
        ZipInputStream(BufferedInputStream(FileInputStream(localSourceFile))).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
              val cleanName = File(entry.name).name
              val outFile = File(bundleDir, cleanName)
              FileOutputStream(outFile, false).use { out -> zis.copyTo(out) }
              extracted.add(outFile)
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
        check(extracted.isNotEmpty()) { "El archivo .apks no contiene paquetes APK válidos" }
        splitFiles = extracted
        primaryApk = extracted.firstOrNull { it.name.equals("base.apk", ignoreCase = true) } ?: extracted.first()
      } else {
        splitFiles = listOf(localSourceFile)
        primaryApk = localSourceFile
      }

      val pm = context.packageManager
      val pkgInfo = ApkAndAppIconHelper.getArchivePackageInfo(
        pm = pm,
        apkPath = primaryApk.absolutePath,
        includePermissions = true,
      ) ?: error("No se pudo analizar el paquete APK (archivo dañado o inválido)")

      val appInfo = pkgInfo.applicationInfo
      appInfo?.let {
        it.sourceDir = primaryApk.absolutePath
        it.publicSourceDir = primaryApk.absolutePath
      }

      val appName =
        runCatching { appInfo?.loadLabel(pm)?.toString() }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?: item.name.substringBeforeLast('.')

      val iconBitmap =
        runCatching { appInfo?.loadIcon(pm)?.let { ApkAndAppIconHelper.drawableToBitmap(it, 256) } }
          .getOrNull()

      val versionCode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
        else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()

      val pkgName = pkgInfo.packageName ?: item.name.substringBeforeLast('.')

      val installedInfo = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(pkgName, 0)
        }
      }.getOrNull()

      val installedVerCode = installedInfo?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
        else @Suppress("DEPRECATION") it.versionCode.toLong()
      }

      val permissions = pkgInfo.requestedPermissions?.toList().orEmpty().sorted()

      ApkDetailedInfo(
        item = item,
        appName = appName,
        packageName = pkgName,
        versionName = pkgInfo.versionName ?: "—",
        versionCode = versionCode,
        minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo?.minSdkVersion ?: 0 else 0,
        targetSdk = appInfo?.targetSdkVersion ?: 0,
        permissions = permissions,
        iconBitmap = iconBitmap,
        installedVersionName = installedInfo?.versionName,
        installedVersionCode = installedVerCode,
        isSplitBundle = isSplitBundle,
        splitApkFiles = splitFiles,
        stagedPrimaryApk = primaryApk,
      )
    }
  }

  suspend fun installViaPackageInstaller(
    info: ApkDetailedInfo,
    onProgress: (Float, String) -> Unit,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val packageInstaller = context.packageManager.packageInstaller
      val totalBytes = info.splitApkFiles.sumOf { it.length().coerceAtLeast(1L) }.coerceAtLeast(1L)
      val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(info.packageName)
        setSize(totalBytes)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
      }

      val sessionId = packageInstaller.createSession(params)
      val session = packageInstaller.openSession(sessionId)

      try {
        var bytesWrittenTotal = 0L
        val buffer = ByteArray(64 * 1024)
        info.splitApkFiles.forEachIndexed { index, apkFile ->
          val entryName =
            if (info.splitApkFiles.size == 1) "base.apk"
            else apkFile.name.ifBlank { "split_$index.apk" }
          val fileLen = apkFile.length().coerceAtLeast(0L)
          onProgress((bytesWrittenTotal.toFloat() / totalBytes).coerceIn(0f, 1f), entryName)
          session.openWrite(entryName, 0L, fileLen).use { out ->
            FileInputStream(apkFile).use { input ->
              var read = input.read(buffer)
              while (read > 0) {
                out.write(buffer, 0, read)
                bytesWrittenTotal += read
                onProgress((bytesWrittenTotal.toFloat() / totalBytes).coerceIn(0f, 1f), entryName)
                read = input.read(buffer)
              }
            }
            session.fsync(out)
          }
        }

        val callbackIntent = Intent(context, ApkInstallResultReceiver::class.java)
        val flags =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
          } else {
            PendingIntent.FLAG_UPDATE_CURRENT
          }
        val pendingIntent = PendingIntent.getBroadcast(
          context,
          sessionId,
          callbackIntent,
          flags,
        )
        session.commit(pendingIntent.intentSender)
        sessionId
      } catch (t: Throwable) {
        runCatching { session.abandon() }
        throw t
      } finally {
        runCatching { session.close() }
      }
    }
  }

  suspend fun installViaShizuku(
    info: ApkDetailedInfo,
    shizuku: ShizukuOperations,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    if (info.isSplitBundle && info.splitApkFiles.size > 1) {
      return@withContext Result.failure(
        IllegalStateException("Los paquetes .apks divididos requieren el instalador estándar de Android")
      )
    }
    shizuku.installApk(info.stagedPrimaryApk)
  }

  fun translateInstallError(status: Int, rawMessage: String?): String =
    when (status) {
      PackageInstaller.STATUS_FAILURE_ABORTED -> "Instalación cancelada por el usuario."
      PackageInstaller.STATUS_FAILURE_BLOCKED -> "Instalación bloqueada por el sistema o política del dispositivo."
      PackageInstaller.STATUS_FAILURE_CONFLICT ->
        "Conflicto con una versión ya instalada (firma distinta o versión incompatible)."
      PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
        "Este APK no es compatible con la arquitectura o versión de Android del dispositivo."
      PackageInstaller.STATUS_FAILURE_INVALID -> "El archivo APK está dañado o no es válido."
      PackageInstaller.STATUS_FAILURE_STORAGE -> "Espacio de almacenamiento insuficiente para instalar."
      else -> rawMessage?.takeIf { it.isNotBlank() } ?: "No se pudo completar la instalación."
    }
}
