package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ApkAndAppIconHelper
import com.example.data.AudioMetadataHelper
import com.example.data.FileCategory
import com.example.data.FileItem
import com.example.data.FileType
import com.example.ui.theme.FilePalette
import java.io.File

data class CategoryVisualSpec(
  val icon: ImageVector,
  val color: Color,
  val subtitle: String,
)

fun categoryVisualSpec(category: FileCategory): CategoryVisualSpec =
  when (category) {
    FileCategory.MAIN_STORAGE ->
      CategoryVisualSpec(Icons.Rounded.PhoneAndroid, FilePalette.MainStorage, "Carpetas locales")
    FileCategory.DOWNLOADS ->
      CategoryVisualSpec(Icons.Rounded.Download, FilePalette.Downloads, "Descargas")
    FileCategory.IMAGES ->
      CategoryVisualSpec(Icons.Rounded.Image, FilePalette.Images, "Fotos e imágenes")
    FileCategory.AUDIO ->
      CategoryVisualSpec(Icons.Rounded.LibraryMusic, FilePalette.Audio, "Música y audio")
    FileCategory.VIDEOS ->
      CategoryVisualSpec(Icons.Rounded.Videocam, FilePalette.Videos, "Clips y vídeos")
    FileCategory.DOCUMENTS ->
      CategoryVisualSpec(Icons.Rounded.Description, FilePalette.Documents, "Docs, PDF y código")
    FileCategory.ARCHIVES ->
      CategoryVisualSpec(Icons.Rounded.FolderZip, FilePalette.Archives, "ZIP, RAR, TAR")
    FileCategory.APPS ->
      CategoryVisualSpec(Icons.Rounded.Apps, FilePalette.Apk, "Instaladores y apps")
    FileCategory.RECENT ->
      CategoryVisualSpec(Icons.Rounded.Schedule, FilePalette.Recent, "Modificados")
    FileCategory.FAVORITES ->
      CategoryVisualSpec(Icons.Rounded.Star, FilePalette.Favorites, "Destacados")
    FileCategory.TRASH ->
      CategoryVisualSpec(Icons.Rounded.Delete, FilePalette.Trash, "Elementos borrados")
    FileCategory.ANALYZER ->
      CategoryVisualSpec(Icons.Rounded.Analytics, FilePalette.Analyzer, "Uso y duplicados")
  }

fun fileTypeVisual(type: FileType): Pair<ImageVector, Color> =
  when (type) {
    FileType.FOLDER -> Icons.Rounded.Folder to FilePalette.Folder
    FileType.IMAGE -> Icons.Rounded.Image to FilePalette.Images
    FileType.VIDEO -> Icons.Rounded.VideoFile to FilePalette.Videos
    FileType.AUDIO -> Icons.Rounded.AudioFile to FilePalette.Audio
    FileType.DOCUMENT -> Icons.Rounded.Description to FilePalette.Documents
    FileType.SPREADSHEET -> Icons.Rounded.TableChart to FilePalette.Spreadsheet
    FileType.PDF -> Icons.Rounded.PictureAsPdf to FilePalette.Pdf
    FileType.ARCHIVE -> Icons.Rounded.FolderZip to FilePalette.Archives
    FileType.APK -> Icons.Rounded.Android to FilePalette.Apk
    FileType.CODE -> Icons.Rounded.Code to FilePalette.Code
    FileType.FONT -> Icons.Rounded.FontDownload to FilePalette.Font
    FileType.OTHER -> Icons.Rounded.InsertDriveFile to FilePalette.Binary
  }

@Composable
fun FileIconBadge(
  item: FileItem,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val (icon, tint) = fileTypeVisual(item.fileType)
  val shape = RoundedCornerShape(12.dp)

  val isApk = !item.isDirectory && item.fileType == FileType.APK
  val isAudio = !item.isDirectory && item.fileType == FileType.AUDIO && !item.isShizukuPath
  val isPkgFolder = item.isDirectory && ApkAndAppIconHelper.looksLikePackageName(item.name)

  val apkBitmap by produceState<Bitmap?>(
    initialValue = if (isApk) ApkAndAppIconHelper.getCachedApkBitmap(item) else null,
    key1 = item.id,
    key2 = item.lastModified,
  ) {
    value =
      if (isApk) {
        ApkAndAppIconHelper.loadApkIconBitmap(context, item)
      } else {
        null
      }
  }

  val audioCoverBitmap by produceState<Bitmap?>(
    initialValue = if (isAudio) AudioMetadataHelper.getCachedThumbnail(item) else null,
    key1 = item.id,
    key2 = item.lastModified,
  ) {
    value =
      if (isAudio) {
        AudioMetadataHelper.loadAudioThumbnail(context, item)
      } else {
        null
      }
  }

  val appFolderBitmap by produceState<Bitmap?>(
    initialValue = if (isPkgFolder) ApkAndAppIconHelper.getCachedAppBitmap(item.name) else null,
    key1 = item.name,
    key2 = isPkgFolder,
  ) {
    value =
      if (isPkgFolder) {
        ApkAndAppIconHelper.loadInstalledAppIconBitmap(context, item.name)
      } else {
        null
      }
  }

  Box(
    modifier = modifier
      .size(size)
      .clip(shape)
      .background(tint.copy(alpha = 0.14f)),
    contentAlignment = Alignment.Center,
  ) {
    if (item.fileType == FileType.IMAGE && !item.isDirectory && item.extension != "svg" && !item.isShizukuPath) {
      val modelData: Any = if (item.isSafUri) android.net.Uri.parse(item.path) else File(item.path)
      AsyncImage(
        model = ImageRequest.Builder(context)
          .data(modelData)
          .crossfade(true)
          .build(),
        contentDescription = item.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(shape),
      )
    } else if (apkBitmap != null) {
      Image(
        bitmap = apkBitmap!!.asImageBitmap(),
        contentDescription = item.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .padding(3.dp)
          .clip(RoundedCornerShape(9.dp)),
      )
      if (size >= 40.dp) {
        Surface(
          color = FilePalette.Apk,
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(2.dp),
        ) {
          Text(
            text = item.extension.uppercase().ifEmpty { "APK" },
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 7.sp,
              lineHeight = 8.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
          )
        }
      }
    } else if (audioCoverBitmap != null) {
      Image(
        bitmap = audioCoverBitmap!!.asImageBitmap(),
        contentDescription = item.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(shape),
      )
      if (size >= 38.dp && item.extension.isNotEmpty() && item.extension.length <= 4) {
        Surface(
          color = FilePalette.Audio,
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(2.dp),
        ) {
          Text(
            text = item.extension.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 7.sp,
              lineHeight = 8.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
          )
        }
      }
    } else if (appFolderBitmap != null) {
      Image(
        bitmap = appFolderBitmap!!.asImageBitmap(),
        contentDescription = item.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .padding(3.dp)
          .clip(RoundedCornerShape(9.dp)),
      )
      Surface(
        color = FilePalette.Folder,
        shape = RoundedCornerShape(5.dp),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(2.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Folder,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier
            .padding(2.dp)
            .size((size * 0.24f).coerceAtLeast(10.dp)),
        )
      }
    } else {
      Icon(
        imageVector = icon,
        contentDescription = item.fileType.label,
        tint = tint,
        modifier = Modifier.size(size * 0.56f),
      )
      if (!item.isDirectory && item.extension.isNotEmpty() && item.extension.length <= 4 && size >= 40.dp) {
        Surface(
          color = tint,
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(2.dp),
        ) {
          Text(
            text = item.extension.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 7.sp,
              lineHeight = 8.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
          )
        }
      }
    }
  }
}
