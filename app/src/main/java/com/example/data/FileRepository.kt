package com.example.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.shizuku.ShizukuBridgeManager
import com.example.shizuku.ShizukuOperations
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

sealed interface TransferResult {
  data class Success(val count: Int, val undoAction: UndoAction) : TransferResult
  data class Conflict(val conflictingNames: List<String>, val items: List<FileItem>, val targetDir: String, val isMove: Boolean) : TransferResult
  data class Error(val message: String) : TransferResult
}

data class LrcLoadResult(
  val rawText: String?,
  val sourceLabel: String?,
  val resolvedPath: String?,
  val nearbyLrcFiles: List<FileItem> = emptyList(),
)

class FileRepository(
  private val context: Context,
  private val prefs: PreferencesRepository,
  val shizuku: ShizukuOperations = ShizukuBridgeManager(context),
) {
  companion object {
    fun isShizukuTargetPath(path: String): Boolean {
      if (path.isBlank() || path.startsWith("content://")) return false
      val norm = path.replace('\\', '/').trimEnd('/')
      val segments = norm.split('/')
      for (i in 0 until segments.size - 1) {
        if (segments[i].equals("Android", ignoreCase = true) &&
          (segments[i + 1].equals("data", ignoreCase = true) ||
            segments[i + 1].equals("obb", ignoreCase = true))
        ) {
          return true
        }
      }
      return false
    }
  }

  private val appWorkspaceDir: File = File(context.filesDir, "Almacenamiento")
  val trashDir: File = File(context.filesDir, ".papelera")
  private val shizukuCacheDir: File = File(context.cacheDir, "shizuku_stage")

  val externalRootPath: String
    get() = runCatching { Environment.getExternalStorageDirectory()?.absolutePath }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?: "/storage/emulated/0"

  val androidDataDirPath: String
    get() = "$externalRootPath/Android/data"

  val androidObbDirPath: String
    get() = "$externalRootPath/Android/obb"

  fun hasAllFilesAccess(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
    } else {
      false
    }

  val isUsingExternalStorage: Boolean
    get() = hasAllFilesAccess() && runCatching {
      val ext = Environment.getExternalStorageDirectory()
      ext != null && ext.exists() && ext.canRead()
    }.getOrDefault(false)

  val rootDir: File
    get() =
      if (isUsingExternalStorage) Environment.getExternalStorageDirectory()
      else appWorkspaceDir

  val downloadsDir: File
    get() =
      if (isUsingExternalStorage) File(rootDir, Environment.DIRECTORY_DOWNLOADS)
      else File(appWorkspaceDir, "Descargas")

  val documentsDir: File
    get() =
      if (isUsingExternalStorage) File(rootDir, Environment.DIRECTORY_DOCUMENTS)
      else File(appWorkspaceDir, "Documentos")

  val imagesDir: File
    get() =
      if (isUsingExternalStorage) File(rootDir, Environment.DIRECTORY_PICTURES)
      else File(appWorkspaceDir, "Imágenes")

  val musicDir: File
    get() =
      if (isUsingExternalStorage) File(rootDir, Environment.DIRECTORY_MUSIC)
      else File(appWorkspaceDir, "Música")

  val videosDir: File
    get() =
      if (isUsingExternalStorage) File(rootDir, Environment.DIRECTORY_MOVIES)
      else File(appWorkspaceDir, "Vídeos")

  suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
    trashDir.mkdirs()
    val firstWorkspaceLaunch = !appWorkspaceDir.exists()
    appWorkspaceDir.mkdirs()
    val wsDownloads = File(appWorkspaceDir, "Descargas").apply { mkdirs() }
    val wsDocuments = File(appWorkspaceDir, "Documentos").apply { mkdirs() }
    File(appWorkspaceDir, "Imágenes").mkdirs()
    File(appWorkspaceDir, "Música").mkdirs()
    File(appWorkspaceDir, "Vídeos").mkdirs()
    val wsProjects = File(appWorkspaceDir, "Proyectos").apply { mkdirs() }

    if (firstWorkspaceLaunch) {
      val guide = File(wsDocuments, "Bienvenido.txt")
      if (!guide.exists()) {
        guide.writeText(
          """
          Gestor de archivos +
          ====================
          
          Bienvenido a tu espacio de archivos con Vista Dual (Multiventana).
          
          Consejos rápidos:
          • Concede el permiso "Acceso a todos los archivos" para explorar todas las carpetas reales del dispositivo.
          • Activa "Multiventana" en la barra superior para dividir la pantalla en dos ventanas independientes.
          • Mantén pulsado cualquier archivo o carpeta (o arrastra desde el icono de agarre) para moverlo o copiarlo a la otra ventana.
          • Usa el botón "+" para crear carpetas, archivos HTML/texto, nuevos PDF o importar desde tu dispositivo.
          """.trimIndent()
        )
      }
      val notes = File(wsDownloads, "Notas_Inicio.md")
      if (!notes.exists()) {
        notes.writeText(
          """
          # Notas de prueba
          
          Puedes arrastrar este archivo desde **Descargas** hacia **Documentos** o **Proyectos** usando la vista Multiventana.
          También puedes comprimirlo en `.zip`, editarlo o marcarlo como favorito.
          """.trimIndent()
        )
      }
      val configSample = File(wsProjects, "config.json")
      if (!configSample.exists()) {
        configSample.writeText(
          """
          {
            "app": "Gestor de archivos +",
            "dualPane": true,
            "dragAndDrop": true,
            "version": "1.0"
          }
          """.trimIndent()
        )
      }
    }
  }

  suspend fun listDirectoryResult(
    dirPath: String,
    favorites: Set<String>,
    showHidden: Boolean,
  ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
    if (isShizukuTargetPath(dirPath)) {
      shizuku.refreshState()
      if (!shizuku.state.value.isReady) {
        return@withContext Result.failure(
          IllegalStateException("Conecta y autoriza Shizuku para explorar Android/data y Android/obb")
        )
      }
      return@withContext shizuku.listDirectory(dirPath, favorites, showHidden)
    }
    val dir = File(dirPath)
    if (!dir.exists() || !dir.isDirectory) return@withContext Result.success(emptyList())
    val children = dir.listFiles() ?: return@withContext Result.success(emptyList())
    Result.success(
      children
        .filter { showHidden || !it.name.startsWith(".") }
        .map { file -> file.toFileItem(favorites) }
    )
  }

  suspend fun listDirectory(
    dirPath: String,
    favorites: Set<String>,
    showHidden: Boolean,
  ): List<FileItem> = listDirectoryResult(dirPath, favorites, showHidden).getOrDefault(emptyList())

  suspend fun listCategory(
    category: FileCategory,
    favorites: Set<String>,
    showHidden: Boolean,
  ): List<FileItem> = withContext(Dispatchers.IO) {
    when (category) {
      FileCategory.MAIN_STORAGE -> listDirectory(rootDir.absolutePath, favorites, showHidden)
      FileCategory.DOWNLOADS -> listDirectory(downloadsDir.absolutePath, favorites, showHidden)
      FileCategory.TRASH -> {
        val originals = prefs.getTrashOriginalsMap()
        val files = trashDir.listFiles() ?: emptyArray()
        files.map { file ->
          file.toFileItem(favorites, originalPathForTrash = originals[file.name])
        }
      }
      FileCategory.FAVORITES -> {
        favorites.mapNotNull { path ->
          if (isShizukuTargetPath(path)) {
            if (shizuku.state.value.isReady && shizuku.exists(path)) {
              val f = File(path)
              val isDir = shizuku.isDirectory(path)
              val sz = if (isDir) 0L else shizuku.fileSize(path)
              FileItem(
                id = path,
                name = f.name,
                path = path,
                parentPath = f.parentFile?.absolutePath ?: "",
                isDirectory = isDir,
                sizeBytes = sz,
                lastModified = 0L,
                fileType = FileFormatters.detectFileType(f.name, isDir),
                isFavorite = true,
                isHidden = f.name.startsWith("."),
                isShizukuPath = true,
              )
            } else null
          } else {
            val file = File(path)
            if (file.exists()) file.toFileItem(favorites) else null
          }
        }
      }
      FileCategory.RECENT -> {
        collectAllFiles(rootDir, showHidden)
          .filter { !it.isDirectory }
          .sortedByDescending { it.lastModified() }
          .take(60)
          .map { it.toFileItem(favorites) }
      }
      FileCategory.IMAGES -> {
        collectAllFiles(rootDir, showHidden)
          .filter { FileFormatters.detectFileType(it.name, it.isDirectory) == FileType.IMAGE }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.AUDIO -> {
        collectAllFiles(rootDir, showHidden)
          .filter { FileFormatters.detectFileType(it.name, it.isDirectory) == FileType.AUDIO }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.VIDEOS -> {
        collectAllFiles(rootDir, showHidden)
          .filter { FileFormatters.detectFileType(it.name, it.isDirectory) == FileType.VIDEO }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.DOCUMENTS -> {
        collectAllFiles(rootDir, showHidden)
          .filter {
            val type = FileFormatters.detectFileType(it.name, it.isDirectory)
            type == FileType.DOCUMENT || type == FileType.SPREADSHEET || type == FileType.PDF || type == FileType.CODE
          }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.ARCHIVES -> {
        collectAllFiles(rootDir, showHidden)
          .filter {
            val type = FileFormatters.detectFileType(it.name, it.isDirectory)
            type == FileType.ARCHIVE
          }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.APPS -> {
        collectAllFiles(rootDir, showHidden)
          .filter {
            val type = FileFormatters.detectFileType(it.name, it.isDirectory)
            type == FileType.APK
          }
          .map { it.toFileItem(favorites) }
      }
      FileCategory.ANALYZER -> emptyList()
    }
  }

  suspend fun listSafDirectory(
    treeUriStr: String,
    documentId: String?,
    favorites: Set<String>,
  ): List<FileItem> = withContext(Dispatchers.IO) {
    val treeUri = Uri.parse(treeUriStr)
    val parentDocId = documentId ?: DocumentsContract.getTreeDocumentId(treeUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val result = mutableListOf<FileItem>()

    val projection = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    runCatching {
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

        while (cursor.moveToNext()) {
          val docId = cursor.getString(idCol)
          val name = cursor.getString(nameCol) ?: "Sin nombre"
          val mime = cursor.getString(mimeCol) ?: ""
          val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
          val mod = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)
          val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()

          result.add(
            FileItem(
              id = docUri,
              name = name,
              path = docUri,
              parentPath = treeUriStr,
              isDirectory = isDir,
              sizeBytes = size,
              lastModified = mod,
              fileType = FileFormatters.detectFileType(name, isDir),
              childCount = 0,
              isFavorite = docUri in favorites,
              isHidden = name.startsWith("."),
              isSafUri = true,
              safTreeUri = treeUriStr,
              safDocumentId = docId,
            )
          )
        }
      }
    }
    result
  }

  suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
    val statFs = StatFs(Environment.getDataDirectory().path)
    val total = statFs.totalBytes
    val free = statFs.availableBytes
    val used = (total - free).coerceAtLeast(0L)

    val allFiles = collectAllFiles(rootDir, includeHidden = true).filter { !it.isDirectory }
    val breakdown = mutableMapOf<FileType, Long>()
    var workspaceBytes = 0L
    allFiles.forEach { file ->
      val len = file.length()
      workspaceBytes += len
      val type = FileFormatters.detectFileType(file.name, false)
      breakdown[type] = (breakdown[type] ?: 0L) + len
    }

    val trashBytes = collectAllFiles(trashDir, includeHidden = true)
      .filter { !it.isDirectory }
      .sumOf { it.length() }

    StorageStats(
      totalBytes = total,
      usedBytes = used,
      freeBytes = free,
      appWorkspaceBytes = workspaceBytes,
      categoryBreakdown = breakdown,
      trashBytes = trashBytes,
      totalFilesCount = allFiles.size,
    )
  }

  suspend fun getLargeFiles(minBytes: Long = 1024L, favorites: Set<String>): List<FileItem> =
    withContext(Dispatchers.IO) {
      collectAllFiles(rootDir, includeHidden = false)
        .filter { !it.isDirectory && it.length() >= minBytes }
        .sortedByDescending { it.length() }
        .take(50)
        .map { it.toFileItem(favorites) }
    }

  suspend fun createFolder(parentPath: String, name: String): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanName = name.trim().replace("/", "_")
      require(cleanName.isNotEmpty()) { "El nombre no puede estar vacío" }
      if (isShizukuTargetPath(parentPath)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku primero" }
        val destPath = "${parentPath.trimEnd('/')}/$cleanName"
        check(!shizuku.exists(destPath)) { "Ya existe una carpeta o archivo con ese nombre" }
        shizuku.mkdirs(destPath).getOrThrow()
        return@runCatching File(destPath)
      }
      val target = File(parentPath, cleanName)
      check(!target.exists()) { "Ya existe una carpeta o archivo con ese nombre" }
      check(target.mkdirs()) { "No se pudo crear la carpeta" }
      target
    }
  }

  suspend fun createTextFile(parentPath: String, name: String, content: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = name.trim().replace("/", "_")
        require(cleanName.isNotEmpty()) { "El nombre no puede estar vacío" }
        val finalName = if (cleanName.contains('.')) cleanName else "$cleanName.txt"
        if (isShizukuTargetPath(parentPath)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku primero" }
          val destPath = "${parentPath.trimEnd('/')}/$finalName"
          check(!shizuku.exists(destPath)) { "Ya existe un archivo con ese nombre" }
          shizuku.writeBytesToShizuku(destPath, content.toByteArray(Charsets.UTF_8)).getOrThrow()
          return@runCatching File(destPath)
        }
        val target = File(parentPath, finalName)
        check(!target.exists()) { "Ya existe un archivo con ese nombre" }
        target.writeText(content)
        target
      }
    }

  suspend fun createBlankPdf(parentPath: String, name: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = name.trim().replace("/", "_")
        require(cleanName.isNotEmpty()) { "El nombre no puede estar vacío" }
        val finalName = if (cleanName.lowercase().endsWith(".pdf")) cleanName else "$cleanName.pdf"
        val pdfBytes = buildBlankPdfBytes()
        if (isShizukuTargetPath(parentPath)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku primero" }
          val destPath = "${parentPath.trimEnd('/')}/$finalName"
          check(!shizuku.exists(destPath)) { "Ya existe un archivo con ese nombre" }
          shizuku.writeBytesToShizuku(destPath, pdfBytes).getOrThrow()
          return@runCatching File(destPath)
        }
        val target = File(parentPath, finalName)
        check(!target.exists()) { "Ya existe un archivo con ese nombre" }
        target.writeBytes(pdfBytes)
        target
      }
    }

  private fun buildBlankPdfBytes(widthPt: Int = 595, heightPt: Int = 842): ByteArray {
    val header = "%PDF-1.4\n"
    val obj1 = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
    val obj2 = "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
    val obj3 = "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $widthPt $heightPt] /Contents 4 0 R >>\nendobj\n"
    val obj4 = "4 0 obj\n<< /Length 0 >>\nstream\n\nendstream\nendobj\n"
    val o1 = header.length
    val o2 = o1 + obj1.length
    val o3 = o2 + obj2.length
    val o4 = o3 + obj3.length
    val xrefStart = o4 + obj4.length
    val xref = buildString {
      append("xref\n0 5\n")
      append("0000000000 65535 f \n")
      append(String.format(java.util.Locale.US, "%010d 00000 n \n", o1))
      append(String.format(java.util.Locale.US, "%010d 00000 n \n", o2))
      append(String.format(java.util.Locale.US, "%010d 00000 n \n", o3))
      append(String.format(java.util.Locale.US, "%010d 00000 n \n", o4))
      append("trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
    }
    return (header + obj1 + obj2 + obj3 + obj4 + xref).toByteArray(Charsets.US_ASCII)
  }

  suspend fun saveEditedPdf(
    sourceItem: FileItem,
    pages: List<PdfPageModel>,
    overwriteOriginal: Boolean,
  ): Result<File> = withContext(Dispatchers.IO) {
    val shizukuTarget = sourceItem.shizukuOriginalPath ?: sourceItem.path.takeIf { isShizukuTargetPath(it) }
    if (shizukuTarget != null) {
      return@withContext runCatching {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para guardar en Android/data o Android/obb" }
        val renderedTemp = PdfExportEngine.renderEditedPdfToTempFile(context, sourceItem, pages).getOrThrow()
        try {
          val destPath =
            if (overwriteOriginal) {
              shizukuTarget
            } else {
              val parentDir = File(shizukuTarget).parentFile?.absolutePath ?: androidDataDirPath
              val baseName = sourceItem.name.removeSuffix(".pdf").removeSuffix(".PDF").ifEmpty { "Documento" }
              generateUniqueShizukuPath(parentDir, "${baseName}_editado.pdf")
            }
          shizuku.copyLocalToShizuku(renderedTemp, destPath).getOrThrow()
          File(destPath)
        } finally {
          renderedTemp.delete()
        }
      }
    }
    PdfExportEngine.exportPdf(
      context = context,
      sourceItem = sourceItem,
      pages = pages,
      overwriteOriginal = overwriteOriginal,
      fallbackDir = documentsDir,
    )
  }

  suspend fun readTextContent(item: FileItem): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val remotePath = item.shizukuOriginalPath ?: item.path
      if (item.isShizukuPath || isShizukuTargetPath(remotePath)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para leer este archivo" }
        val size = shizuku.fileSize(remotePath)
        require(size <= 2 * 1024 * 1024) { "Archivo demasiado grande para vista de texto (>2 MB)" }
        val bytes = shizuku.readBytesFromShizuku(remotePath, 2 * 1024 * 1024).getOrThrow()
        return@runCatching bytes.toString(Charsets.UTF_8)
      }
      if (item.isSafUri) {
        context.contentResolver.openInputStream(Uri.parse(item.path))?.bufferedReader()?.use {
          it.readText()
        } ?: error("No se pudo abrir el archivo")
      } else {
        val file = File(item.path)
        require(file.length() <= 2 * 1024 * 1024) { "Archivo demasiado grande para vista de texto (>2 MB)" }
        file.readText()
      }
    }
  }

  suspend fun writeTextContent(item: FileItem, content: String): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      check(!item.isSafUri) { "Edición directa disponible solo en almacenamiento local" }
      val remotePath = item.shizukuOriginalPath ?: item.path
      if (item.isShizukuPath || isShizukuTargetPath(remotePath)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para guardar cambios" }
        shizuku.writeBytesToShizuku(remotePath, content.toByteArray(Charsets.UTF_8)).getOrThrow()
        return@runCatching
      }
      File(item.path).writeText(content)
    }
  }

  suspend fun renameItem(item: FileItem, newName: String): Result<FileItem> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanName = newName.trim().replace("/", "_")
      require(cleanName.isNotEmpty()) { "El nombre no puede estar vacío" }
      check(!item.isSafUri) { "No se puede renombrar archivos externos de solo lectura" }
      if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para renombrar aquí" }
        val parent = File(item.path).parentFile?.absolutePath ?: item.parentPath
        val dstPath = "${parent.trimEnd('/')}/$cleanName"
        check(!shizuku.exists(dstPath)) { "Ya existe un elemento llamado \"$cleanName\"" }
        shizuku.renameOrMove(item.path, dstPath).getOrThrow()
        prefs.updateFavoritePath(item.path, dstPath)
        val isDir = shizuku.isDirectory(dstPath)
        val sz = if (isDir) 0L else shizuku.fileSize(dstPath)
        return@runCatching item.copy(
          id = dstPath,
          name = cleanName,
          path = dstPath,
          parentPath = parent,
          isDirectory = isDir,
          sizeBytes = sz,
          fileType = FileFormatters.detectFileType(cleanName, isDir),
          isHidden = cleanName.startsWith("."),
          isShizukuPath = true,
        )
      }
      val src = File(item.path)
      val dst = File(src.parentFile, cleanName)
      check(!dst.exists()) { "Ya existe un elemento llamado \"$cleanName\"" }
      check(src.renameTo(dst)) { "Error al renombrar" }
      prefs.updateFavoritePath(src.absolutePath, dst.absolutePath)
      dst.toFileItem(emptySet())
    }
  }

  suspend fun transferItems(
    items: List<FileItem>,
    targetDirPath: String,
    isMove: Boolean,
    conflictStrategy: ConflictStrategy? = null,
  ): TransferResult = withContext(Dispatchers.IO) {
    val cleanTargetDir = targetDirPath.trimEnd('/').ifEmpty { "/" }
    val dstIsShizuku = isShizukuTargetPath(cleanTargetDir)
    val anySrcIsShizuku = items.any { it.isShizukuPath || isShizukuTargetPath(it.path) }

    if (dstIsShizuku || anySrcIsShizuku) {
      shizuku.refreshState()
      if (!shizuku.state.value.isReady) {
        return@withContext TransferResult.Error("Conecta y autoriza Shizuku para operar en Android/data u obb")
      }
    }

    if (dstIsShizuku) {
      if (!shizuku.exists(cleanTargetDir) || !shizuku.isDirectory(cleanTargetDir)) {
        return@withContext TransferResult.Error("La carpeta de destino en Android/data u obb no es válida")
      }
    } else {
      val targetDir = File(cleanTargetDir)
      if (!targetDir.exists() || !targetDir.isDirectory) {
        return@withContext TransferResult.Error("La carpeta de destino no es válida")
      }
    }

    // Prevent dropping a folder into itself or its own descendant
    for (item in items) {
      val itemIsShizuku = item.isShizukuPath || isShizukuTargetPath(item.path)
      if (!item.isSafUri && item.isDirectory) {
        val srcNorm =
          if (itemIsShizuku) item.path.replace('\\', '/').trimEnd('/')
          else runCatching { File(item.path).canonicalPath }.getOrDefault(item.path)
        val dstNorm =
          if (dstIsShizuku) cleanTargetDir.replace('\\', '/').trimEnd('/')
          else runCatching { File(cleanTargetDir).canonicalPath }.getOrDefault(cleanTargetDir)
        if (dstNorm == srcNorm || dstNorm.startsWith("$srcNorm/")) {
          return@withContext TransferResult.Error("No puedes mover o copiar una carpeta dentro de sí misma")
        }
      }
      if (isMove && !item.isSafUri && item.parentPath.trimEnd('/') == cleanTargetDir) {
        return@withContext TransferResult.Error("El archivo ya se encuentra en esta carpeta")
      }
    }

    val conflicts =
      items.filter { item ->
        val candidatePath = "$cleanTargetDir/${item.name}"
        if (dstIsShizuku) shizuku.exists(candidatePath) else File(cleanTargetDir, item.name).exists()
      }.map { it.name }

    if (conflicts.isNotEmpty() && conflictStrategy == null) {
      return@withContext TransferResult.Conflict(conflicts, items, cleanTargetDir, isMove)
    }
    if (conflictStrategy == ConflictStrategy.CANCEL) {
      return@withContext TransferResult.Error("Operación cancelada")
    }

    val movedPairs = mutableListOf<Pair<String, String>>()
    val createdCopies = mutableListOf<String>()
    var count = 0

    for (item in items) {
      val baseDestPath = "$cleanTargetDir/${item.name}"
      val existsInDest =
        if (dstIsShizuku) shizuku.exists(baseDestPath) else File(baseDestPath).exists()

      val finalDestPath =
        if (existsInDest) {
          when (conflictStrategy) {
            ConflictStrategy.OVERWRITE -> {
              if (dstIsShizuku) {
                shizuku.deleteRecursively(baseDestPath)
              } else {
                val baseDest = File(baseDestPath)
                if (baseDest.isDirectory) baseDest.deleteRecursively() else baseDest.delete()
              }
              baseDestPath
            }
            ConflictStrategy.KEEP_BOTH, null -> {
              if (dstIsShizuku) generateUniqueShizukuPath(cleanTargetDir, item.name)
              else generateUniqueFile(File(cleanTargetDir), item.name).absolutePath
            }
            ConflictStrategy.CANCEL -> continue
          }
        } else {
          baseDestPath
        }

      val srcIsShizuku = item.isShizukuPath || isShizukuTargetPath(item.path)

      val opResult: Result<Unit> =
        when {
          item.isSafUri -> runCatching {
            val uri = Uri.parse(item.path)
            if (dstIsShizuku) {
              shizukuCacheDir.mkdirs()
              val tmp = File(shizukuCacheDir, "saf_${System.currentTimeMillis()}_${item.name}")
              try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                  FileOutputStream(tmp).use { output -> input.copyTo(output) }
                } ?: error("No se pudo leer el archivo externo")
                shizuku.copyLocalToShizuku(tmp, finalDestPath).getOrThrow()
              } finally {
                tmp.delete()
              }
            } else {
              context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(File(finalDestPath)).use { output -> input.copyTo(output) }
              } ?: error("No se pudo leer el archivo externo")
            }
            createdCopies.add(finalDestPath)
          }

          srcIsShizuku && dstIsShizuku -> runCatching {
            if (!shizuku.exists(item.path)) return@runCatching
            if (isMove) {
              shizuku.renameOrMove(item.path, finalDestPath).getOrThrow()
              movedPairs.add(finalDestPath to item.path)
              prefs.updateFavoritePath(item.path, finalDestPath)
            } else {
              shizuku.copyWithinShizuku(item.path, finalDestPath).getOrThrow()
              createdCopies.add(finalDestPath)
            }
          }

          srcIsShizuku && !dstIsShizuku -> runCatching {
            if (!shizuku.exists(item.path)) return@runCatching
            val dstFile = File(finalDestPath)
            shizuku.copyShizukuToLocal(item.path, dstFile).getOrThrow()
            if (isMove) {
              shizuku.deleteRecursively(item.path).getOrThrow()
              movedPairs.add(finalDestPath to item.path)
              prefs.updateFavoritePath(item.path, finalDestPath)
            } else {
              createdCopies.add(finalDestPath)
            }
          }

          !srcIsShizuku && dstIsShizuku -> runCatching {
            val src = File(item.path)
            if (!src.exists()) return@runCatching
            shizuku.copyLocalToShizuku(src, finalDestPath).getOrThrow()
            if (isMove) {
              if (src.isDirectory) src.deleteRecursively() else src.delete()
              movedPairs.add(finalDestPath to src.absolutePath)
              prefs.updateFavoritePath(src.absolutePath, finalDestPath)
            } else {
              createdCopies.add(finalDestPath)
            }
          }

          else -> runCatching {
            val src = File(item.path)
            val finalDest = File(finalDestPath)
            if (!src.exists()) return@runCatching
            if (isMove) {
              val renamed = src.renameTo(finalDest)
              if (renamed) {
                movedPairs.add(finalDest.absolutePath to src.absolutePath)
                prefs.updateFavoritePath(src.absolutePath, finalDest.absolutePath)
              } else {
                copyRecursivelyCompat(src, finalDest)
                if (src.isDirectory) src.deleteRecursively() else src.delete()
                movedPairs.add(finalDest.absolutePath to src.absolutePath)
                prefs.updateFavoritePath(src.absolutePath, finalDest.absolutePath)
              }
            } else {
              copyRecursivelyCompat(src, finalDest)
              createdCopies.add(finalDest.absolutePath)
            }
          }
        }

      if (opResult.isFailure) {
        return@withContext TransferResult.Error(
          opResult.exceptionOrNull()?.message ?: "Error al transferir ${item.name}"
        )
      }
      count++
    }

    val label = if (isMove) "Movidos $count elemento(s)" else "Copiados $count elemento(s)"
    TransferResult.Success(
      count = count,
      undoAction = UndoAction(
        description = label,
        movedPairs = movedPairs,
        createdCopies = createdCopies,
      ),
    )
  }

  suspend fun moveToTrash(items: List<FileItem>): Result<UndoAction> = withContext(Dispatchers.IO) {
    runCatching {
      trashDir.mkdirs()
      val trashedNames = mutableListOf<String>()
      for (item in items) {
        if (item.isSafUri) continue
        if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para eliminar de Android/data u obb" }
          if (!shizuku.exists(item.path)) continue
          val dest = generateUniqueFile(trashDir, item.name)
          shizuku.copyShizukuToLocal(item.path, dest).getOrThrow()
          shizuku.deleteRecursively(item.path).getOrThrow()
          prefs.recordTrashOriginal(dest.name, item.path)
          trashedNames.add(dest.name)
          continue
        }
        val src = File(item.path)
        if (!src.exists()) continue
        val dest = generateUniqueFile(trashDir, src.name)
        val ok = src.renameTo(dest)
        if (!ok) {
          copyRecursivelyCompat(src, dest)
          if (src.isDirectory) src.deleteRecursively() else src.delete()
        }
        prefs.recordTrashOriginal(dest.name, src.absolutePath)
        trashedNames.add(dest.name)
      }
      UndoAction(
        description = "${trashedNames.size} elemento(s) enviados a la papelera",
        trashedNames = trashedNames,
      )
    }
  }

  suspend fun restoreFromTrash(items: List<FileItem>): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val originals = prefs.getTrashOriginalsMap()
      var restored = 0
      for (item in items) {
        val trashFile = File(item.path)
        if (!trashFile.exists()) continue
        val originalPath = originals[trashFile.name]
        if (originalPath != null && isShizukuTargetPath(originalPath)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para restaurar en Android/data u obb" }
          val parentPath = File(originalPath).parentFile?.absolutePath ?: androidDataDirPath
          shizuku.mkdirs(parentPath).getOrThrow()
          val destPath =
            if (shizuku.exists(originalPath)) generateUniqueShizukuPath(parentPath, trashFile.name)
            else originalPath
          shizuku.copyLocalToShizuku(trashFile, destPath).getOrThrow()
          if (trashFile.isDirectory) trashFile.deleteRecursively() else trashFile.delete()
          prefs.removeTrashOriginal(trashFile.name)
          restored++
          continue
        }
        val targetFile =
          if (originalPath != null) {
            val orig = File(originalPath)
            orig.parentFile?.mkdirs()
            if (orig.exists()) generateUniqueFile(orig.parentFile ?: rootDir, orig.name) else orig
          } else {
            generateUniqueFile(rootDir, trashFile.name)
          }
        val ok = trashFile.renameTo(targetFile)
        if (!ok) {
          copyRecursivelyCompat(trashFile, targetFile)
          if (trashFile.isDirectory) trashFile.deleteRecursively() else trashFile.delete()
        }
        prefs.removeTrashOriginal(trashFile.name)
        restored++
      }
      restored
    }
  }

  suspend fun deletePermanently(items: List<FileItem>): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      var deleted = 0
      for (item in items) {
        if (item.isSafUri) continue
        if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para eliminar de Android/data u obb" }
          if (!shizuku.exists(item.path)) continue
          shizuku.deleteRecursively(item.path).getOrThrow()
          deleted++
          continue
        }
        val file = File(item.path)
        if (!file.exists()) continue
        val ok = if (file.isDirectory) file.deleteRecursively() else file.delete()
        if (ok) {
          prefs.removeTrashOriginal(file.name)
          deleted++
        }
      }
      deleted
    }
  }

  suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val files = trashDir.listFiles() ?: emptyArray()
      var count = 0
      files.forEach {
        if (if (it.isDirectory) it.deleteRecursively() else it.delete()) count++
      }
      prefs.clearTrashOriginals()
      count
    }
  }

  suspend fun undoAction(action: UndoAction): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      for ((currentPath, originalPath) in action.movedPairs) {
        val curIsShizuku = isShizukuTargetPath(currentPath)
        val origIsShizuku = isShizukuTargetPath(originalPath)
        when {
          curIsShizuku && origIsShizuku -> {
            if (shizuku.exists(currentPath) && !shizuku.exists(originalPath)) {
              shizuku.renameOrMove(currentPath, originalPath).getOrThrow()
              prefs.updateFavoritePath(currentPath, originalPath)
            }
          }
          curIsShizuku && !origIsShizuku -> {
            val orig = File(originalPath)
            if (shizuku.exists(currentPath) && !orig.exists()) {
              orig.parentFile?.mkdirs()
              shizuku.copyShizukuToLocal(currentPath, orig).getOrThrow()
              shizuku.deleteRecursively(currentPath).getOrThrow()
              prefs.updateFavoritePath(currentPath, originalPath)
            }
          }
          !curIsShizuku && origIsShizuku -> {
            val current = File(currentPath)
            if (current.exists() && !shizuku.exists(originalPath)) {
              shizuku.copyLocalToShizuku(current, originalPath).getOrThrow()
              if (current.isDirectory) current.deleteRecursively() else current.delete()
              prefs.updateFavoritePath(currentPath, originalPath)
            }
          }
          else -> {
            val current = File(currentPath)
            val orig = File(originalPath)
            if (current.exists() && !orig.exists()) {
              orig.parentFile?.mkdirs()
              if (!current.renameTo(orig)) {
                copyRecursivelyCompat(current, orig)
                if (current.isDirectory) current.deleteRecursively() else current.delete()
              }
              prefs.updateFavoritePath(currentPath, originalPath)
            }
          }
        }
      }
      for (copyPath in action.createdCopies) {
        if (isShizukuTargetPath(copyPath)) {
          if (shizuku.exists(copyPath)) shizuku.deleteRecursively(copyPath)
        } else {
          val f = File(copyPath)
          if (f.exists()) {
            if (f.isDirectory) f.deleteRecursively() else f.delete()
          }
        }
      }
      if (action.trashedNames.isNotEmpty()) {
        val originals = prefs.getTrashOriginalsMap()
        for (name in action.trashedNames) {
          val trashFile = File(trashDir, name)
          val origPath = originals[name]
          if (trashFile.exists() && origPath != null) {
            if (isShizukuTargetPath(origPath)) {
              shizuku.copyLocalToShizuku(trashFile, origPath).getOrThrow()
              if (trashFile.isDirectory) trashFile.deleteRecursively() else trashFile.delete()
              prefs.removeTrashOriginal(name)
            } else {
              val orig = File(origPath)
              orig.parentFile?.mkdirs()
              if (!trashFile.renameTo(orig)) {
                copyRecursivelyCompat(trashFile, orig)
                if (trashFile.isDirectory) trashFile.deleteRecursively() else trashFile.delete()
              }
              prefs.removeTrashOriginal(name)
            }
          }
        }
      }
    }
  }

  suspend fun compressToZip(items: List<FileItem>, targetDirPath: String, zipName: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = zipName.trim().removeSuffix(".zip").ifEmpty { "Archivo" } + ".zip"
        val dstIsShizuku = isShizukuTargetPath(targetDirPath)
        val anyShizuku = dstIsShizuku || items.any { it.isShizukuPath || isShizukuTargetPath(it.path) }
        if (anyShizuku) require(shizuku.state.value.isReady) { "Conecta Shizuku para comprimir archivos de Android/data u obb" }

        shizukuCacheDir.mkdirs()
        val tempZip = File(shizukuCacheDir, "zip_${System.currentTimeMillis()}_$cleanName")
        val stagedDirs = mutableListOf<File>()
        try {
          ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zos ->
            for (item in items) {
              if (item.isSafUri) continue
              if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
                val stageTarget = File(shizukuCacheDir, "src_${System.currentTimeMillis()}_${item.name}")
                stagedDirs.add(stageTarget)
                shizuku.copyShizukuToLocal(item.path, stageTarget).getOrThrow()
                if (stageTarget.exists()) zipRecursive(stageTarget, stageTarget.name, zos)
              } else {
                val src = File(item.path)
                if (src.exists()) zipRecursive(src, src.name, zos)
              }
            }
          }

          if (dstIsShizuku) {
            val destPath = generateUniqueShizukuPath(targetDirPath, cleanName)
            shizuku.copyLocalToShizuku(tempZip, destPath).getOrThrow()
            File(destPath)
          } else {
            val outFile = generateUniqueFile(File(targetDirPath), cleanName)
            copyRecursivelyCompat(tempZip, outFile)
            outFile
          }
        } finally {
          tempZip.delete()
          stagedDirs.forEach { if (it.isDirectory) it.deleteRecursively() else it.delete() }
        }
      }
    }

  suspend fun extractZip(zipItem: FileItem, targetDirPath: String): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dstIsShizuku = isShizukuTargetPath(targetDirPath)
        val srcRemotePath = zipItem.shizukuOriginalPath ?: zipItem.path
        val srcIsShizuku = zipItem.isShizukuPath || isShizukuTargetPath(srcRemotePath)
        if (dstIsShizuku || srcIsShizuku) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para extraer en Android/data u obb" }
        }

        shizukuCacheDir.mkdirs()
        var tempZip: File? = null
        val localZipFile =
          if (srcIsShizuku && !File(zipItem.path).canRead()) {
            val staged = File(shizukuCacheDir, "unzip_${System.currentTimeMillis()}_${zipItem.name}")
            shizuku.copyShizukuToLocal(srcRemotePath, staged).getOrThrow()
            tempZip = staged
            staged
          } else {
            File(zipItem.path)
          }

        val folderName = localZipFile.nameWithoutExtension.ifEmpty { "Extraido" }
        val extractRoot =
          if (dstIsShizuku) File(shizukuCacheDir, "extract_${System.currentTimeMillis()}_$folderName")
          else generateUniqueFile(File(targetDirPath), folderName)
        extractRoot.mkdirs()
        val canonicalRoot = extractRoot.canonicalPath

        try {
          ZipInputStream(BufferedInputStream(FileInputStream(localZipFile))).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
              val outFile = File(extractRoot, entry.name)
              val canonicalOut = outFile.canonicalPath
              require(canonicalOut.startsWith("$canonicalRoot${File.separator}") || canonicalOut == canonicalRoot) {
                "Entrada ZIP no segura: ${entry.name}"
              }
              if (entry.isDirectory) {
                outFile.mkdirs()
              } else {
                outFile.parentFile?.mkdirs()
                BufferedOutputStream(FileOutputStream(outFile)).use { bos -> zis.copyTo(bos) }
              }
              zis.closeEntry()
              entry = zis.nextEntry
            }
          }
          if (dstIsShizuku) {
            val remoteDest = generateUniqueShizukuPath(targetDirPath, folderName)
            shizuku.copyLocalToShizuku(extractRoot, remoteDest).getOrThrow()
            File(remoteDest)
          } else {
            extractRoot
          }
        } finally {
          tempZip?.delete()
          if (dstIsShizuku) extractRoot.deleteRecursively()
        }
      }
    }

  suspend fun importUris(uris: List<Uri>, targetDirPath: String): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dstIsShizuku = isShizukuTargetPath(targetDirPath)
        if (dstIsShizuku) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para importar en Android/data u obb" }
        } else {
          File(targetDirPath).mkdirs()
        }
        shizukuCacheDir.mkdirs()
        var count = 0
        for (uri in uris) {
          val displayName = resolveDisplayName(uri) ?: "Importado_${System.currentTimeMillis()}"
          if (dstIsShizuku) {
            val tmp = File(shizukuCacheDir, "imp_${System.currentTimeMillis()}_$displayName")
            try {
              context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
              }
              val remoteDest = generateUniqueShizukuPath(targetDirPath, displayName)
              shizuku.copyLocalToShizuku(tmp, remoteDest).getOrThrow()
              count++
            } finally {
              tmp.delete()
            }
          } else {
            val destFile = generateUniqueFile(File(targetDirPath), displayName)
            context.contentResolver.openInputStream(uri)?.use { input ->
              FileOutputStream(destFile).use { output -> input.copyTo(output) }
              count++
            }
          }
        }
        count
      }
    }

  suspend fun stageItemForPreview(item: FileItem): Result<FileItem> = withContext(Dispatchers.IO) {
    val remotePath = item.shizukuOriginalPath ?: item.path
    if (!item.isShizukuPath && !isShizukuTargetPath(remotePath)) {
      return@withContext Result.success(item)
    }
    runCatching {
      require(shizuku.state.value.isReady) { "Conecta Shizuku para abrir archivos de Android/data u obb" }
      shizukuCacheDir.mkdirs()
      val staged = File(shizukuCacheDir, "${remotePath.hashCode().toUInt()}_${item.name}")
      shizuku.copyShizukuToLocal(remotePath, staged).getOrThrow()
      item.copy(
        path = staged.absolutePath,
        shizukuOriginalPath = remotePath,
      )
    }
  }

  suspend fun getShareUriAsync(item: FileItem): Uri? = withContext(Dispatchers.IO) {
    if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
      val staged = stageItemForPreview(item).getOrNull() ?: return@withContext null
      return@withContext getShareUri(staged)
    }
    getShareUri(item)
  }

  fun getShareUri(item: FileItem): Uri? {
    if (item.isSafUri) return Uri.parse(item.path)
    val file = File(item.path)
    if (!file.exists()) return null
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  fun resolveDisplayName(uri: Uri): String? {
    var name: String? = null
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) name = cursor.getString(idx)
        }
      }
    }
    if (name == null) {
      name = uri.lastPathSegment?.substringAfterLast('/')
    }
    return name
  }

  fun resolveTreeDisplayName(treeUri: Uri): String {
    val docId = DocumentsContract.getTreeDocumentId(treeUri)
    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    return resolveDisplayName(docUri) ?: docId.substringAfterLast(':').ifEmpty { "Carpeta externa" }
  }

  private fun zipRecursive(file: File, entryName: String, zos: ZipOutputStream) {
    if (file.isDirectory) {
      val children = file.listFiles() ?: emptyArray()
      if (children.isEmpty()) {
        zos.putNextEntry(ZipEntry("$entryName/"))
        zos.closeEntry()
      } else {
        for (child in children) {
          zipRecursive(child, "$entryName/${child.name}", zos)
        }
      }
    } else {
      zos.putNextEntry(ZipEntry(entryName))
      BufferedInputStream(FileInputStream(file)).use { bis -> bis.copyTo(zos) }
      zos.closeEntry()
    }
  }

  private fun copyRecursivelyCompat(src: File, dst: File) {
    if (src.isDirectory) {
      dst.mkdirs()
      src.listFiles()?.forEach { child ->
        copyRecursivelyCompat(child, File(dst, child.name))
      }
    } else {
      dst.parentFile?.mkdirs()
      src.inputStream().use { input ->
        dst.outputStream().use { output -> input.copyTo(output) }
      }
    }
  }

  private fun generateUniqueFile(dir: File, originalName: String): File {
    var candidate = File(dir, originalName)
    if (!candidate.exists()) return candidate

    val dotIdx = originalName.lastIndexOf('.')
    val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
    val ext = if (dotIdx > 0) originalName.substring(dotIdx) else ""
    var counter = 1
    while (candidate.exists()) {
      candidate = File(dir, "$base ($counter)$ext")
      counter++
    }
    return candidate
  }

  private suspend fun generateUniqueShizukuPath(dirPath: String, originalName: String): String {
    val cleanDir = dirPath.trimEnd('/')
    var candidate = "$cleanDir/$originalName"
    if (!shizuku.exists(candidate)) return candidate

    val dotIdx = originalName.lastIndexOf('.')
    val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
    val ext = if (dotIdx > 0) originalName.substring(dotIdx) else ""
    var counter = 1
    while (shizuku.exists(candidate)) {
      candidate = "$cleanDir/$base ($counter)$ext"
      counter++
    }
    return candidate
  }

  private fun collectAllFiles(
    dir: File,
    includeHidden: Boolean,
    maxItems: Int = 8000,
  ): List<File> {
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    val result = mutableListOf<File>()
    val stack = ArrayDeque<File>()
    stack.add(dir)
    while (stack.isNotEmpty() && result.size < maxItems) {
      val current = stack.removeFirst()
      val pathNorm = current.absolutePath
      if (pathNorm.endsWith("/Android/data") || pathNorm.endsWith("/Android/obb")) continue
      val children = current.listFiles() ?: continue
      for (child in children) {
        if (!includeHidden && child.name.startsWith(".")) continue
        result.add(child)
        if (result.size >= maxItems) break
        if (child.isDirectory) stack.add(child)
      }
    }
    return result
  }

  suspend fun searchAllFiles(
    query: String,
    filterType: FileType?,
    favorites: Set<String>,
    showHidden: Boolean,
  ): List<FileItem> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    collectAllFiles(rootDir, showHidden)
      .asSequence()
      .map { it.toFileItem(favorites) }
      .filter { item ->
        val matchesType = filterType == null || item.fileType == filterType
        val matchesQuery = clean.isEmpty() || item.name.contains(clean, ignoreCase = true)
        matchesType && matchesQuery
      }
      .take(150)
      .toList()
  }

  suspend fun computeFileHashes(item: FileItem): Result<FileHashes> = withContext(Dispatchers.IO) {
    runCatching {
      val effective = stageItemForPreview(item).getOrThrow()
      val md5 = MessageDigest.getInstance("MD5")
      val sha1 = MessageDigest.getInstance("SHA-1")
      val sha256 = MessageDigest.getInstance("SHA-256")
      val buffer = ByteArray(8192)
      val input =
        if (effective.isSafUri) context.contentResolver.openInputStream(Uri.parse(effective.path))
        else FileInputStream(File(effective.path))
      input?.use { stream ->
        var read = stream.read(buffer)
        while (read > 0) {
          md5.update(buffer, 0, read)
          sha1.update(buffer, 0, read)
          sha256.update(buffer, 0, read)
          read = stream.read(buffer)
        }
      } ?: error("No se pudo leer el archivo")

      FileHashes(
        md5 = md5.digest().toHexString(),
        sha1 = sha1.digest().toHexString(),
        sha256 = sha256.digest().toHexString(),
      )
    }
  }

  suspend fun findDuplicates(
    favorites: Set<String>,
    showHidden: Boolean,
  ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
    val filesBySize =
      collectAllFiles(rootDir, showHidden)
        .filter { !it.isDirectory && it.length() > 0L }
        .groupBy { it.length() }
        .filter { it.value.size > 1 }

    val groups = mutableListOf<DuplicateGroup>()
    for ((size, candidates) in filesBySize) {
      val byHash = mutableMapOf<String, MutableList<FileItem>>()
      for (file in candidates) {
        val hash = sha256OfFile(file) ?: continue
        byHash.getOrPut(hash) { mutableListOf() }.add(file.toFileItem(favorites))
      }
      byHash.forEach { (hash, list) ->
        if (list.size > 1) {
          groups.add(DuplicateGroup(sha256 = hash, sizeBytes = size, items = list))
        }
      }
    }
    groups.sortedByDescending { it.sizeBytes * it.items.size }
  }

  suspend fun batchRename(
    items: List<FileItem>,
    findText: String,
    replaceText: String,
    prefix: String,
    useCounter: Boolean,
    startNumber: Int,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      var renamedCount = 0
      items.forEachIndexed { idx, item ->
        if (item.isSafUri) return@forEachIndexed
        val newName = computeBatchNewName(
          originalName = item.name,
          isDirectory = item.isDirectory,
          findText = findText,
          replaceText = replaceText,
          prefix = prefix,
          useCounter = useCounter,
          number = startNumber + idx,
        )
        if (newName.isEmpty() || newName == item.name) return@forEachIndexed
        if (item.isShizukuPath || isShizukuTargetPath(item.path)) {
          val parent = File(item.path).parentFile?.absolutePath ?: item.parentPath
          val dstPath = "${parent.trimEnd('/')}/$newName"
          if (!shizuku.exists(dstPath) && shizuku.renameOrMove(item.path, dstPath).isSuccess) {
            prefs.updateFavoritePath(item.path, dstPath)
            renamedCount++
          }
          return@forEachIndexed
        }
        val src = File(item.path)
        if (!src.exists()) return@forEachIndexed
        val dst = File(src.parentFile, newName)
        if (!dst.exists() && src.renameTo(dst)) {
          prefs.updateFavoritePath(src.absolutePath, dst.absolutePath)
          renamedCount++
        }
      }
      renamedCount
    }
  }

  fun computeBatchNewName(
    originalName: String,
    isDirectory: Boolean,
    findText: String,
    replaceText: String,
    prefix: String,
    useCounter: Boolean,
    number: Int,
  ): String {
    val dotIdx = if (!isDirectory) originalName.lastIndexOf('.') else -1
    var base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
    val ext = if (dotIdx > 0) originalName.substring(dotIdx) else ""
    if (findText.isNotEmpty()) {
      base = base.replace(findText, replaceText)
    }
    if (prefix.isNotEmpty()) {
      base = "$prefix$base"
    }
    if (useCounter) {
      base = "${base}_$number"
    }
    return base.trim().replace("/", "_") + ext
  }

  suspend fun inspectZipEntries(item: FileItem): Result<List<ArchiveEntryInfo>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val effective = stageItemForPreview(item).getOrThrow()
        val entries = mutableListOf<ArchiveEntryInfo>()
        if (effective.isSafUri) {
          context.contentResolver.openInputStream(Uri.parse(effective.path))?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
              var e = zis.nextEntry
              while (e != null && entries.size < 500) {
                entries.add(
                  ArchiveEntryInfo(
                    name = e.name,
                    isDirectory = e.isDirectory,
                    sizeBytes = e.size.coerceAtLeast(0L),
                    compressedBytes = e.compressedSize.coerceAtLeast(0L),
                  )
                )
                zis.closeEntry()
                e = zis.nextEntry
              }
            }
          }
        } else {
          ZipFile(File(effective.path)).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements() && entries.size < 500) {
              val e = enumEntries.nextElement()
              entries.add(
                ArchiveEntryInfo(
                  name = e.name,
                  isDirectory = e.isDirectory,
                  sizeBytes = e.size.coerceAtLeast(0L),
                  compressedBytes = e.compressedSize.coerceAtLeast(0L),
                )
              )
            }
          }
        }
        entries.sortedWith(compareBy<ArchiveEntryInfo> { !it.isDirectory }.thenBy { it.name })
      }
    }

  suspend fun inspectApk(item: FileItem): ApkSummary? = withContext(Dispatchers.IO) {
    if (item.isSafUri) return@withContext null
    runCatching {
      val effective = stageItemForPreview(item).getOrNull() ?: return@withContext null
      val pm = context.packageManager
      val info = ApkAndAppIconHelper.getArchivePackageInfo(
        pm = pm,
        apkPath = effective.path,
        includePermissions = true,
      ) ?: return@runCatching null

      val appInfo = info.applicationInfo
      appInfo?.let {
        it.sourceDir = effective.path
        it.publicSourceDir = effective.path
      }
      val appName = runCatching { appInfo?.loadLabel(pm)?.toString() }.getOrNull().orEmpty()
      val versionCode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

      ApkSummary(
        packageName = info.packageName ?: "Desconocido",
        versionName = info.versionName ?: "—",
        versionCode = versionCode,
        minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo?.minSdkVersion ?: 0 else 0,
        targetSdk = appInfo?.targetSdkVersion ?: 0,
        appName = appName,
        permissions = info.requestedPermissions?.toList().orEmpty(),
      )
    }.getOrNull()
  }

  suspend fun listInstalledApps(includeSystem: Boolean = false): List<InstalledAppInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        val pm = context.packageManager
        val packages =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
          } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
          }
        packages.mapNotNull { pkg ->
          val appInfo = pkg.applicationInfo ?: return@mapNotNull null
          val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
          if (!includeSystem && isSystem) return@mapNotNull null
          val apkPath = appInfo.publicSourceDir ?: appInfo.sourceDir ?: return@mapNotNull null
          val apkFile = File(apkPath)
          val label =
            runCatching { appInfo.loadLabel(pm)?.toString() }
              .getOrNull()
              ?.takeIf { it.isNotBlank() }
              ?: pkg.packageName
          val verCode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkg.longVersionCode
            else @Suppress("DEPRECATION") pkg.versionCode.toLong()
          InstalledAppInfo(
            packageName = pkg.packageName,
            appName = label,
            versionName = pkg.versionName ?: "—",
            versionCode = verCode,
            apkPath = apkPath,
            apkSizeBytes = if (apkFile.exists()) apkFile.length() else 0L,
            lastUpdateTime = pkg.lastUpdateTime,
            isSystemApp = isSystem,
          )
        }.sortedBy { it.appName.lowercase() }
      }.getOrDefault(emptyList())
    }

  suspend fun exportInstalledAppApk(
    app: InstalledAppInfo,
    destDirPath: String = downloadsDir.absolutePath,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val src = File(app.apkPath)
      require(src.exists() && src.canRead()) { "No se pudo leer el APK base de ${app.appName}" }
      val safeAppName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').ifBlank { app.packageName }
      val fileName = "${safeAppName}_v${app.versionName}.apk"
      if (isShizukuTargetPath(destDirPath)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para exportar aquí" }
        val tmp = File(context.cacheDir, fileName)
        src.copyTo(tmp, overwrite = true)
        try {
          shizuku.copyLocalToShizuku(tmp, "${destDirPath.trimEnd('/')}/$fileName").getOrThrow()
        } finally {
          tmp.delete()
        }
        File(destDirPath, fileName)
      } else {
        val dir = File(destDirPath).apply { mkdirs() }
        var out = File(dir, fileName)
        var idx = 1
        while (out.exists()) {
          out = File(dir, "${safeAppName}_v${app.versionName}_$idx.apk")
          idx++
        }
        FileInputStream(src).use { input ->
          FileOutputStream(out, false).use { output ->
            input.copyTo(output)
          }
        }
        out
      }
    }
  }

  suspend fun extractOfficeTextPreview(item: FileItem): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val effective = stageItemForPreview(item).getOrThrow()
      val targetEntries = setOf("word/document.xml", "content.xml", "ppt/slides/slide1.xml")
      val textBuilder = StringBuilder()
      val input =
        if (effective.isSafUri) context.contentResolver.openInputStream(Uri.parse(effective.path))
        else FileInputStream(File(effective.path))
      input?.use { raw ->
        ZipInputStream(BufferedInputStream(raw)).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            if (entry.name in targetEntries || (effective.extension == "epub" && entry.name.endsWith(".xhtml"))) {
              val parser = XmlPullParserFactory.newInstance().newPullParser()
              parser.setInput(zis, "UTF-8")
              var event = parser.eventType
              while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.TEXT) {
                  val txt = parser.text?.trim()
                  if (!txt.isNullOrEmpty()) {
                    textBuilder.append(txt).append(' ')
                  }
                } else if (event == XmlPullParser.END_TAG && parser.name in setOf("p", "br", "div", "h1", "h2")) {
                  textBuilder.append('\n')
                }
                event = parser.next()
              }
              if (textBuilder.length > 20000) break
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      } ?: error("No se pudo abrir el documento")

      val output = textBuilder.toString().trim()
      if (output.isEmpty()) "(Documento sin texto extraíble; usa 'Abrir con...' para visualizar el formato completo)"
      else output
    }
  }

  suspend fun readHexPreview(item: FileItem, maxBytes: Int = 4096): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val remotePath = item.shizukuOriginalPath ?: item.path
        val buffer: ByteArray
        val read: Int
        if (item.isShizukuPath || isShizukuTargetPath(remotePath)) {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para inspeccionar este archivo" }
          buffer = shizuku.readBytesFromShizuku(remotePath, maxBytes).getOrThrow()
          read = buffer.size
        } else {
          val input =
            if (item.isSafUri) context.contentResolver.openInputStream(Uri.parse(item.path))
            else FileInputStream(File(item.path))
          buffer = ByteArray(maxBytes)
          read = input?.use { it.read(buffer) } ?: -1
        }
        if (read <= 0) return@runCatching "(Archivo vacío — 0 bytes)"

        val sb = StringBuilder()
        var offset = 0
        while (offset < read) {
          sb.append(String.format("%04X  ", offset))
          val ascii = StringBuilder()
          for (i in 0 until 16) {
            if (offset + i < read) {
              val b = buffer[offset + i].toInt() and 0xFF
              sb.append(String.format("%02X ", b))
              ascii.append(if (b in 32..126) b.toChar() else '.')
            } else {
              sb.append("   ")
            }
            if (i == 7) sb.append(' ')
          }
          sb.append(" |").append(ascii).append("|\n")
          offset += 16
        }
        if (item.sizeBytes > maxBytes) {
          sb.append("\n... Mostrando primeros $maxBytes de ${item.sizeBytes} bytes ...")
        }
        sb.toString()
      }
    }

  suspend fun getImageDimensions(item: FileItem): Pair<Int, Int>? = withContext(Dispatchers.IO) {
    runCatching {
      val effective = stageItemForPreview(item).getOrNull() ?: return@withContext null
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      if (effective.isSafUri) {
        context.contentResolver.openInputStream(Uri.parse(effective.path))?.use {
          BitmapFactory.decodeStream(it, null, opts)
        }
      } else {
        BitmapFactory.decodeFile(effective.path, opts)
      }
      if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    }.getOrNull()
  }

  suspend fun readUriText(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
        it.readText()
      } ?: error("No se pudo leer el archivo seleccionado")
    }
  }

  suspend fun loadLyricsForAudio(item: FileItem): LrcLoadResult = withContext(Dispatchers.IO) {
    val baseName = item.name.substringBeforeLast('.').ifBlank { item.name }
    val targetFileName = "$baseName.lrc"
    val remotePath = item.shizukuOriginalPath ?: item.path

    if (item.isShizukuPath || isShizukuTargetPath(remotePath)) {
      if (!shizuku.state.value.isReady) {
        return@withContext LrcLoadResult(null, null, null, emptyList())
      }
      val parentDir = File(remotePath).parentFile?.absolutePath ?: item.parentPath
      val siblings = shizuku.listDirectory(parentDir, emptySet(), false).getOrDefault(emptyList())
      val nearby = siblings.filter { !it.isDirectory && it.extension.equals("lrc", ignoreCase = true) }
      val matched = nearby.firstOrNull { it.name.equals(targetFileName, ignoreCase = true) }
      val raw = matched?.let { lrc ->
        shizuku.readBytesFromShizuku(lrc.path, 512 * 1024).getOrNull()?.toString(Charsets.UTF_8)
      }
      return@withContext LrcLoadResult(
        rawText = raw,
        sourceLabel = matched?.name,
        resolvedPath = matched?.path,
        nearbyLrcFiles = nearby,
      )
    }

    if (item.isSafUri) {
      val nearby = if (item.safTreeUri != null) {
        val treeUri = Uri.parse(item.safTreeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val guessedParent = item.safDocumentId
          ?.takeIf { it.contains('/') && it != rootDocId }
          ?.substringBeforeLast('/')
          ?: rootDocId
        runCatching { listSafDirectory(item.safTreeUri, guessedParent, emptySet()) }
          .getOrDefault(emptyList())
          .filter { !it.isDirectory && it.extension.equals("lrc", ignoreCase = true) }
      } else {
        emptyList()
      }
      val matched = nearby.firstOrNull { it.name.equals(targetFileName, ignoreCase = true) }
      if (matched != null) {
        val raw = readTextContent(matched).getOrNull()
        if (raw != null) {
          return@withContext LrcLoadResult(raw, matched.name, matched.path, nearby)
        }
      }
      val fallbackFile = findLocalLrcCaseInsensitive(File(documentsDir, "Lyrics"), targetFileName)
      val fallbackRaw = fallbackFile?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
      return@withContext LrcLoadResult(
        rawText = fallbackRaw,
        sourceLabel = fallbackFile?.name,
        resolvedPath = fallbackFile?.absolutePath,
        nearbyLrcFiles = nearby,
      )
    }

    val parentDir = File(item.path).parentFile
    val nearbyFiles = parentDir
      ?.listFiles()
      ?.filter { !it.isDirectory && it.extension.equals("lrc", ignoreCase = true) }
      ?.sortedBy { it.name.lowercase() }
      .orEmpty()
    val nearbyItems = nearbyFiles.map { it.toFileItem(emptySet()) }
    val matchedFile = findLocalLrcCaseInsensitive(parentDir, targetFileName)
      ?: findLocalLrcCaseInsensitive(File(documentsDir, "Lyrics"), targetFileName)
    val raw = matchedFile?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
    LrcLoadResult(
      rawText = raw,
      sourceLabel = matchedFile?.name,
      resolvedPath = matchedFile?.absolutePath,
      nearbyLrcFiles = nearbyItems,
    )
  }

  suspend fun saveLyricsForAudio(item: FileItem, lrcContent: String): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val baseName = item.name.substringBeforeLast('.').ifBlank { item.name }
      val targetFileName = "$baseName.lrc"
      val remotePath = item.shizukuOriginalPath ?: item.path

      if (item.isShizukuPath || isShizukuTargetPath(remotePath)) {
        require(shizuku.state.value.isReady) { "Conecta Shizuku para guardar el archivo .lrc" }
        val parentDir = File(remotePath).parentFile?.absolutePath ?: item.parentPath
        val destPath = "${parentDir.trimEnd('/')}/$targetFileName"
        shizuku.writeBytesToShizuku(destPath, lrcContent.toByteArray(Charsets.UTF_8)).getOrThrow()
        return@runCatching targetFileName
      }

      if (item.isSafUri) {
        if (item.safTreeUri != null) {
          val treeUri = Uri.parse(item.safTreeUri)
          val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
          val parentDocId = item.safDocumentId
            ?.takeIf { it.contains('/') && it != rootDocId }
            ?.substringBeforeLast('/')
            ?: rootDocId
          val existing = runCatching { listSafDirectory(item.safTreeUri, parentDocId, emptySet()) }
            .getOrDefault(emptyList())
            .firstOrNull { !it.isDirectory && it.name.equals(targetFileName, ignoreCase = true) }
          val savedViaSaf = runCatching {
            val targetDocUri = if (existing != null) {
              Uri.parse(existing.path)
            } else {
              val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
              DocumentsContract.createDocument(context.contentResolver, parentUri, "text/plain", targetFileName)
            }
            if (targetDocUri != null) {
              context.contentResolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                out.write(lrcContent.toByteArray(Charsets.UTF_8))
              } ?: error("No se pudo escribir en SAF")
              true
            } else {
              false
            }
          }.getOrDefault(false)
          if (savedViaSaf) {
            return@runCatching targetFileName
          }
        }
        val fallbackDir = File(documentsDir, "Lyrics").apply { mkdirs() }
        val target = findLocalLrcCaseInsensitive(fallbackDir, targetFileName) ?: File(fallbackDir, targetFileName)
        target.writeText(lrcContent, Charsets.UTF_8)
        return@runCatching "Documentos/Lyrics/${target.name}"
      }

      val parentDir = File(item.path).parentFile ?: musicDir
      if (!parentDir.exists()) parentDir.mkdirs()
      val target = findLocalLrcCaseInsensitive(parentDir, targetFileName) ?: File(parentDir, targetFileName)
      target.writeText(lrcContent, Charsets.UTF_8)
      target.name
    }
  }

  suspend fun saveCoverArtForAudio(item: FileItem, imageBytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val targetFileName = "cover.jpg"
      val remotePath = item.shizukuOriginalPath ?: item.path

      val savedLabel = when {
        item.isShizukuPath || isShizukuTargetPath(remotePath) -> {
          require(shizuku.state.value.isReady) { "Conecta Shizuku para guardar cover.jpg" }
          val parentDir = File(remotePath).parentFile?.absolutePath ?: item.parentPath
          val destPath = "${parentDir.trimEnd('/')}/$targetFileName"
          shizuku.writeBytesToShizuku(destPath, imageBytes).getOrThrow()
          targetFileName
        }
        item.isSafUri -> {
          var writtenLabel: String? = null
          if (item.safTreeUri != null) {
            val treeUri = Uri.parse(item.safTreeUri)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocId = item.safDocumentId
              ?.takeIf { it.contains('/') && it != rootDocId }
              ?.substringBeforeLast('/')
              ?: rootDocId
            val existing = runCatching { listSafDirectory(item.safTreeUri, parentDocId, emptySet()) }
              .getOrDefault(emptyList())
              .firstOrNull { !it.isDirectory && it.name.equals(targetFileName, ignoreCase = true) }
            val ok = runCatching {
              val targetDocUri = if (existing != null) {
                Uri.parse(existing.path)
              } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                DocumentsContract.createDocument(context.contentResolver, parentUri, "image/jpeg", targetFileName)
              }
              if (targetDocUri != null) {
                context.contentResolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                  out.write(imageBytes)
                } ?: error("No se pudo escribir cover.jpg en SAF")
                true
              } else false
            }.getOrDefault(false)
            if (ok) writtenLabel = targetFileName
          }
          if (writtenLabel != null) {
            writtenLabel
          } else {
            val fallbackDir = File(imagesDir, "Covers").apply { mkdirs() }
            val baseName = item.name.substringBeforeLast('.').ifBlank { item.name }
            val safeFile = File(fallbackDir, "${baseName}_cover.jpg")
            safeFile.writeBytes(imageBytes)
            "Imágenes/Covers/${safeFile.name}"
          }
        }
        else -> {
          val parentDir = File(item.path).parentFile ?: musicDir
          if (!parentDir.exists()) parentDir.mkdirs()
          val target = File(parentDir, targetFileName)
          target.writeBytes(imageBytes)
          target.name
        }
      }

      BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)?.let { bmp ->
        AudioMetadataHelper.overrideCachedThumbnail(item, bmp)
      }
      savedLabel
    }
  }

  private fun findLocalLrcCaseInsensitive(dir: File?, targetFileName: String): File? {
    if (dir == null || !dir.exists() || !dir.isDirectory) return null
    return dir.listFiles()?.firstOrNull { !it.isDirectory && it.name.equals(targetFileName, ignoreCase = true) }
  }

  private fun sha256OfFile(file: File): String? = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(8192)
    FileInputStream(file).use { fis ->
      var r = fis.read(buf)
      while (r > 0) {
        digest.update(buf, 0, r)
        r = fis.read(buf)
      }
    }
    digest.digest().toHexString()
  }.getOrNull()

  private fun ByteArray.toHexString(): String =
    joinToString("") { "%02x".format(it) }

  private fun File.toFileItem(
    favorites: Set<String>,
    originalPathForTrash: String? = null,
  ): FileItem {
    val isDir = isDirectory
    val childrenCount = if (isDir) (listFiles()?.count { !it.name.startsWith(".") } ?: 0) else 0
    return FileItem(
      id = absolutePath,
      name = name,
      path = absolutePath,
      parentPath = parentFile?.absolutePath ?: "",
      isDirectory = isDir,
      sizeBytes = if (isDir) 0L else length(),
      lastModified = lastModified(),
      fileType = FileFormatters.detectFileType(name, isDir),
      childCount = childrenCount,
      isFavorite = absolutePath in favorites,
      isHidden = name.startsWith("."),
      originalPathForTrash = originalPathForTrash,
    )
  }
}
