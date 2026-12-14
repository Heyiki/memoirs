package com.example.memoirs.backup

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.memoirs.journal.ElementKind
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.JournalRepository
import com.example.memoirs.journal.PaperElement
import com.example.memoirs.media.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupArchiveTest {
    private class MemoryRepository : JournalRepository {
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
        override suspend fun importAll(journals: List<Journal>) {
            entries.value += journals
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
        assertTrue(source.delete())
        assertNotNull(media.fileFor(assetId))
        val base = Journal.create("2026-12-14")
        val original = base.copy(pages = listOf(base.pages.single().copy(
            elements = listOf(PaperElement(kind = ElementKind.IMAGE, assetId = assetId)),
        )))
        val repository = MemoryRepository()
        repository.save(original)
        val output = ByteArrayOutputStream()
        BackupArchive(sourceContext, repository, media).export(output)

        val targetContext = testContext()
        val targetMedia = MediaStore(targetContext)
        val targetRepository = MemoryRepository()
        val restoredCount = BackupArchive(targetContext, targetRepository, targetMedia)
            .restore(ByteArrayInputStream(output.toByteArray()))
        assertEquals(1, restoredCount)
        val restored = targetRepository.all().single()
        assertNotEquals(original.id, restored.id)
        assertNotEquals(original.pages.single().id, restored.pages.single().id)
        assertEquals(original.date, restored.date)
        val restoredAsset = restored.pages.single().elements.single().assetId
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
    fun maliciousArchiveDoesNotChangeExistingJournals() = runBlocking {
        val context = testContext()
        val repository = MemoryRepository()
        val original = Journal.create()
        repository.save(original)
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use {
                it.putNextEntry(ZipEntry("../escape"))
                it.write(byteArrayOf(1))
                it.closeEntry()
            }
        }.toByteArray()
        var failed = false
        try {
            BackupArchive(context, repository, MediaStore(context))
                .restore(ByteArrayInputStream(bytes))
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(listOf(original), repository.all())
    }
}
