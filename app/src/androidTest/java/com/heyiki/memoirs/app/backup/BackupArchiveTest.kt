package com.heyiki.memoirs.app.backup

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.heyiki.memoirs.app.data.JournalDatabase
import com.heyiki.memoirs.app.data.RoomJournalRepository
import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.media.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupArchiveTest {
    private class MemoryRepository : JournalRepository {
        val notebooks = MutableStateFlow(listOf(com.heyiki.memoirs.app.journal.Notebook.Default))
        override fun observeNotebooks() = notebooks
        override suspend fun allNotebooks() = notebooks.value
        override suspend fun saveNotebook(notebook: com.heyiki.memoirs.app.journal.Notebook) { notebooks.value += notebook }
        override suspend fun deleteNotebook(id: String) {
            notebooks.value = notebooks.value.filterNot { it.id == id }
            entries.value = entries.value.filterNot { it.notebookId == id }
        }
        val entries = MutableStateFlow(emptyList<Journal>())
        override fun observeEntries() = entries
        override suspend fun load(id: String) = entries.value.find { it.id == id }
        override suspend fun save(journal: Journal) {
            entries.value = entries.value.filterNot { it.id == journal.id } + journal
        }
        override suspend fun delete(id: String) {
            entries.value = entries.value.filterNot { it.id == id }
        }
        override suspend fun all() = entries.value
        private val restoredBackups = mutableSetOf<String>()
        override suspend fun hasRestoredBackup(id: String) = id in restoredBackups
        override suspend fun importAll(journals: List<Journal>, notebooks: List<com.heyiki.memoirs.app.journal.Notebook>, backupId: String?) {
            notebooks.forEach { saveNotebook(it) }
            entries.value += journals
            backupId?.let { restoredBackups += it }
        }
    }

    private fun testContext(): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val root = File(base.cacheDir, "backup-test-${UUID.randomUUID()}").apply { mkdirs() }
        return object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir() = File(root, "files").apply { mkdirs() }
            override fun getCacheDir() = File(root, "cache").apply { mkdirs() }
        }
    }

    private class MemoryDirectory : VolumeDirectory {
        private val files = linkedMapOf<String, ByteArrayOutputStream>()
        override fun names() = files.keys.toSet()
        override fun read(name: String) = files.getValue(name).toByteArray().inputStream()
        override fun write(name: String) = ByteArrayOutputStream().also { files[name] = it }
    }

    @Test
    fun splitBackupOver256MiBRejectsMissingVolumeAndRestoresWithoutDuplicates() = runBlocking {
        val source = testContext()
        val target = testContext()
        val targetDb = Room.inMemoryDatabaseBuilder(target, JournalDatabase::class.java).build()
        try {
            val sourceMedia = MediaStore(source)
            val photo = File(source.cacheDir, "large.png")
            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { bitmap ->
                photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            val assets = (1..9).map { marker ->
                java.io.RandomAccessFile(photo, "rw").use {
                    it.setLength(30L * 1024 * 1024)
                    it.seek(it.length() - 1)
                    it.write(marker)
                }
                sourceMedia.importImage(Uri.fromFile(photo), asSticker = marker == 1)
            }
            val sourceRepository = MemoryRepository()
            val book = com.heyiki.memoirs.app.journal.Notebook(name = "相册备份")
            sourceRepository.saveNotebook(book)
            val original = Journal.create().copy(notebookId = book.id)
            sourceRepository.save(original.copy(pages = listOf(original.pages.single().copy(
                elements = assets.map { PaperElement(kind = ElementKind.IMAGE, assetId = it) },
            ))))
            val folder = File(source.cacheDir, "backup").apply { mkdir() }
            val writes = mutableListOf<String>()
            val reads = mutableListOf<String>()
            var stopAfterFirst = true
            val directory = object : VolumeDirectory {
                override fun names() = folder.list()!!.toSet()
                override fun read(name: String) = File(folder, name).inputStream().also { reads += name }
                override fun write(name: String): java.io.OutputStream {
                    if (stopAfterFirst && writes.isNotEmpty()) error("模拟存储中断")
                    writes += name
                    return File(folder, name).outputStream()
                }
            }
            val archive = BackupArchive(source, sourceRepository, sourceMedia)
            assertTrue(runCatching { archive.exportVolumes(directory) }.isFailure)
            assertEquals(1, folder.list()!!.size)
            assertTrue(folder.list()!!.none(::isVolumeIndex))
            stopAfterFirst = false
            val first = archive.exportVolumes(directory)
            assertEquals(writes.distinct(), writes)
            val parts = folder.listFiles()!!.filter { it.extension == "zip" }.sortedBy { it.name }
            assertTrue(parts.size > 1)
            val missing = parts.last()
            val moved = File(source.cacheDir, "held-part")
            assertTrue(missing.renameTo(moved))
            val targetRepository = RoomJournalRepository(targetDb)
            val targetMedia = MediaStore(target)
            val restorer = BackupArchive(target, targetRepository, targetMedia)
            assertTrue(runCatching { restorer.restoreVolumes(directory, first) }.isFailure)
            assertTrue(targetRepository.all().isEmpty())
            assertTrue(moved.renameTo(missing))
            val firstByte = java.io.RandomAccessFile(missing, "rw").use {
                val originalByte = it.read()
                it.seek(0)
                it.write(originalByte xor 0xff)
                originalByte
            }
            assertTrue(runCatching { restorer.restoreVolumes(directory, first) }.isFailure)
            assertTrue(targetRepository.all().isEmpty())
            java.io.RandomAccessFile(missing, "rw").use { it.write(firstByte) }
            reads.clear()
            assertEquals(1, restorer.restoreVolumes(directory, first))
            assertEquals(listOf(first, missing.name), reads)
            assertEquals(0, restorer.restoreVolumes(directory, first))
            assertEquals("相册备份", targetRepository.allNotebooks().single { it.id == targetRepository.all().single().notebookId }.name)
            val restoredAssets = targetRepository.all().single().pages.single().elements.map { it.assetId }
            assertEquals(9, restoredAssets.size)
            assertEquals(listOf(restoredAssets.first()), targetMedia.listPersonalStickers())
            assertEquals((1..9).toList(), restoredAssets.map { id ->
                java.io.RandomAccessFile(targetMedia.fileFor(id)!!, "r").use {
                    assertEquals(30L * 1024 * 1024, it.length())
                    it.seek(it.length() - 1)
                    it.read()
                }
            })
        } finally {
            targetDb.close()
            source.cacheDir.parentFile!!.deleteRecursively()
            target.cacheDir.parentFile!!.deleteRecursively()
        }
    }

    @Test
    fun customFontAndEmptyNotebookSurviveBackupAndRestore() = runBlocking {
        val sourceContext = testContext()
        val source = File(sourceContext.cacheDir, "happy.ttf")
        sourceContext.assets.open("fonts/zcool_kuaile.ttf").use { input -> source.outputStream().use { input.copyTo(it) } }
        val media = MediaStore(sourceContext)
        val fontId = media.importFont(Uri.fromFile(source))
        assertTrue(source.delete())
        val notebook = com.heyiki.memoirs.app.journal.Notebook(name = "旅行手记", cover = "sky")
        val empty = com.heyiki.memoirs.app.journal.Notebook(name = "小小灵感", cover = "sage")
        val repository = MemoryRepository()
        repository.saveNotebook(notebook)
        repository.saveNotebook(empty)
        val base = Journal.create().copy(notebookId = notebook.id)
        repository.save(base.copy(pages = listOf(base.pages.single().copy(elements = listOf(
            PaperElement(kind = ElementKind.TEXT, text = "可爱的回忆", fontAssetId = fontId),
            PaperElement(kind = ElementKind.TEXT, text = "新的内置字体", fontAssetId = "builtin:mashan@1"),
            PaperElement(kind = ElementKind.STICKER, assetId = "builtin:cozy-book@1"),
        )))))
        val directory = MemoryDirectory()
        val index = BackupArchive(sourceContext, repository, media).exportVolumes(directory)
        val targetContext = testContext()
        val targetMedia = MediaStore(targetContext)
        val targetRepository = MemoryRepository()
        BackupArchive(targetContext, targetRepository, targetMedia).restoreVolumes(directory, index)
        val restored = targetRepository.all().single()
        val restoredBook = targetRepository.allNotebooks().single { it.name == "旅行手记" }
        assertNotEquals(notebook.id, restoredBook.id)
        assertEquals(restoredBook.id, restored.notebookId)
        assertTrue(targetRepository.allNotebooks().any { it.name == "小小灵感" })
        val restoredElements = restored.pages.single().elements
        val restoredFont = restoredElements.first().fontAssetId
        assertEquals("builtin:mashan@1", restoredElements[1].fontAssetId)
        assertEquals("builtin:cozy-book@1", restoredElements[2].assetId)
        assertNotEquals(fontId, restoredFont)
        assertEquals(listOf(restoredFont), targetMedia.listPersonalFonts())
        assertTrue(media.fileFor(fontId)!!.readBytes().contentEquals(targetMedia.fileFor(restoredFont)!!.readBytes()))
        assertTrue(targetMedia.typefaceFor(restoredFont) != android.graphics.Typeface.DEFAULT)
        targetMedia.collectUnused(emptySet())
        assertNotNull(targetMedia.fileFor(restoredFont))
    }

    @Test
    fun imageCannotBeImportedAsFont() = runBlocking {
        val context = testContext()
        val source = File(context.cacheDir, "not-a-font.ttf").apply { writeText("This is not a font file") }
        val media = MediaStore(context)
        var failed = false
        try { media.importFont(Uri.fromFile(source)) } catch (_: IllegalArgumentException) { failed = true }
        assertTrue(failed)
        assertTrue(media.listPersonalFonts().isEmpty())
    }

    @Test
    fun importedPhotoSurvivesOriginalDeletionAndEditableBackupRoundTrip() = runBlocking {
        val sourceContext = testContext()
        val source = File(sourceContext.cacheDir, "original.png")
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { bitmap ->
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val media = MediaStore(sourceContext)
        val assetId = media.importImage(Uri.fromFile(source), asSticker = true)
        val coverId = media.importImage(Uri.fromFile(source), asSticker = false)
        val coverSticker = media.importImage(Uri.fromFile(source), asSticker = true)
        media.removeSticker(coverSticker)
        assertTrue(source.delete())
        assertNotNull(media.fileFor(assetId))
        val base = Journal.create("2026-12-14")
        val original = base.copy(pages = listOf(base.pages.single().copy(
            elements = listOf(PaperElement(kind = ElementKind.IMAGE, assetId = assetId)),
        )))
        val repository = MemoryRepository()
        repository.save(original)
        val cover = com.heyiki.memoirs.app.journal.Notebook(name = "照片封面", coverColor = 0xFF426FA3L, coverImageId = coverId)
        repository.saveNotebook(cover)
        repository.saveNotebook(com.heyiki.memoirs.app.journal.Notebook(name = "个人贴纸封面", coverStickerId = coverSticker))
        repository.saveNotebook(com.heyiki.memoirs.app.journal.Notebook(name = "内置贴纸封面", coverStickerId = "builtin:cozy-moon@1"))
        val directory = MemoryDirectory()
        val index = BackupArchive(sourceContext, repository, media).exportVolumes(directory)

        val targetContext = testContext()
        val targetMedia = MediaStore(targetContext)
        val targetRepository = MemoryRepository()
        val restoredCount = BackupArchive(targetContext, targetRepository, targetMedia)
            .restoreVolumes(directory, index)
        assertEquals(1, restoredCount)
        val restored = targetRepository.all().single()
        assertNotEquals(original.id, restored.id)
        assertNotEquals(original.pages.single().id, restored.pages.single().id)
        assertEquals(original.date, restored.date)
        val restoredAsset = restored.pages.single().elements.single().assetId
        val restoredCover = targetRepository.allNotebooks().single { it.name == cover.name }
        assertEquals(cover.coverColor, restoredCover.coverColor)
        assertNotEquals(coverId, restoredCover.coverImageId)
        assertNotEquals(restoredAsset, restoredCover.coverImageId)
        assertNotNull(targetMedia.fileFor(requireNotNull(restoredCover.coverImageId)))
        val stickerCover = targetRepository.allNotebooks().single { it.name == "个人贴纸封面" }
        assertNotEquals(coverSticker, stickerCover.coverStickerId)
        assertNotNull(targetMedia.fileFor(requireNotNull(stickerCover.coverStickerId)))
        assertEquals("builtin:cozy-moon@1", targetRepository.allNotebooks().single { it.name == "内置贴纸封面" }.coverStickerId)
        assertNotEquals(assetId, restoredAsset)
        assertNotNull(targetMedia.fileFor(restoredAsset))
        assertEquals(listOf(restoredAsset), targetMedia.listPersonalStickers())

        media.removeSticker(assetId)
        assertTrue(media.listPersonalStickers().isEmpty())
        assertNotNull(media.fileFor(assetId))
        media.collectUnused(setOf(assetId))
        assertNotNull(media.fileFor(assetId))
        media.collectUnused(emptySet())
        assertTrue(media.fileFor(assetId) == null)
    }

    @Test
    fun invalidEntryInVolumeDoesNotChangeExistingJournals() = runBlocking {
        val context = testContext()
        val repository = MemoryRepository()
        val original = Journal.create()
        repository.save(original)
        val archive = BackupArchive(context, repository, MediaStore(context))
        val directory = MemoryDirectory()
        val index = archive.exportVolumes(directory)
        val part = directory.names().single { it.endsWith(".zip") }
        ZipOutputStream(directory.write(part)).use {
            it.putNextEntry(ZipEntry("../escape"))
            it.write(byteArrayOf(1))
            it.closeEntry()
        }
        assertTrue(runCatching { archive.restoreVolumes(directory, index) }.isFailure)
        assertEquals(listOf(original), repository.all())
    }
}
