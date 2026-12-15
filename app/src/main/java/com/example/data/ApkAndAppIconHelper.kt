package com.example.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ApkPreviewBadgeInfo(
  val appName: String,
  val packageName: String,
  val versionName: String,
)

object ApkAndAppIconHelper {
  private val iconCache = LruCache<String, Bitmap>(160)
  private val apkMetaCache = LruCache<String, ApkPreviewBadgeInfo>(160)
  private val packageNameRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

  fun looksLikePackageName(name: String): Boolean {
    if (name.length < 5 || !name.contains('.')) return false
    return packageNameRegex.matches(name)
  }

  fun getCachedAppBitmap(packageName: String): Bitmap? = iconCache.get("app:$packageName")

  fun getCachedApkBitmap(item: FileItem): Bitmap? = iconCache.get(apkCacheKey(item))

  fun getCachedApkMeta(item: FileItem): ApkPreviewBadgeInfo? = apkMetaCache.get(apkCacheKey(item))

  private fun apkCacheKey(item: FileItem): String =
    "apk:${item.path}:${item.lastModified}:${item.sizeBytes}"

  suspend fun loadInstalledAppIconBitmap(
    context: Context,
    packageName: String,
  ): Bitmap? = withContext(Dispatchers.IO) {
    val cacheKey = "app:$packageName"
    iconCache.get(cacheKey)?.let { return@withContext it }
    runCatching {
      val pm = context.packageManager
      val appInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION")
          pm.getApplicationInfo(packageName, 0)
        }
      val drawable = appInfo.loadIcon(pm)
      val bmp = drawableToBitmap(drawable, 192)
      iconCache.put(cacheKey, bmp)
      bmp
    }.getOrNull()
  }

  suspend fun loadApkIconBitmap(
    context: Context,
    item: FileItem,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (item.isDirectory) return@withContext null
    val cacheKey = apkCacheKey(item)
    iconCache.get(cacheKey)?.let { return@withContext it }
    if (item.isShizukuPath) return@withContext null

    val ext = item.extension
    if (ext !in setOf("apk", "apks")) return@withContext null

    runCatching {
      val localApkFile = resolveApkFileForIcon(context, item) ?: return@runCatching null
      val pm = context.packageManager
      val pkgInfo = getArchivePackageInfo(pm, localApkFile.absolutePath, includePermissions = false)
        ?: return@runCatching null
      val appInfo = pkgInfo.applicationInfo ?: return@runCatching null
      appInfo.sourceDir = localApkFile.absolutePath
      appInfo.publicSourceDir = localApkFile.absolutePath

      val label = runCatching { appInfo.loadLabel(pm)?.toString() }.getOrNull().orEmpty()
      val version = pkgInfo.versionName ?: ""
      apkMetaCache.put(
        cacheKey,
        ApkPreviewBadgeInfo(
          appName = label.ifBlank { pkgInfo.packageName ?: item.name },
          packageName = pkgInfo.packageName ?: "",
          versionName = version,
        ),
      )

      val drawable = appInfo.loadIcon(pm)
      val bmp = drawableToBitmap(drawable, 192)
      iconCache.put(cacheKey, bmp)
      bmp
    }.getOrNull()
  }

  fun getArchivePackageInfo(
    pm: PackageManager,
    apkPath: String,
    includePermissions: Boolean,
  ): PackageInfo? {
    val flagsInt = if (includePermissions) PackageManager.GET_PERMISSIONS else 0
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flagsInt.toLong()))
    } else {
      @Suppress("DEPRECATION")
      pm.getPackageArchiveInfo(apkPath, flagsInt)
    }
  }

  private fun resolveApkFileForIcon(context: Context, item: FileItem): File? {
    val ext = item.extension
    if (!item.isSafUri && ext == "apk") {
      val f = File(item.path)
      return if (f.exists() && f.isFile) f else null
    }
    if (item.sizeBytes > 150L * 1024L * 1024L) return null

    val cacheDir = File(context.cacheDir, "apk_icon_cache").apply { mkdirs() }
    val safeName = "${item.path.hashCode()}_${item.sizeBytes}_${item.lastModified}.apk"
    val cachedFile = File(cacheDir, safeName)
    if (cachedFile.exists() && cachedFile.length() > 0L) return cachedFile

    val input =
      if (item.isSafUri) context.contentResolver.openInputStream(Uri.parse(item.path))
      else File(item.path).takeIf { it.exists() }?.inputStream()

    if (input == null) return null

    return input.use { raw ->
      if (ext == "apks") {
        ZipInputStream(BufferedInputStream(raw)).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
              if (entry.name.equals("base.apk", ignoreCase = true) || !cachedFile.exists()) {
                FileOutputStream(cachedFile, false).use { out -> zis.copyTo(out) }
                if (entry.name.equals("base.apk", ignoreCase = true)) break
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      } else {
        FileOutputStream(cachedFile, false).use { out -> raw.copyTo(out) }
      }
      cachedFile.takeIf { it.exists() && it.length() > 0L }
    }
  }

  fun drawableToBitmap(drawable: Drawable, maxSizePx: Int = 192): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      val src = drawable.bitmap
      if (src.width <= maxSizePx && src.height <= maxSizePx) {
        return src
      }
      val scale = minOf(maxSizePx.toFloat() / src.width, maxSizePx.toFloat() / src.height)
      val w = (src.width * scale).toInt().coerceAtLeast(1)
      val h = (src.height * scale).toInt().coerceAtLeast(1)
      return Bitmap.createScaledBitmap(src, w, h, true)
    }

    val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxSizePx
    val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxSizePx
    val w = intrinsicW.coerceIn(48, maxSizePx)
    val h = intrinsicH.coerceIn(48, maxSizePx)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }
}
