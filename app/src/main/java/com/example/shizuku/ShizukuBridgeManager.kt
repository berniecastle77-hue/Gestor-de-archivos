package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.BuildConfig
import com.example.data.FileFormatters
import com.example.data.FileItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import rikka.shizuku.Shizuku

enum class ShizukuConnectionStatus {
  NOT_INSTALLED,
  NOT_RUNNING,
  PERMISSION_REQUIRED,
  CONNECTING,
  READY,
}

data class ShizukuState(
  val status: ShizukuConnectionStatus = ShizukuConnectionStatus.NOT_RUNNING,
  val uid: Int? = null,
  val isManagerInstalled: Boolean = false,
  val lastError: String? = null,
) {
  val isReady: Boolean
    get() = status == ShizukuConnectionStatus.READY
}

interface ShizukuOperations {
  val state: StateFlow<ShizukuState>
  fun refreshState()
  fun requestPermissionOrBind()
  suspend fun listDirectory(path: String, favorites: Set<String>, showHidden: Boolean): Result<List<FileItem>>
  suspend fun exists(path: String): Boolean
  suspend fun isDirectory(path: String): Boolean
  suspend fun fileSize(path: String): Long
  suspend fun mkdirs(path: String): Result<Unit>
  suspend fun renameOrMove(srcPath: String, dstPath: String): Result<Unit>
  suspend fun copyWithinShizuku(srcPath: String, dstPath: String): Result<Unit>
  suspend fun deleteRecursively(path: String): Result<Unit>
  suspend fun copyLocalToShizuku(localFile: File, shizukuDestPath: String): Result<Unit>
  suspend fun copyShizukuToLocal(shizukuSrcPath: String, localDestFile: File): Result<Unit>
  suspend fun writeBytesToShizuku(shizukuDestPath: String, bytes: ByteArray): Result<Unit>
  suspend fun readBytesFromShizuku(shizukuSrcPath: String, maxBytes: Int): Result<ByteArray>
  suspend fun installApk(localApkFile: File): Result<Unit>
}

class ShizukuBridgeManager(
  private val context: Context,
) : ShizukuOperations {

  companion object {
    private const val SHIZUKU_MANAGER_PKG = "moe.shizuku.manager"
    private const val SHIZUKU_PERMISSION_REQ_CODE = 1042
    private const val CHUNK_SIZE = 128 * 1024
  }

  private val _state = MutableStateFlow(ShizukuState())
  override val state: StateFlow<ShizukuState> = _state.asStateFlow()

  @Volatile
  private var remoteService: IShizukuFileService? = null

  @Volatile
  private var isBinding: Boolean = false

  private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
    Shizuku.UserServiceArgs(
      ComponentName(context.packageName, ShizukuFileService::class.java.name)
    )
      .daemon(false)
      .processNameSuffix("shizuku_fs")
      .debuggable(BuildConfig.DEBUG)
      .version(2)
  }

  private val serviceConnection =
    object : ServiceConnection {
      override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        isBinding = false
        val stub = IShizukuFileService.Stub.asInterface(service)
        remoteService = stub
        val uid = runCatching { stub.uid }.getOrNull()
        _state.value =
          ShizukuState(
            status = ShizukuConnectionStatus.READY,
            uid = uid,
            isManagerInstalled = isShizukuManagerInstalled(),
            lastError = null,
          )
      }

      override fun onServiceDisconnected(name: ComponentName?) {
        isBinding = false
        remoteService = null
        refreshState()
      }
    }

  private val binderReceivedListener =
    Shizuku.OnBinderReceivedListener {
      refreshState()
    }

  private val binderDeadListener =
    Shizuku.OnBinderDeadListener {
      remoteService = null
      isBinding = false
      refreshState()
    }

  private val permissionResultListener =
    Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
      if (requestCode == SHIZUKU_PERMISSION_REQ_CODE) {
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
          bindServiceIfNeeded()
        }
        refreshState()
      }
    }

  init {
    runCatching {
      Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
      Shizuku.addBinderDeadListener(binderDeadListener)
      Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }
    refreshState()
  }

  fun dispose() {
    runCatching {
      Shizuku.removeBinderReceivedListener(binderReceivedListener)
      Shizuku.removeBinderDeadListener(binderDeadListener)
      Shizuku.removeRequestPermissionResultListener(permissionResultListener)
      if (remoteService != null) {
        Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
      }
    }
    remoteService = null
  }

  fun launchShizukuAppIntent(): Intent? =
    runCatching {
      context.packageManager.getLaunchIntentForPackage(SHIZUKU_MANAGER_PKG)?.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }.getOrNull()

  private fun isShizukuManagerInstalled(): Boolean =
    runCatching {
      context.packageManager.getPackageInfo(SHIZUKU_MANAGER_PKG, 0)
      true
    }.getOrDefault(false)

  override fun refreshState() {
    val installed = isShizukuManagerInstalled()
    val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    if (!binderAlive) {
      remoteService = null
      isBinding = false
      _state.value =
        ShizukuState(
          status = if (installed) ShizukuConnectionStatus.NOT_RUNNING else ShizukuConnectionStatus.NOT_INSTALLED,
          uid = null,
          isManagerInstalled = installed,
        )
      return
    }

    val preV11 = runCatching { Shizuku.isPreV11() }.getOrDefault(false)
    if (preV11) {
      _state.value =
        ShizukuState(
          status = ShizukuConnectionStatus.NOT_RUNNING,
          isManagerInstalled = installed,
          lastError = "Se requiere Shizuku v11 o superior",
        )
      return
    }

    val granted =
      runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
      }.getOrDefault(false)

    if (!granted) {
      remoteService = null
      _state.value =
        ShizukuState(
          status = ShizukuConnectionStatus.PERMISSION_REQUIRED,
          isManagerInstalled = installed,
        )
      return
    }

    val currentService = remoteService
    if (currentService != null && runCatching { currentService.asBinder().isBinderAlive }.getOrDefault(false)) {
      val uid = runCatching { currentService.uid }.getOrNull()
      _state.value =
        ShizukuState(
          status = ShizukuConnectionStatus.READY,
          uid = uid,
          isManagerInstalled = installed,
        )
    } else {
      bindServiceIfNeeded()
    }
  }

  override fun requestPermissionOrBind() {
    val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    if (!binderAlive) {
      refreshState()
      return
    }
    val granted =
      runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
      }.getOrDefault(false)
    if (!granted) {
      runCatching { Shizuku.requestPermission(SHIZUKU_PERMISSION_REQ_CODE) }
    } else {
      bindServiceIfNeeded()
    }
  }

  private fun bindServiceIfNeeded() {
    if (isBinding) return
    val installed = isShizukuManagerInstalled()
    isBinding = true
    _state.value =
      ShizukuState(
        status = ShizukuConnectionStatus.CONNECTING,
        isManagerInstalled = installed,
      )
    val ok = runCatching {
      Shizuku.bindUserService(userServiceArgs, serviceConnection)
      true
    }.getOrElse { err ->
      isBinding = false
      _state.value =
        ShizukuState(
          status = ShizukuConnectionStatus.PERMISSION_REQUIRED,
          isManagerInstalled = installed,
          lastError = err.message,
        )
      false
    }
    if (!ok) {
      isBinding = false
    }
  }

  private fun requireService(): IShizukuFileService {
    val svc = remoteService
    if (svc != null && runCatching { svc.asBinder().isBinderAlive }.getOrDefault(false)) {
      return svc
    }
    refreshState()
    error("Servicio Shizuku no conectado. Autoriza Shizuku e inténtalo de nuevo.")
  }

  override suspend fun listDirectory(
    path: String,
    favorites: Set<String>,
    showHidden: Boolean,
  ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
    runCatching {
      val svc = requireService()
      val json = svc.listDirectoryJson(path, showHidden)
      val arr = JSONArray(json)
      val items = ArrayList<FileItem>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        val name = obj.getString("name")
        val itemPath = obj.getString("path")
        val parentPath = obj.optString("parentPath", "")
        val isDir = obj.getBoolean("isDir")
        val size = obj.optLong("size", 0L)
        val mod = obj.optLong("lastModified", 0L)
        val childCount = obj.optInt("childCount", 0)
        items.add(
          FileItem(
            id = itemPath,
            name = name,
            path = itemPath,
            parentPath = parentPath,
            isDirectory = isDir,
            sizeBytes = size,
            lastModified = mod,
            fileType = FileFormatters.detectFileType(name, isDir),
            childCount = childCount,
            isFavorite = itemPath in favorites,
            isHidden = name.startsWith("."),
            isShizukuPath = true,
          )
        )
      }
      items
    }
  }

  override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
    runCatching { requireService().exists(path) }.getOrDefault(false)
  }

  override suspend fun isDirectory(path: String): Boolean = withContext(Dispatchers.IO) {
    runCatching { requireService().isDirectory(path) }.getOrDefault(false)
  }

  override suspend fun fileSize(path: String): Long = withContext(Dispatchers.IO) {
    runCatching { requireService().fileSize(path) }.getOrDefault(0L)
  }

  override suspend fun mkdirs(path: String): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      check(requireService().mkdirs(path)) { "No se pudo crear la carpeta mediante Shizuku" }
    }
  }

  override suspend fun renameOrMove(srcPath: String, dstPath: String): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      check(requireService().renameOrMove(srcPath, dstPath)) { "Error al mover o renombrar vía Shizuku" }
    }
  }

  override suspend fun copyWithinShizuku(srcPath: String, dstPath: String): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      check(requireService().copyPath(srcPath, dstPath)) { "Error al copiar dentro de Shizuku" }
    }
  }

  override suspend fun deleteRecursively(path: String): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      check(requireService().deleteRecursively(path)) { "Error al eliminar vía Shizuku" }
    }
  }

  override suspend fun copyLocalToShizuku(localFile: File, shizukuDestPath: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val svc = requireService()
        copyLocalRecursiveToService(svc, localFile, shizukuDestPath)
      }
    }

  private fun copyLocalRecursiveToService(
    svc: IShizukuFileService,
    localFile: File,
    shizukuDestPath: String,
  ) {
    if (localFile.isDirectory) {
      check(svc.mkdirs(shizukuDestPath)) { "No se pudo crear carpeta destino: $shizukuDestPath" }
      localFile.listFiles()?.forEach { child ->
        copyLocalRecursiveToService(svc, child, "$shizukuDestPath/${child.name}")
      }
    } else {
      val parent = File(shizukuDestPath).parentFile?.absolutePath
      if (!parent.isNullOrEmpty()) {
        check(svc.mkdirs(parent)) { "No se pudo crear carpeta padre: $parent" }
      }
      val total = localFile.length()
      if (total == 0L) {
        check(svc.writeChunk(shizukuDestPath, ByteArray(0), false)) { "Error al escribir archivo vacío" }
        return
      }
      val buf = ByteArray(CHUNK_SIZE)
      var append = false
      FileInputStream(localFile).use { fis ->
        while (true) {
          val read = fis.read(buf)
          if (read <= 0) break
          val slice = if (read == buf.size) buf else buf.copyOf(read)
          check(svc.writeChunk(shizukuDestPath, slice, append)) { "Error al transferir bloque a Shizuku" }
          append = true
        }
      }
    }
  }

  override suspend fun copyShizukuToLocal(shizukuSrcPath: String, localDestFile: File): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val svc = requireService()
        copyServiceRecursiveToLocal(svc, shizukuSrcPath, localDestFile)
      }
    }

  private fun copyServiceRecursiveToLocal(
    svc: IShizukuFileService,
    shizukuSrcPath: String,
    localDestFile: File,
  ) {
    if (svc.isDirectory(shizukuSrcPath)) {
      localDestFile.mkdirs()
      val arr = JSONArray(svc.listDirectoryJson(shizukuSrcPath, true))
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        val childName = obj.getString("name")
        val childPath = obj.getString("path")
        copyServiceRecursiveToLocal(svc, childPath, File(localDestFile, childName))
      }
    } else {
      localDestFile.parentFile?.mkdirs()
      val size = svc.fileSize(shizukuSrcPath)
      FileOutputStream(localDestFile, false).use { fos ->
        var offset = 0L
        while (offset < size) {
          val chunk = svc.readChunk(shizukuSrcPath, offset, CHUNK_SIZE)
          if (chunk.isEmpty()) break
          fos.write(chunk)
          offset += chunk.size
        }
      }
    }
  }

  override suspend fun writeBytesToShizuku(shizukuDestPath: String, bytes: ByteArray): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val svc = requireService()
        val parent = File(shizukuDestPath).parentFile?.absolutePath
        if (!parent.isNullOrEmpty()) {
          check(svc.mkdirs(parent)) { "No se pudo crear carpeta destino" }
        }
        if (bytes.isEmpty()) {
          check(svc.writeChunk(shizukuDestPath, ByteArray(0), false)) { "Error al escribir archivo" }
          return@runCatching
        }
        var offset = 0
        var append = false
        while (offset < bytes.size) {
          val end = (offset + CHUNK_SIZE).coerceAtMost(bytes.size)
          val slice = bytes.copyOfRange(offset, end)
          check(svc.writeChunk(shizukuDestPath, slice, append)) { "Error al guardar bloque vía Shizuku" }
          append = true
          offset = end
        }
      }
    }

  override suspend fun readBytesFromShizuku(shizukuSrcPath: String, maxBytes: Int): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      runCatching {
        val svc = requireService()
        check(svc.exists(shizukuSrcPath)) { "El archivo no existe" }
        check(!svc.isDirectory(shizukuSrcPath)) { "El destino es una carpeta" }
        val fileLen = svc.fileSize(shizukuSrcPath)
        val targetLen = if (maxBytes > 0) minOf(fileLen, maxBytes.toLong()).toInt() else fileLen.toInt()
        if (targetLen <= 0) return@runCatching ByteArray(0)
        val out = ByteArray(targetLen)
        var offset = 0
        while (offset < targetLen) {
          val toRead = (targetLen - offset).coerceAtMost(CHUNK_SIZE)
          val chunk = svc.readChunk(shizukuSrcPath, offset.toLong(), toRead)
          if (chunk.isEmpty()) break
          val copyCount = chunk.size.coerceAtMost(targetLen - offset)
          System.arraycopy(chunk, 0, out, offset, copyCount)
          offset += copyCount
        }
        if (offset == targetLen) out else out.copyOf(offset)
      }
    }

  override suspend fun installApk(localApkFile: File): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val svc = requireService()
        check(localApkFile.exists() && localApkFile.isFile) { "El archivo APK no existe" }
        val directReadable = runCatching { svc.exists(localApkFile.absolutePath) }.getOrDefault(false)
        var tempRemotePath: String? = null
        val targetPath =
          if (directReadable) {
            localApkFile.absolutePath
          } else {
            val remote = "/data/local/tmp/gestor_install_${System.currentTimeMillis()}.apk"
            copyLocalRecursiveToService(svc, localApkFile, remote)
            tempRemotePath = remote
            remote
          }
        try {
          val result = svc.installApk(targetPath)
          check(result == "SUCCESS") { result.removePrefix("ERROR:").trim().ifBlank { "Error al instalar con Shizuku" } }
        } finally {
          if (tempRemotePath != null) {
            runCatching { svc.deleteRecursively(tempRemotePath) }
          }
        }
      }
    }
}
