package com.example

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.ConflictStrategy
import com.example.data.DragOperationMode
import com.example.data.FileCategory
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.data.TransferResult
import com.example.ui.state.DragDropController
import com.example.ui.state.DropTarget
import com.example.ui.state.PaneId
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileManagerRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `toggle split mode renders both independent windows`() {
    composeTestRule.onNodeWithText("Gestor de archivos +").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_split_mode_button").performClick()
    composeTestRule.onNodeWithText("Ventana 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ventana 2").assertIsDisplayed()
    composeTestRule.onNodeWithTag("split_drag_mode_toggle").assertIsDisplayed()
  }

  @Test
  fun `file repository creates moves zips extracts and restores from trash`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()

    val createdFile = repo.createTextFile(repo.downloadsDir.absolutePath, "test_doc.txt", "hola mundo").getOrThrow()
    assertTrue(createdFile.exists())

    val items = repo.listDirectory(repo.downloadsDir.absolutePath, emptySet(), showHidden = false)
    val targetItem = items.first { it.name == "test_doc.txt" }

    // Move to Documentos
    val moveResult = repo.transferItems(
      items = listOf(targetItem),
      targetDirPath = repo.documentsDir.absolutePath,
      isMove = true,
      conflictStrategy = ConflictStrategy.KEEP_BOTH,
    )
    assertTrue(moveResult is TransferResult.Success)
    assertFalse(createdFile.exists())
    val movedFile = File(repo.documentsDir, "test_doc.txt")
    assertTrue(movedFile.exists())

    // Compress and extract
    val movedItem = repo.listDirectory(repo.documentsDir.absolutePath, emptySet(), false)
      .first { it.name == "test_doc.txt" }
    val zipFile = repo.compressToZip(listOf(movedItem), repo.documentsDir.absolutePath, "backup").getOrThrow()
    assertTrue(zipFile.exists())

    val zipItem = repo.listDirectory(repo.documentsDir.absolutePath, emptySet(), false)
      .first { it.name == zipFile.name }
    val extractedFolder = repo.extractZip(zipItem, repo.documentsDir.absolutePath).getOrThrow()
    assertTrue(File(extractedFolder, "test_doc.txt").exists())

    // Trash & restore
    val undo = repo.moveToTrash(listOf(movedItem)).getOrThrow()
    assertFalse(movedFile.exists())
    val trashItems = repo.listCategory(FileCategory.TRASH, emptySet(), false)
    assertTrue(trashItems.any { it.name == "test_doc.txt" })
    repo.undoAction(undo).getOrThrow()
    assertTrue(movedFile.exists())
  }

  @Test
  fun `drag drop controller hits folder over pane area`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()
    val docFile = repo.createTextFile(repo.downloadsDir.absolutePath, "drag_me.txt", "drag").getOrThrow()
    val item = repo.listDirectory(repo.downloadsDir.absolutePath, emptySet(), false)
      .first { it.name == docFile.name }

    val controller = DragDropController()
    controller.registerPaneAreaTarget(
      DropTarget.PaneAreaTarget(
        id = "pane_2",
        paneId = PaneId.SECONDARY,
        targetDirPath = repo.documentsDir.absolutePath,
        label = "Documentos",
        bounds = Rect(0f, 500f, 1000f, 1500f),
      )
    )
    controller.registerFolderTarget(
      DropTarget.FolderTarget(
        id = "folder_proj",
        paneId = PaneId.SECONDARY,
        folderPath = File(repo.rootDir, "Proyectos").absolutePath,
        label = "Proyectos",
        bounds = Rect(50f, 600f, 900f, 720f),
      )
    )

    controller.startDrag(PaneId.PRIMARY, listOf(item), Offset(100f, 100f), DragOperationMode.MOVE)
    controller.updateDrag(Offset(200f, 650f))
    assertEquals("folder_proj", controller.hoveredTarget?.id)

    controller.updateDrag(Offset(200f, 900f))
    assertEquals("pane_2", controller.hoveredTarget?.id)

    val result = controller.endDrag()
    assertNotNull(result)
    assertEquals("pane_2", result?.second?.id)
  }

  @Test
  fun `expanded file types hashes duplicates batch rename zip inspection and hex work`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()

    assertEquals(com.example.data.FileType.SPREADSHEET, com.example.data.FileFormatters.detectFileType("datos.csv", false))
    assertEquals(com.example.data.FileType.APK, com.example.data.FileFormatters.detectFileType("app.apk", false))
    assertEquals(com.example.data.FileType.FONT, com.example.data.FileFormatters.detectFileType("font.ttf", false))
    assertEquals(com.example.data.FileType.PDF, com.example.data.FileFormatters.detectFileType("manual.pdf", false))
    assertEquals(com.example.data.FileType.CODE, com.example.data.FileFormatters.detectFileType("script.py", false))

    val f1 = repo.createTextFile(repo.downloadsDir.absolutePath, "dup_a.txt", "contenido identico").getOrThrow()
    val f2 = repo.createTextFile(repo.documentsDir.absolutePath, "dup_b.txt", "contenido identico").getOrThrow()

    val item1 = repo.listDirectory(repo.downloadsDir.absolutePath, emptySet(), false).first { it.name == f1.name }
    val hashes = repo.computeFileHashes(item1).getOrThrow()
    assertEquals(32, hashes.md5.length)
    assertEquals(64, hashes.sha256.length)

    val dups = repo.findDuplicates(emptySet(), false)
    assertTrue(dups.any { g -> g.items.any { it.name == "dup_a.txt" } && g.items.any { it.name == "dup_b.txt" } })

    val zip = repo.compressToZip(listOf(item1), repo.downloadsDir.absolutePath, "paquete").getOrThrow()
    val zipItem = repo.listDirectory(repo.downloadsDir.absolutePath, emptySet(), false).first { it.name == zip.name }
    val entries = repo.inspectZipEntries(zipItem).getOrThrow()
    assertTrue(entries.any { it.name == "dup_a.txt" })

    val hex = repo.readHexPreview(item1).getOrThrow()
    assertTrue(hex.contains("0000"))

    val renamedCount = repo.batchRename(listOf(item1), "dup_", "ren_", "v1_", true, 1).getOrThrow()
    assertEquals(1, renamedCount)
    assertTrue(File(repo.downloadsDir, "v1_ren_a_1.txt").exists())
    f2.delete()
  }

  @Test
  fun `html emmet ! plus enter expands base html5 structure and suggests tags`() {
    val oldVal = androidx.compose.ui.text.input.TextFieldValue("!", androidx.compose.ui.text.TextRange(1))
    val newVal = androidx.compose.ui.text.input.TextFieldValue("!\n", androidx.compose.ui.text.TextRange(2))
    val expanded = com.example.ui.components.HtmlEditorAssist.handleAutoExpandOnEnter(oldVal, newVal)
    assertNotNull(expanded)
    val resultText = expanded!!.updatedValue.text
    assertTrue(resultText.contains("<!DOCTYPE html>"))
    assertTrue(resultText.contains("<html lang=\"es\">"))
    assertTrue(resultText.contains("<body>"))
    assertTrue(resultText.contains("</html>"))
    assertFalse(resultText.contains("|"))

    val suggestionMatch = com.example.ui.components.HtmlEditorAssist.findSuggestionAtCursor("  div", 5)
    assertNotNull(suggestionMatch)
    assertEquals("<div>", suggestionMatch?.definition?.label)
    val applied = com.example.ui.components.HtmlEditorAssist.applySuggestion(
      androidx.compose.ui.text.input.TextFieldValue("  div", androidx.compose.ui.text.TextRange(5)),
      suggestionMatch!!,
    )
    assertEquals("  <div></div>", applied.text)
    assertEquals(7, applied.selection.start)
  }

  @Test
  fun `pdf blank creation annotation geometry and rotation work`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()

    val pdfFile = repo.createBlankPdf(repo.documentsDir.absolutePath, "prueba_editor").getOrThrow()
    assertTrue(pdfFile.exists())
    assertTrue(pdfFile.name.endsWith(".pdf"))
    val contentText = pdfFile.readText(Charsets.US_ASCII)
    assertTrue(contentText.startsWith("%PDF-1.4"))
    assertTrue(contentText.contains("%%EOF"))

    val stroke = com.example.data.PdfAnnotation.Stroke(
      points = listOf(0.1f to 0.1f, 0.5f to 0.5f),
      colorArgb = 0xFF2563EBL,
      strokeWidthFraction = 0.006f,
      isHighlighter = false,
    )
    val textNote = com.example.data.PdfAnnotation.TextNote(
      x = 0.2f,
      y = 0.3f,
      text = "Firmado",
      colorArgb = 0xFF111827L,
    )
    val signature = com.example.data.PdfAnnotation.Signature(
      strokes = listOf(listOf(0.1f to 0.5f, 0.8f to 0.4f)),
      centerX = 0.5f,
      centerY = 0.8f,
      colorArgb = 0xFF111827L,
    )
    assertTrue(com.example.data.PdfAnnotationGeometry.hitTest(stroke, 0.3f, 0.3f))
    assertTrue(com.example.data.PdfAnnotationGeometry.hitTest(textNote, 0.25f, 0.3f))
    assertTrue(com.example.data.PdfAnnotationGeometry.hitTest(signature, 0.5f, 0.8f))

    val moved = com.example.data.PdfAnnotationGeometry.translateAnnotation(textNote, 0.1f, 0.1f) as com.example.data.PdfAnnotation.TextNote
    assertEquals(0.3f, moved.x, 0.001f)
    assertEquals(0.4f, moved.y, 0.001f)

    val rotated = com.example.data.PdfAnnotationGeometry.rotateAnnotationClockwise(textNote) as com.example.data.PdfAnnotation.TextNote
    assertEquals(0.7f, rotated.x, 0.001f)
    assertEquals(0.2f, rotated.y, 0.001f)
  }

  @Test
  fun `permissions prompt card and notification manager behave properly`() {
    composeTestRule.onNodeWithTag("permissions_prompt_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("grant_all_files_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("grant_notifications_button").assertIsDisplayed()

    val context = ApplicationProvider.getApplicationContext<Context>()
    val notifManager = com.example.data.AppNotificationManager(context)
    assertFalse(notifManager.hasNotificationPermission())
    notifManager.notifyOperation("Test", "Should safely no-op without permission")
  }

  @Test
  fun `shizuku home tiles display and bidirectional data obb operations succeed`() = runTest {
    composeTestRule.onNodeWithTag("home_list_primary").performScrollToNode(hasText("Android/data"))
    composeTestRule.onNodeWithText("Android/data").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_list_primary").performScrollToNode(hasText("Android/obb"))
    composeTestRule.onNodeWithText("Android/obb").assertIsDisplayed()

    assertTrue(FileRepository.isShizukuTargetPath("/storage/emulated/0/Android/data"))
    assertTrue(FileRepository.isShizukuTargetPath("/storage/emulated/0/Android/data/com.game/files/save.json"))
    assertTrue(FileRepository.isShizukuTargetPath("/storage/emulated/0/Android/obb"))
    assertTrue(FileRepository.isShizukuTargetPath("/storage/emulated/0/Android/obb/com.game/main.obb"))
    assertFalse(FileRepository.isShizukuTargetPath("/storage/emulated/0/Android"))
    assertFalse(FileRepository.isShizukuTargetPath("/storage/emulated/0/Documents"))

    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val fakeRoot = File(context.cacheDir, "fake_shizuku_fs_${System.currentTimeMillis()}").apply { mkdirs() }
    val fakeShizuku = FakeShizukuOperations(fakeRoot)
    val repo = FileRepository(context, prefs, fakeShizuku)
    repo.ensureInitialized()

    val dataDir = "/storage/emulated/0/Android/data"
    val obbDir = "/storage/emulated/0/Android/obb"
    fakeShizuku.mkdirs(dataDir).getOrThrow()
    fakeShizuku.mkdirs(obbDir).getOrThrow()

    // Create inside Android/data and edit text
    repo.createFolder(dataDir, "com.example.game").getOrThrow()
    val pkgDir = "$dataDir/com.example.game"
    repo.createTextFile(pkgDir, "save.json", "{\"level\":1}").getOrThrow()
    val dataItems = repo.listDirectoryResult(pkgDir, emptySet(), false).getOrThrow()
    val saveItem = dataItems.first { it.name == "save.json" }
    assertTrue(saveItem.isShizukuPath)
    assertEquals("{\"level\":1}", repo.readTextContent(saveItem).getOrThrow())
    repo.writeTextContent(saveItem, "{\"level\":2}").getOrThrow()
    assertEquals("{\"level\":2}", repo.readTextContent(saveItem).getOrThrow())

    // Copy from Normal -> Android/data
    val localDoc = repo.createTextFile(repo.downloadsDir.absolutePath, "mod.cfg", "fps=60").getOrThrow()
    val localItem = repo.listDirectory(repo.downloadsDir.absolutePath, emptySet(), false)
      .first { it.name == localDoc.name }
    val copyToData = repo.transferItems(listOf(localItem), pkgDir, isMove = false)
    assertTrue(copyToData is TransferResult.Success)
    assertTrue(fakeShizuku.exists("$pkgDir/mod.cfg"))
    assertTrue(localDoc.exists())

    // Move from Android/data -> Normal (Documents) + Undo back to Android/data
    val updatedDataItems = repo.listDirectory(pkgDir, emptySet(), false)
    val modInData = updatedDataItems.first { it.name == "mod.cfg" }
    val moveToDocs = repo.transferItems(listOf(modInData), repo.documentsDir.absolutePath, isMove = true)
    assertTrue(moveToDocs is TransferResult.Success)
    assertFalse(fakeShizuku.exists("$pkgDir/mod.cfg"))
    assertTrue(File(repo.documentsDir, "mod.cfg").exists())
    repo.undoAction((moveToDocs as TransferResult.Success).undoAction).getOrThrow()
    assertTrue(fakeShizuku.exists("$pkgDir/mod.cfg"))
    assertFalse(File(repo.documentsDir, "mod.cfg").exists())

    // Copy Android/data -> Android/obb and delete permanently
    val copyToObb = repo.transferItems(listOf(modInData), obbDir, isMove = false)
    assertTrue(copyToObb is TransferResult.Success)
    assertTrue(fakeShizuku.exists("$obbDir/mod.cfg"))
    val obbItems = repo.listDirectory(obbDir, emptySet(), false)
    assertEquals(1, repo.deletePermanently(listOf(obbItems.first { it.name == "mod.cfg" })).getOrThrow())
    assertFalse(fakeShizuku.exists("$obbDir/mod.cfg"))

    // Delete to trash and restore back to Android/data
    val trashUndo = repo.moveToTrash(listOf(modInData)).getOrThrow()
    assertFalse(fakeShizuku.exists("$pkgDir/mod.cfg"))
    repo.undoAction(trashUndo).getOrThrow()
    assertTrue(fakeShizuku.exists("$pkgDir/mod.cfg"))

    fakeRoot.deleteRecursively()
  }

  @Test
  fun `apps category tile displays and package icon helpers work`() = runTest {
    composeTestRule.onNodeWithTag("home_list_primary").performScrollToNode(hasText("Apps y APKs"))
    composeTestRule.onNodeWithText("Apps y APKs").assertIsDisplayed()

    assertTrue(com.example.data.ApkAndAppIconHelper.looksLikePackageName("com.example.app"))
    assertTrue(com.example.data.ApkAndAppIconHelper.looksLikePackageName("moe.shizuku.manager"))
    assertFalse(com.example.data.ApkAndAppIconHelper.looksLikePackageName("Descargas"))
    assertFalse(com.example.data.ApkAndAppIconHelper.looksLikePackageName(".hidden"))

    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()
    val installed = repo.listInstalledApps(includeSystem = true)
    assertTrue(installed.any { it.packageName == context.packageName })
    val selfIcon = com.example.data.ApkAndAppIconHelper.loadInstalledAppIconBitmap(context, context.packageName)
    assertNotNull(selfIcon)
  }

  @Test
  fun `audio metadata helper extracts sidecar album cover and accent color safely`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val albumDir = File(context.cacheDir, "test_album_${System.currentTimeMillis()}").apply { mkdirs() }
    val mp3File = File(albumDir, "01 - Pista Demo.mp3").apply { writeBytes(byteArrayOf(0, 1, 2, 3)) }
    val coverFile = File(albumDir, "cover.jpg")

    val coverBmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply {
      eraseColor(android.graphics.Color.rgb(210, 65, 95))
    }
    coverFile.outputStream().use { out ->
      coverBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
    }

    val audioItem = com.example.data.FileItem(
      id = mp3File.absolutePath,
      name = mp3File.name,
      path = mp3File.absolutePath,
      parentPath = albumDir.absolutePath,
      isDirectory = false,
      sizeBytes = mp3File.length(),
      lastModified = mp3File.lastModified(),
      fileType = com.example.data.FileType.AUDIO,
    )

    val thumb = com.example.data.AudioMetadataHelper.loadAudioThumbnail(context, audioItem)
    assertNotNull(thumb)
    assertEquals(thumb, com.example.data.AudioMetadataHelper.getCachedThumbnail(audioItem))

    val fullMeta = com.example.data.AudioMetadataHelper.loadFullAudioMetadata(context, audioItem)
    assertEquals("01 - Pista Demo", fullMeta.title)
    assertNotNull(fullMeta.coverArt)

    val extractedAccent = com.example.data.AudioMetadataHelper.extractAccentColor(coverBmp)
    assertNotNull(extractedAccent)

    coverBmp.recycle()
    albumDir.deleteRecursively()
  }
}

private class FakeShizukuOperations(
  private val mirrorRoot: File,
) : com.example.shizuku.ShizukuOperations {

  private val _state = kotlinx.coroutines.flow.MutableStateFlow(
    com.example.shizuku.ShizukuState(
      status = com.example.shizuku.ShizukuConnectionStatus.READY,
      uid = 2000,
      isManagerInstalled = true,
    )
  )
  override val state = _state

  private fun mapPath(virtualPath: String): File {
    val rel = virtualPath.trimStart('/')
    return File(mirrorRoot, rel)
  }

  override fun refreshState() = Unit
  override fun requestPermissionOrBind() = Unit

  override suspend fun listDirectory(
    path: String,
    favorites: Set<String>,
    showHidden: Boolean,
  ): Result<List<com.example.data.FileItem>> = runCatching {
    val dir = mapPath(path)
    val children = dir.listFiles() ?: return@runCatching emptyList()
    children
      .filter { showHidden || !it.name.startsWith(".") }
      .map { f ->
        val virtual = "${path.trimEnd('/')}/${f.name}"
        com.example.data.FileItem(
          id = virtual,
          name = f.name,
          path = virtual,
          parentPath = path.trimEnd('/'),
          isDirectory = f.isDirectory,
          sizeBytes = if (f.isDirectory) 0L else f.length(),
          lastModified = f.lastModified(),
          fileType = com.example.data.FileFormatters.detectFileType(f.name, f.isDirectory),
          childCount = if (f.isDirectory) (f.listFiles()?.size ?: 0) else 0,
          isFavorite = virtual in favorites,
          isHidden = f.name.startsWith("."),
          isShizukuPath = true,
        )
      }
  }

  override suspend fun exists(path: String): Boolean = mapPath(path).exists()
  override suspend fun isDirectory(path: String): Boolean = mapPath(path).isDirectory
  override suspend fun fileSize(path: String): Long = mapPath(path).let { if (it.isFile) it.length() else 0L }

  override suspend fun mkdirs(path: String): Result<Unit> = runCatching {
    val f = mapPath(path)
    check(f.exists() || f.mkdirs())
  }

  override suspend fun renameOrMove(srcPath: String, dstPath: String): Result<Unit> = runCatching {
    val s = mapPath(srcPath)
    val d = mapPath(dstPath)
    d.parentFile?.mkdirs()
    if (!s.renameTo(d)) {
      s.copyRecursively(d, overwrite = true)
      if (s.isDirectory) s.deleteRecursively() else s.delete()
    }
  }

  override suspend fun copyWithinShizuku(srcPath: String, dstPath: String): Result<Unit> = runCatching {
    val s = mapPath(srcPath)
    val d = mapPath(dstPath)
    d.parentFile?.mkdirs()
    s.copyRecursively(d, overwrite = true)
  }

  override suspend fun deleteRecursively(path: String): Result<Unit> = runCatching {
    val f = mapPath(path)
    if (f.exists()) {
      if (f.isDirectory) f.deleteRecursively() else f.delete()
    }
  }

  override suspend fun copyLocalToShizuku(localFile: File, shizukuDestPath: String): Result<Unit> = runCatching {
    val dst = mapPath(shizukuDestPath)
    dst.parentFile?.mkdirs()
    localFile.copyRecursively(dst, overwrite = true)
  }

  override suspend fun copyShizukuToLocal(shizukuSrcPath: String, localDestFile: File): Result<Unit> = runCatching {
    val src = mapPath(shizukuSrcPath)
    localDestFile.parentFile?.mkdirs()
    src.copyRecursively(localDestFile, overwrite = true)
  }

  override suspend fun writeBytesToShizuku(shizukuDestPath: String, bytes: ByteArray): Result<Unit> = runCatching {
    val dst = mapPath(shizukuDestPath)
    dst.parentFile?.mkdirs()
    dst.writeBytes(bytes)
  }

  override suspend fun readBytesFromShizuku(shizukuSrcPath: String, maxBytes: Int): Result<ByteArray> = runCatching {
    val src = mapPath(shizukuSrcPath)
    val all = src.readBytes()
    if (maxBytes > 0 && all.size > maxBytes) all.copyOf(maxBytes) else all
  }

  override suspend fun installApk(localApkFile: File): Result<Unit> = runCatching {
    check(localApkFile.exists() && localApkFile.isFile)
  }
}
