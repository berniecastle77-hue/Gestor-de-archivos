package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioTrackMetadata(
  val title: String,
  val artist: String?,
  val album: String?,
  val durationMs: Long,
  val bitrateKbps: Int?,
  val year: String?,
  val genre: String?,
  val coverArt: Bitmap?,
)

object AudioMetadataHelper {
  private val thumbCache = LruCache<String, Bitmap>(140)
  private val noArtCache = LruCache<String, Boolean>(240)
  private val coverSidecarNames = listOf(
    "cover.jpg",
    "cover.jpeg",
    "cover.png",
    "folder.jpg",
    "folder.jpeg",
    "folder.png",
    "album.jpg",
    "album.png",
    "artwork.jpg",
  )

  private fun cacheKey(item: FileItem): String =
    "audio:${item.path}:${item.lastModified}:${item.sizeBytes}"

  fun getCachedThumbnail(item: FileItem): Bitmap? = thumbCache.get(cacheKey(item))

  fun hasKnownNoArt(item: FileItem): Boolean = noArtCache.get(cacheKey(item)) == true

  fun overrideCachedThumbnail(item: FileItem, bitmap: Bitmap) {
    val key = cacheKey(item)
    noArtCache.remove(key)
    thumbCache.put(key, bitmap)
  }

  suspend fun loadAudioThumbnail(
    context: Context,
    item: FileItem,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (item.isDirectory || item.fileType != FileType.AUDIO || item.isShizukuPath) {
      return@withContext null
    }
    val key = cacheKey(item)
    thumbCache.get(key)?.let { return@withContext it }
    if (noArtCache.get(key) == true) return@withContext null

    val artBytes = extractEmbeddedPictureBytes(context, item)
    val bmp =
      if (artBytes != null && artBytes.isNotEmpty()) {
        decodeSampledBitmap(artBytes, 192)
      } else {
        findSidecarCoverFile(item)?.let { decodeSampledFile(it, 192) }
      }

    if (bmp != null) {
      thumbCache.put(key, bmp)
    } else {
      noArtCache.put(key, true)
    }
    bmp
  }

  suspend fun loadFullAudioMetadata(
    context: Context,
    item: FileItem,
  ): AudioTrackMetadata = withContext(Dispatchers.IO) {
    val fallbackTitle = item.name.substringBeforeLast('.').ifBlank { item.name }
    val retriever = MediaMetadataRetriever()
    try {
      setDataSourceSafe(retriever, context, item)
      val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
        ?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackTitle
      val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        ?.trim()?.takeIf { it.isNotEmpty() }
        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
          ?.trim()?.takeIf { it.isNotEmpty() }
      val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
        ?.trim()?.takeIf { it.isNotEmpty() }
      val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        ?.toLongOrNull() ?: 0L
      val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
        ?.toIntOrNull()
      val bitrateKbps = bitrateBps?.takeIf { it > 0 }?.let { it / 1000 }
      val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
        ?.trim()?.takeIf { it.isNotEmpty() }
      val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
        ?.trim()?.takeIf { it.isNotEmpty() }

      val embedded = runCatching { retriever.embeddedPicture }.getOrNull()
      val coverArt =
        if (embedded != null && embedded.isNotEmpty()) {
          decodeSampledBitmap(embedded, 768)
        } else {
          findSidecarCoverFile(item)?.let { decodeSampledFile(it, 768) }
        }

      AudioTrackMetadata(
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        bitrateKbps = bitrateKbps,
        year = year,
        genre = genre,
        coverArt = coverArt,
      )
    } catch (_: Throwable) {
      AudioTrackMetadata(
        title = fallbackTitle,
        artist = null,
        album = null,
        durationMs = 0L,
        bitrateKbps = null,
        year = null,
        genre = null,
        coverArt = findSidecarCoverFile(item)?.let { decodeSampledFile(it, 768) },
      )
    } finally {
      runCatching { retriever.release() }
    }
  }

  fun extractAccentColor(bitmap: Bitmap): Int? = runCatching {
    val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    var bestColor: Int? = null
    var bestScore = -1f
    val hsv = FloatArray(3)
    for (y in 0 until scaled.height) {
      for (x in 0 until scaled.width) {
        val px = scaled.getPixel(x, y)
        if (Color.alpha(px) < 200) continue
        Color.colorToHSV(px, hsv)
        val sat = hsv[1]
        val value = hsv[2]
        if (value < 0.18f || value > 0.95f) continue
        val score = sat * 2f + (1f - kotlin.math.abs(value - 0.55f))
        if (score > bestScore) {
          bestScore = score
          bestColor = px
        }
      }
    }
    if (scaled !== bitmap) scaled.recycle()
    bestColor
  }.getOrNull()

  private fun extractEmbeddedPictureBytes(context: Context, item: FileItem): ByteArray? {
    val retriever = MediaMetadataRetriever()
    return try {
      setDataSourceSafe(retriever, context, item)
      retriever.embeddedPicture
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun setDataSourceSafe(
    retriever: MediaMetadataRetriever,
    context: Context,
    item: FileItem,
  ) {
    if (item.isSafUri) {
      retriever.setDataSource(context, Uri.parse(item.path))
    } else {
      val file = File(item.path)
      require(file.exists() && file.canRead()) { "Archivo inaccesible" }
      retriever.setDataSource(file.absolutePath)
    }
  }

  private fun findSidecarCoverFile(item: FileItem): File? {
    if (item.isSafUri || item.isShizukuPath) return null
    val parent = File(item.path).parentFile ?: return null
    if (!parent.exists() || !parent.isDirectory) return null
    val files = parent.listFiles() ?: return null
    return files.firstOrNull { f ->
      !f.isDirectory && f.name.lowercase() in coverSidecarNames
    }
  }

  private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }.getOrNull()

  private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    BitmapFactory.decodeFile(file.absolutePath, opts)
  }.getOrNull()

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var inSampleSize = 1
    while ((width / inSampleSize) > maxDim * 2 || (height / inSampleSize) > maxDim * 2) {
      inSampleSize *= 2
    }
    return inSampleSize
  }
}
