package com.heyiki.memoirs.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.journal.PaperPage
import com.heyiki.memoirs.app.journal.PaperPoint
import com.heyiki.memoirs.app.journal.Pose
import com.heyiki.memoirs.app.journal.RECORD_TIME
import com.heyiki.memoirs.app.journal.Notebook
import com.heyiki.memoirs.app.journal.notebookColorRange
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

class JournalAppState(val repository: JournalRepository) : ViewModel() {
    var document by mutableStateOf<Journal?>(null)
        private set
    var reading by mutableStateOf(false)
    var selectedId by mutableStateOf<String?>(null)
    var saveError by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf(true)
        private set
    var undoCount by mutableStateOf(0)
        private set
    var homeFilterStart by mutableStateOf<String?>(null)
    var homeFilterEnd by mutableStateOf<String?>(null)
    var notebookHistory by mutableStateOf(false)
    var deletedJournal by mutableStateOf<Journal?>(null)
        private set
    var homeError by mutableStateOf<String?>(null)
    var notebookId by mutableStateOf("daily")
        private set

    fun selectNotebook(id: String) {
        notebookId = id
        homeFilterStart = null
        homeFilterEnd = null
    }

    fun saveNotebook(draft: Notebook, creating: Boolean, importCover: suspend () -> String? = { draft.coverImageId }) {
        val trimmed = draft.name.trim()
        if (trimmed.isEmpty() || trimmed.length > 24 || draft.cover !in Notebook.covers ||
            (draft.coverColor != null && draft.coverColor !in notebookColorRange) || draft.id == Notebook.Default.id) return
        viewModelScope.launch {
            try {
                homeError = null
                val notebook = draft.copy(name = trimmed, coverImageId = importCover())
                repository.saveNotebook(notebook)
                if (creating) selectNotebook(notebook.id)
            } catch (error: Exception) { homeError = error.localizedMessage ?: "笔记本保存失败" }
        }
    }

    fun deleteNotebook(id: String) {
        if (id == "daily") return
        viewModelScope.launch {
            try {
                repository.deleteNotebook(id)
                if (notebookId == id) selectNotebook("daily")
                if (deletedJournal?.notebookId == id) deletedJournal = null
            } catch (error: Exception) { homeError = error.localizedMessage ?: "笔记本删除失败，请重试" }
        }
    }

    fun deleteJournal(journal: Journal) {
        viewModelScope.launch {
            try {
                repository.delete(journal.id)
                deletedJournal = journal
            } catch (error: Exception) { homeError = error.localizedMessage ?: "删除失败，请重试" }
        }
    }

    fun undoDeletion(journal: Journal) {
        viewModelScope.launch {
            try {
                repository.save(journal)
                clearDeletion(journal.id)
            } catch (error: Exception) { homeError = error.localizedMessage ?: "撤销失败，请重试" }
        }
    }

    fun clearDeletion(id: String) {
        if (deletedJournal?.id == id) deletedJournal = null
    }
    private val history = mutableListOf<Journal>()
    private var beforeEdit: Journal? = null
    private data class Write(
        val journal: Journal,
        val closeAfter: Boolean = false,
        val readAfter: Boolean = false,
    )
    private val writes = Channel<Write>(Channel.UNLIMITED)
    private var lastSaved: Journal? = null

    init {
        viewModelScope.launch {
            for (write in writes) {
                val snapshot = write.journal
                try {
                    repository.save(snapshot)
                    lastSaved = snapshot
                    if (document == snapshot) {
                        saveError = null
                        saved = true
                        if (write.readAfter) reading = true
                        if (write.closeAfter) {
                            document = null
                            selectedId = null
                            history.clear()
                            beforeEdit = null
                            undoCount = 0
                        }
                    }
                } catch (error: Exception) {
                    saveError = error.localizedMessage ?: "保存失败，请重试"
                    saved = false
                }
            }
        }
    }

    val page: PaperPage?
        get() = document?.let { journal -> journal.pages.firstOrNull { it.id == journal.lastPageId } ?: journal.pages.first() }

    fun open(journal: Journal, read: Boolean) {
        notebookId = journal.notebookId
        document = journal
        reading = read
        selectedId = null
        history.clear()
        beforeEdit = null
        undoCount = 0
        saved = true
    }

    fun create(date: String, time: String = LocalTime.now().format(RECORD_TIME)) {
        open(Journal.create(date, time).copy(notebookId = notebookId), false)
        save()
    }

    fun checkpoint() {
        discardUnchangedEdits()
        beforeEdit = document
    }

    private fun applyEdit(next: Journal) {
        if (next == document) return
        beforeEdit?.let { snapshot ->
            history.add(snapshot)
            if (history.size > 80) history.removeAt(0)
        }
        beforeEdit = null
        document = next
        updateUndoCount()
    }

    private fun updateUndoCount() {
        val pages = document?.pages
        undoCount = history.indexOfLast { it.pages != pages } + 1
    }

    private fun discardUnchangedEdits() {
        // Keep the starting snapshot until the gesture ends or a new action starts.
        while (history.size > undoCount) history.removeAt(history.lastIndex)
    }

    fun undo() {
        val current = document ?: return
        beforeEdit = null
        discardUnchangedEdits()
        if (history.isEmpty()) return
        document = history.removeAt(history.lastIndex).copy(isDraft = current.isDraft)
        updateUndoCount()
        selectedId = null
        save()
    }

    fun updatePage(page: PaperPage, persist: Boolean = true) {
        document?.let { applyEdit(it.copy(pages = it.pages.map { item -> if (item.id == page.id) page else item })) }
        if (persist) save()
    }

    fun pageIndex(index: Int) {
        val value = document ?: return
        value.pages.getOrNull(index)?.let {
            beforeEdit = null
            document = value.copy(lastPageId = it.id)
            selectedId = null
            save()
        }
    }

    fun addPage() {
        val value = document ?: return
        checkpoint()
        val page = PaperPage()
        applyEdit(value.copy(lastPageId = page.id, pages = value.pages + page))
        selectedId = null
        save()
    }

    fun deletePage() {
        val value = document ?: return
        if (value.pages.size < 2) return
        val index = value.pages.indexOfFirst { it.id == value.lastPageId }
        if (index < 0) return
        checkpoint()
        val pages = value.pages.filterIndexed { i, _ -> i != index }
        applyEdit(value.copy(pages = pages, lastPageId = pages[index.coerceAtMost(pages.lastIndex)].id))
        selectedId = null
        save()
    }

    fun addText(point: PaperPoint, fontAssetId: String = "builtin:kuaile@1"): String {
        val page = page ?: error("没有打开的纸页")
        checkpoint()
        val element = PaperElement(kind = ElementKind.TEXT, pose = Pose(point.x, point.y, 540f, 180f), fontAssetId = fontAssetId)
        updatePage(page.copy(elements = page.elements + element))
        selectedId = element.id
        return element.id
    }

    fun editText(id: String, text: String, height: Float? = null, persist: Boolean = true, fontAssetId: String? = null) {
        val page = page ?: return
        updatePage(page.copy(elements = page.elements.map {
            if (it.id == id) {
                val pose = height?.let { measured ->
                    val delta = (measured - it.pose.height) / 2
                    val angle = Math.toRadians(it.pose.rotation.toDouble())
                    it.pose.copy(height = measured,
                        x = it.pose.x - (delta * sin(angle)).toFloat(),
                        y = it.pose.y + (delta * cos(angle)).toFloat())
                } ?: it.pose
                it.copy(text = text, pose = pose, fontAssetId = fontAssetId ?: it.fontAssetId)
            } else it
        }), persist = persist)
    }

    fun addImage(id: String, sticker: Boolean, ratio: Float = 1f) {
        val page = page ?: return
        checkpoint()
        val element = PaperElement(
            kind = if (sticker) ElementKind.STICKER else ElementKind.IMAGE,
            assetId = id,
            pose = Pose(500f, 600f, if (sticker) 220f else 540f, (if (sticker) 220f else 540f) / ratio.coerceAtLeast(.05f)),
        )
        selectedId = element.id
        updatePage(page.copy(elements = page.elements + element))
    }

    fun removeSelected() {
        val page = page ?: return
        val id = selectedId ?: return
        if (page.elements.none { it.id == id }) return
        checkpoint()
        updatePage(page.copy(elements = page.elements.filterNot { it.id == id }))
        selectedId = null
    }

    fun moveLayer(front: Boolean) {
        val page = page ?: return
        val item = page.elements.firstOrNull { it.id == selectedId } ?: return
        checkpoint()
        val rest = page.elements.filterNot { it.id == item.id }
        updatePage(page.copy(elements = if (front) rest + item else listOf(item) + rest))
    }

    fun changePaper(id: String) {
        val page = page ?: return
        checkpoint()
        updatePage(page.copy(paperAssetId = id))
    }

    fun finish() {
        document = document?.copy(isDraft = false)
        document?.let {
            saved = false
            writes.trySend(Write(it, readAfter = true))
        }
    }

    fun save() {
        document?.let {
            saved = lastSaved == it
            writes.trySend(Write(it))
        }
    }

    fun home() {
        document?.let { writes.trySend(Write(it, closeAfter = true)) }
    }
}
