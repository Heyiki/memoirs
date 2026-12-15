package com.heyiki.memoirs.app.ui

import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.PaperPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JournalAppStateTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun undoRestoresFirstPageWithoutTouchingSecond() = runTest(dispatcher) {
        val state = JournalAppState(FakeRepository())
        state.create("2026-12-14")
        val first = state.page!!.id
        state.addPage()
        val second = state.page!!.id
        state.addText(PaperPoint(200f, 200f))
        val secondBefore = state.page!!
        state.pageIndex(0)
        state.addText(PaperPoint(300f, 300f))
        state.undo()
        assertEquals(first, state.page!!.id)
        assertTrue(state.page!!.elements.isEmpty())
        assertEquals(secondBefore, state.document!!.pages.single { it.id == second })
        advanceUntilIdle()
    }

    @Test fun undoSkipsNoOpAndWalksBackThroughEditsOnDifferentPages() = runTest(dispatcher) {
        val state = JournalAppState(FakeRepository())
        state.create("2026-12-14")
        val first = state.page!!.id
        state.addImage("photo", sticker = false)
        state.addPage()
        val second = state.page!!.id
        state.addImage("sticker", sticker = true)
        state.removeSelected()
        state.checkpoint()
        state.updatePage(state.page!!)
        assertEquals(4, state.undoCount)
        state.pageIndex(0)

        state.undo()
        assertEquals(second, state.page!!.id)
        assertEquals("sticker", state.page!!.elements.single().assetId)
        state.undo()
        assertTrue(state.page!!.elements.isEmpty())
        state.undo()
        assertEquals(first, state.page!!.id)
        assertEquals("photo", state.page!!.elements.single().assetId)
        state.undo()
        assertTrue(state.page!!.elements.isEmpty())
        assertEquals(0, state.undoCount)
        advanceUntilIdle()
    }

    @Test fun gestureReturningToItsStartingPointDoesNotConsumeAnUndoStep() = runTest(dispatcher) {
        val state = JournalAppState(FakeRepository())
        state.create("2026-12-14")
        state.addText(PaperPoint(300f, 300f))
        val original = state.page!!
        val item = original.elements.single()
        fun moveTo(x: Float) = state.updatePage(original.copy(elements = listOf(item.copy(pose = item.pose.copy(x = x)))), false)
        state.checkpoint()
        moveTo(400f)
        moveTo(300f)
        assertEquals(1, state.undoCount)
        moveTo(500f)
        assertEquals(2, state.undoCount)
        state.undo()
        assertEquals(original, state.page)
        advanceUntilIdle()
    }

    @Test fun failedSaveKeepsDocumentAndRetryThenNavigatesHome() = runTest(dispatcher) {
        val repository = FakeRepository()
        val state = JournalAppState(repository)
        repository.fail = true
        state.create("2026-12-14")
        state.home()
        advanceUntilIdle()
        assertNotNull(state.document)
        assertNotNull(state.saveError)
        repository.fail = false
        state.home()
        advanceUntilIdle()
        assertNull(state.document)
        assertEquals(1, repository.rows.value.size)
    }

    @Test fun finishingWaitsForSuccessfulSaveBeforeReading() = runTest(dispatcher) {
        val repository = FakeRepository()
        val state = JournalAppState(repository)
        state.create("2026-12-14")
        advanceUntilIdle()
        repository.fail = true
        state.finish()
        advanceUntilIdle()
        assertFalse(state.reading)
        assertNotNull(state.saveError)
        assertNotNull(state.document)
        repository.fail = false
        state.finish()
        advanceUntilIdle()
        assertTrue(state.reading)
        assertNull(state.saveError)
        assertFalse(repository.rows.value.single().isDraft)
    }

    @Test fun measuredTextKeepsItsTopEdgeAndFullContent() = runTest(dispatcher) {
        val state = JournalAppState(FakeRepository())
        state.create("2026-12-14")
        val id = state.addText(PaperPoint(300f, 300f))
        val before = state.page!!.elements.single().pose
        state.editText(id, "one\ntwo\nthree", 300f)
        val after = state.page!!.elements.single()
        assertEquals(before.y - before.height / 2, after.pose.y - after.pose.height / 2)
        assertEquals(300f, after.pose.height)
        assertEquals("one\ntwo\nthree", after.text)
        advanceUntilIdle()
    }

    private class FakeRepository : JournalRepository {
        val notebooks = MutableStateFlow(listOf(com.heyiki.memoirs.app.journal.Notebook.Default))
        override fun observeNotebooks() = notebooks
        override suspend fun allNotebooks() = notebooks.value
        override suspend fun saveNotebook(notebook: com.heyiki.memoirs.app.journal.Notebook) { notebooks.value += notebook }
        override suspend fun deleteNotebook(id: String) {
            notebooks.value = notebooks.value.filterNot { it.id == id }
            rows.value = rows.value.filterNot { it.notebookId == id }
        }
        val rows = MutableStateFlow<List<Journal>>(emptyList())
        var fail = false
        override fun observeEntries() = rows
        override suspend fun load(id: String) = rows.value.firstOrNull { it.id == id }
        override suspend fun all() = rows.value
        override suspend fun save(journal: Journal) {
            check(!fail) { "Disk full" }
            rows.value = rows.value.filterNot { it.id == journal.id } + journal
        }
        override suspend fun delete(id: String) { rows.value = rows.value.filterNot { it.id == id } }
        override suspend fun hasRestoredBackup(id: String) = false
        override suspend fun importAll(journals: List<Journal>, notebooks: List<com.heyiki.memoirs.app.journal.Notebook>, backupId: String?) {
            notebooks.forEach { saveNotebook(it) }; journals.forEach { save(it) }
        }
    }
}
