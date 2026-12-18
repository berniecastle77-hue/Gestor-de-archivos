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
import androidx.compose.ui.test.performScrollTo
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

  @Test
  fun `lrc parser manual sync energy auto sync and file persistence work`() = runTest {
    assertEquals(com.example.data.FileType.DOCUMENT, com.example.data.FileFormatters.detectFileType("cancion.lrc", false))
    assertTrue(com.example.data.FileFormatters.isTextReadableExtension("lrc"))

    val rawLrc = """
      [ti:Luz de Luna]
      [ar:Banda Prueba]
      [offset:200]
      [00:10.00][00:45.50]Coro repetido <00:10.50>hoy
      [00:20.25]Verso medio
    """.trimIndent()

    val parsed = com.example.data.LrcParser.parse(rawLrc)
    assertEquals("Luz de Luna", parsed.title)
    assertEquals("Banda Prueba", parsed.artist)
    assertEquals(200, parsed.offsetMs)
    assertEquals(3, parsed.lines.size)
    assertEquals(10_000L, parsed.lines[0].timestampMs)
    assertEquals("Coro repetido hoy", parsed.lines[0].text)
    assertEquals(20_250L, parsed.lines[1].timestampMs)
    assertEquals(45_500L, parsed.lines[2].timestampMs)

    // Lookup with offset (+200ms) -> at 19_900ms effective time is 20_100ms (< 20_250ms) => index 0
    assertEquals(0, com.example.data.LrcParser.findActiveLineIndex(parsed.lines, 19_900L, parsed.offsetMs))
    // At 20_100ms + 200ms = 20_300ms => index 1
    assertEquals(1, com.example.data.LrcParser.findActiveLineIndex(parsed.lines, 20_100L, parsed.offsetMs))

    // Manual stamping & offset baking
    val plain = com.example.data.LrcSyncEngine.createFromInputText(
      "Primera línea\nSegunda línea\n\nTercera línea del coro",
      null,
      "Tema",
    )
    val stamped = com.example.data.LrcSyncEngine.stampLine(plain, 0, 5_120L)
    assertEquals(5_120L, stamped.lines[0].timestampMs)

    // Proportional & energy-guided auto-sync
    val frames = FloatArray(100) { idx -> if (idx < 10) 0.002f else if (idx == 15 || idx == 40 || idx == 70) 0.9f else 0.25f }
    val (introMs, outroMs) = com.example.data.AudioEnergyAnalyzer.detectIntroAndOutro(frames, 100, 10_000L)
    assertTrue(introMs >= 800L)
    assertTrue(outroMs > introMs)

    val profile = com.example.data.AudioEnergyProfile(10_000L, 100, frames, introMs, outroMs)
    val autoSynced = com.example.data.LrcSyncEngine.autoSyncWithEnergyProfile(plain, profile)
    assertTrue(autoSynced.hasSyncedLines)
    val ts0 = autoSynced.lines[0].timestampMs!!
    val ts1 = autoSynced.lines[1].timestampMs!!
    val ts3 = autoSynced.lines[3].timestampMs!!
    assertTrue(ts0 < ts1 && ts1 < ts3)

    val serialized = com.example.data.LrcParser.serialize(autoSynced)
    assertTrue(serialized.contains("[ti:Tema]"))
    assertTrue(serialized.contains("[00:"))

    // FileRepository save & load sidecar .lrc
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesRepository(context)
    val repo = FileRepository(context, prefs)
    repo.ensureInitialized()

    val songFile = File(repo.musicDir, "MiCancion.mp3").apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(1, 2, 3))
    }
    val songItem = repo.listDirectory(repo.musicDir.absolutePath, emptySet(), false)
      .first { it.name == "MiCancion.mp3" }

    val savedName = repo.saveLyricsForAudio(songItem, serialized).getOrThrow()
    assertEquals("MiCancion.lrc", savedName)

    val loaded = repo.loadLyricsForAudio(songItem)
    assertNotNull(loaded.rawText)
    assertEquals("MiCancion.lrc", loaded.sourceLabel)
    assertTrue(loaded.rawText!!.contains("Primera línea"))

    File(repo.musicDir, "MiCancion.lrc").delete()
    songFile.delete()
  }

  @Test
  fun `online lookup parser room playlists history cache and cover saving work`() = runTest {
    val parsed = com.example.data.OnlineMediaLookupRepository.parseTrackQuery(
      "03 - Daft Punk - Instant Crush (Official Video) [HD].mp3",
      null,
    )
    assertEquals("Daft Punk", parsed.artist)
    assertEquals("Instant Crush", parsed.title)
    assertEquals(
      "https://is1-ssl.mzstatic.com/image/thumb/Music/600x600bb.jpg",
      com.example.data.OnlineMediaLookupRepository.upgradeItunesArtworkUrl(
        "http://is1-ssl.mzstatic.com/image/thumb/Music/100x100bb.jpg",
        600,
      ),
    )

    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.AudioLibraryDatabase::class.java,
    ).allowMainThreadQueries().build()

    val repoLib = com.example.data.AudioLibraryRepository(context, db)
    val trackItem = com.example.data.FileItem(
      id = "/tmp/music/crush.mp3",
      name = "crush.mp3",
      path = "/tmp/music/crush.mp3",
      parentPath = "/tmp/music",
      isDirectory = false,
      sizeBytes = 4096L,
      lastModified = 1000L,
      fileType = com.example.data.FileType.AUDIO,
    )

    val playlistId = repoLib.createPlaylist("Favoritas Electrónica", listOf(trackItem)).getOrThrow()
    val savedTracks = repoLib.getPlaylistTracksOnce(playlistId)
    assertEquals(1, savedTracks.size)
    assertEquals("crush.mp3", savedTracks.first().name)

    val meta = com.example.data.AudioTrackMetadata(
      title = "Instant Crush",
      artist = "Daft Punk",
      album = "RAM",
      durationMs = 337_000L,
      bitrateKbps = 320,
      year = "2013",
      genre = "Electronic",
      coverArt = null,
    )
    repoLib.recordTrackStarted(trackItem, meta, 337_000L)
    repoLib.updateHistoryPosition(trackItem, 125_000L, 337_000L)
    val historyEntry = db.playbackHistoryDao().getByPath(trackItem.path)
    assertNotNull(historyEntry)
    assertEquals(125_000L, historyEntry!!.lastPositionMs)
    assertEquals("Instant Crush", historyEntry.title)

    repoLib.saveCachedLyrics(trackItem, "[00:10.00]Lyrics line", true, "LRCLIB")
    val cached = repoLib.getCachedEntry(trackItem)
    assertNotNull(cached)
    assertTrue(cached!!.lyricsSynced)
    assertEquals("LRCLIB", cached.lyricsSource)

    repoLib.deletePlaylist(playlistId)
    assertTrue(repoLib.getPlaylistTracksOnce(playlistId).isEmpty())
    db.close()

    // Verify Media3 AudioPlaybackService and WAKE_LOCK permission are declared in manifest
    val serviceInfo = context.packageManager.getServiceInfo(
      android.content.ComponentName(context, com.example.media.AudioPlaybackService::class.java),
      0,
    )
    assertNotNull(serviceInfo)
    val pkgInfo = context.packageManager.getPackageInfo(
      context.packageName,
      android.content.pm.PackageManager.GET_PERMISSIONS,
    )
    assertTrue(pkgInfo.requestedPermissions?.contains(android.Manifest.permission.WAKE_LOCK) == true)

    // Verify saveCoverArtForAudio writes cover.jpg and updates thumbnail cache
    val prefs = PreferencesRepository(context)
    val fileRepo = FileRepository(context, prefs)
    fileRepo.ensureInitialized()
    val testFolder = File(fileRepo.musicDir, "OnlineCoverTest_${System.currentTimeMillis()}").apply { mkdirs() }
    val audioFile = File(testFolder, "tema.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val localTrack = fileRepo.listDirectory(testFolder.absolutePath, emptySet(), false).first { it.name == "tema.mp3" }

    val bmp = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888).apply {
      eraseColor(android.graphics.Color.BLUE)
    }
    val imgBytes = java.io.ByteArrayOutputStream().use { baos ->
      bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, baos)
      baos.toByteArray()
    }
    bmp.recycle()
    val savedLabel = fileRepo.saveCoverArtForAudio(localTrack, imgBytes).getOrThrow()
    assertEquals("cover.jpg", savedLabel)
    assertTrue(File(testFolder, "cover.jpg").exists())
    assertNotNull(com.example.data.AudioMetadataHelper.getCachedThumbnail(localTrack))
    testFolder.deleteRecursively()
  }

  @Test
  fun `settings screen shows online cover and lyrics auto fetch toggles`() {
    composeTestRule.onNodeWithTag("settings_button").performClick()
    composeTestRule.onNodeWithText("Reproductor y búsquedas en línea").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Buscar carátulas automáticamente").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Buscar letras (.lrc) automáticamente").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `lrc progressive zone highlight computes standard and word timed progress`() {
    // 1. Standard LRC line progression
    val standardDoc = com.example.data.LrcParser.parse(
      """
        [offset:500]
        [00:10.00]Primera frase cantada
        [00:14.00]Segunda frase
        [00:44.00]Tras solo instrumental largo
      """.trimIndent()
    )
    // Effective position = 11_500 + 500 = 12_000 -> halfway between 10_000 and 14_000
    val midProgress = com.example.data.LrcParser.computeLineProgress(
      lines = standardDoc.lines,
      activeIndex = 0,
      positionMs = 11_500L,
      durationMs = 60_000L,
      offsetMs = standardDoc.offsetMs,
    )
    assertEquals(0.5f, midProgress, 0.02f)

    // Monotonic progress increase across standard line
    val pEarly = com.example.data.LrcParser.computeLineProgress(standardDoc.lines, 0, 10_000L, 60_000L, standardDoc.offsetMs)
    val pLate = com.example.data.LrcParser.computeLineProgress(standardDoc.lines, 0, 13_000L, 60_000L, standardDoc.offsetMs)
    assertTrue(pLate > pEarly)

    // Long instrumental gap (> 11s between 14_000 and 44_000) caps line end so highlight finishes around line duration rather than stalling
    val gapProgress = com.example.data.LrcParser.computeLineProgress(
      lines = standardDoc.lines,
      activeIndex = 1,
      positionMs = 20_000L,
      durationMs = 60_000L,
      offsetMs = 0,
    )
    assertEquals(1.0f, gapProgress, 0.01f)

    // 2. Enhanced LRC (<mm:ss.xx>) word-span parsing & word progression
    val enhancedDoc = com.example.data.LrcParser.parse(
      "[00:05.00]Hola <00:06.00>mundo <00:07.00>libre"
    )
    assertEquals(1, enhancedDoc.lines.size)
    assertEquals("Hola mundo libre", enhancedDoc.lines[0].text)
    assertEquals(3, enhancedDoc.lines[0].words.size)
    assertEquals("Hola ", enhancedDoc.lines[0].words[0].text)
    assertEquals(5_000L, enhancedDoc.lines[0].words[0].startMs)
    assertEquals("mundo ", enhancedDoc.lines[0].words[1].text)
    assertEquals(6_000L, enhancedDoc.lines[0].words[1].startMs)
    assertEquals("libre", enhancedDoc.lines[0].words[2].text)
    assertEquals(7_000L, enhancedDoc.lines[0].words[2].startMs)

    val wp1 = com.example.data.LrcParser.computeLineProgress(enhancedDoc.lines, 0, 5_500L, 20_000L, 0)
    val wp2 = com.example.data.LrcParser.computeLineProgress(enhancedDoc.lines, 0, 6_500L, 20_000L, 0)
    val wp3 = com.example.data.LrcParser.computeLineProgress(enhancedDoc.lines, 0, 7_500L, 20_000L, 0)
    assertTrue(wp1 in 0.05f..0.40f)
    assertTrue(wp2 > wp1 && wp2 in 0.35f..0.75f)
    assertTrue(wp3 > wp2)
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
