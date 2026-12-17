package com.example.data

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FileCategory(val label: String) {
  MAIN_STORAGE("Almacenamiento"),
  DOWNLOADS("Descargas"),
  IMAGES("Imágenes"),
  AUDIO("Audio"),
  VIDEOS("Vídeos"),
  DOCUMENTS("Documentos"),
  ARCHIVES("Comprimidos"),
  APPS("Apps y APKs"),
  RECENT("Recientes"),
  FAVORITES("Favoritos"),
  TRASH("Papelera"),
  ANALYZER("Analizador"),
}

enum class FileType(val label: String) {
  FOLDER("Carpeta"),
  IMAGE("Imagen"),
  VIDEO("Vídeo"),
  AUDIO("Audio"),
  DOCUMENT("Documento"),
  SPREADSHEET("Hoja / Tabla"),
  PDF("PDF"),
  ARCHIVE("Comprimido"),
  APK("Paquete APK"),
  CODE("Código / Texto"),
  FONT("Fuente"),
  OTHER("Archivo"),
}

enum class SortField(val label: String) {
  NAME("Nombre"),
  DATE("Fecha"),
  SIZE("Tamaño"),
  TYPE("Tipo"),
}

enum class SortOrder {
  ASC,
  DESC,
}

enum class ViewMode {
  LIST,
  GRID,
}

enum class ThemeMode(val label: String) {
  SYSTEM("Sistema"),
  LIGHT("Claro"),
  DARK("Oscuro"),
}

enum class DragOperationMode(val label: String) {
  MOVE("Mover"),
  COPY("Copiar"),
}

enum class SplitOrientation {
  AUTO,
  VERTICAL,
  HORIZONTAL,
}

enum class ConflictStrategy {
  OVERWRITE,
  KEEP_BOTH,
  CANCEL,
}

data class FileItem(
  val id: String,
  val name: String,
  val path: String,
  val parentPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModified: Long,
  val fileType: FileType,
  val childCount: Int = 0,
  val isFavorite: Boolean = false,
  val isHidden: Boolean = false,
  val isSafUri: Boolean = false,
  val safTreeUri: String? = null,
  val safDocumentId: String? = null,
  val originalPathForTrash: String? = null,
  val isShizukuPath: Boolean = false,
  val shizukuOriginalPath: String? = null,
) {
  val extension: String
    get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
}

data class SafLinkedFolder(
  val treeUri: String,
  val displayName: String,
)

data class StorageStats(
  val totalBytes: Long = 0L,
  val usedBytes: Long = 0L,
  val freeBytes: Long = 0L,
  val appWorkspaceBytes: Long = 0L,
  val categoryBreakdown: Map<FileType, Long> = emptyMap(),
  val trashBytes: Long = 0L,
  val totalFilesCount: Int = 0,
) {
  val usedFraction: Float
    get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

data class ClipboardState(
  val items: List<FileItem>,
  val isCut: Boolean,
)

data class UndoAction(
  val description: String,
  val movedPairs: List<Pair<String, String>> = emptyList(), // (currentPath, originalPath)
  val createdCopies: List<String> = emptyList(),
  val trashedNames: List<String> = emptyList(),
)

data class DuplicateGroup(
  val sha256: String,
  val sizeBytes: Long,
  val items: List<FileItem>,
)

data class ArchiveEntryInfo(
  val name: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val compressedBytes: Long,
)

data class ApkSummary(
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val appName: String = "",
  val permissions: List<String> = emptyList(),
)

data class InstalledAppInfo(
  val packageName: String,
  val appName: String,
  val versionName: String,
  val versionCode: Long,
  val apkPath: String,
  val apkSizeBytes: Long,
  val lastUpdateTime: Long,
  val isSystemApp: Boolean,
)

data class FileHashes(
  val md5: String,
  val sha1: String,
  val sha256: String,
)

object FileFormatters {
  private val sizeUnits = arrayOf("B", "KB", "MB", "GB", "TB")
  private val decimalFormat = DecimalFormat("#,##0.#")
  private val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("es", "ES"))
  private val shortDateFormat = SimpleDateFormat("dd/MM/yy", Locale("es", "ES"))

  fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < sizeUnits.lastIndex) {
      value /= 1024.0
      unitIndex++
    }
    return "${decimalFormat.format(value)} ${sizeUnits[unitIndex]}"
  }

  fun formatDate(millis: Long): String {
    if (millis <= 0L) return "—"
    return dateFormat.format(Date(millis))
  }

  fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return "—"
    return shortDateFormat.format(Date(millis))
  }

  fun detectFileType(name: String, isDirectory: Boolean): FileType {
    if (isDirectory) return FileType.FOLDER
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
      "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "ico", "tiff", "tif", "dng", "svg" -> FileType.IMAGE
      "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "wmv", "m4v", "ts", "mpeg", "mpg" -> FileType.VIDEO
      "mp3", "wav", "ogg", "m4a", "flac", "aac", "opus", "wma", "amr", "mid", "midi" -> FileType.AUDIO
      "pdf" -> FileType.PDF
      "csv", "tsv", "xls", "xlsx", "ods" -> FileType.SPREADSHEET
      "doc", "docx", "odt", "rtf", "ppt", "pptx", "odp", "epub", "lrc" -> FileType.DOCUMENT
      "apk", "aab", "apks" -> FileType.APK
      "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "jar", "iso" -> FileType.ARCHIVE
      "ttf", "otf", "woff", "woff2" -> FileType.FONT
      "txt", "md", "markdown", "json", "xml", "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
      "c", "cpp", "cc", "h", "hpp", "cs", "go", "rs", "rb", "php", "swift", "dart",
      "sh", "bash", "zsh", "bat", "ps1", "gradle", "html", "htm", "css", "scss", "sass",
      "log", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties", "sql", "env", "gitignore", "pro" -> FileType.CODE
      else -> FileType.OTHER
    }
  }

  fun isTextReadableExtension(ext: String): Boolean =
    ext in setOf(
      "txt", "md", "markdown", "json", "xml", "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
      "c", "cpp", "cc", "h", "hpp", "cs", "go", "rs", "rb", "php", "swift", "dart",
      "sh", "bash", "zsh", "bat", "ps1", "gradle", "html", "htm", "css", "scss", "sass",
      "log", "yaml", "yml", "toml", "ini", "conf", "cfg", "properties", "sql", "env", "gitignore",
      "pro", "svg", "csv", "tsv", "rtf", "lrc",
    )

  fun guessMimeType(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      "bmp" -> "image/bmp"
      "heic", "heif" -> "image/heif"
      "avif" -> "image/avif"
      "svg" -> "image/svg+xml"
      "mp4", "m4v" -> "video/mp4"
      "mkv" -> "video/x-matroska"
      "webm" -> "video/webm"
      "avi" -> "video/x-msvideo"
      "mov" -> "video/quicktime"
      "3gp" -> "video/3gpp"
      "mp3" -> "audio/mpeg"
      "wav" -> "audio/wav"
      "ogg", "opus" -> "audio/ogg"
      "m4a", "aac" -> "audio/mp4"
      "flac" -> "audio/flac"
      "pdf" -> "application/pdf"
      "zip", "jar" -> "application/zip"
      "apk" -> "application/vnd.android.package-archive"
      "7z" -> "application/x-7z-compressed"
      "rar" -> "application/vnd.rar"
      "tar" -> "application/x-tar"
      "gz", "tgz" -> "application/gzip"
      "doc" -> "application/msword"
      "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      "xls" -> "application/vnd.ms-excel"
      "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      "ppt" -> "application/vnd.ms-powerpoint"
      "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
      "epub" -> "application/epub+zip"
      "ttf" -> "font/ttf"
      "otf" -> "font/otf"
      "txt", "log", "lrc", "ini", "conf", "cfg", "properties", "env", "kt", "java", "py", "c", "cpp", "sh" -> "text/plain"
      "md", "markdown" -> "text/markdown"
      "json" -> "application/json"
      "xml" -> "text/xml"
      "html", "htm" -> "text/html"
      "css" -> "text/css"
      "csv" -> "text/csv"
      "tsv" -> "text/tab-separated-values"
      else -> "*/*"
    }
  }
}
