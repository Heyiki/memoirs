package com.example.memoirs.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.memoirs.journal.ElementKind
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.JournalRepository
import com.example.memoirs.journal.PaperElement
import com.example.memoirs.journal.PaperPage
import com.example.memoirs.journal.PaperPoint
import com.example.memoirs.journal.Pose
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
    private val history = mutableListOf<Journal>()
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
        document = journal
        reading = read
        selectedId = null
        history.clear()
        undoCount = 0
        saved = true
    }

    fun create(date: String) {
        open(Journal.create(date), false)
        save()
    }

    fun checkpoint() {
        document?.let {
            if (history.lastOrNull() != it) {
                history.add(it)
                if (history.size > 80) history.removeAt(0)
            }
        }
        undoCount = history.size
    }

    fun undo() {
        if (history.isEmpty()) return
        document = history.removeAt(history.lastIndex)
        undoCount = history.size
        selectedId = null
        save()
    }

    fun updatePage(page: PaperPage, persist: Boolean = true) {
        document = document?.let { it.copy(pages = it.pages.map { item -> if (item.id == page.id) page else item }) }
        if (persist) save()
    }

    fun pageIndex(index: Int) {
        val value = document ?: return
        value.pages.getOrNull(index)?.let {
            document = value.copy(lastPageId = it.id)
            selectedId = null
            save()
        }
    }

    fun addPage() {
        val value = document ?: return
        checkpoint()
        val page = PaperPage()
        document = value.copy(lastPageId = page.id, pages = value.pages + page)
        selectedId = null
        save()
    }

    fun addText(point: PaperPoint): String {
        val page = page ?: error("没有打开的纸页")
        checkpoint()
        val element = PaperElement(kind = ElementKind.TEXT, pose = Pose(point.x, point.y, 540f, 180f))
        updatePage(page.copy(elements = page.elements + element))
        selectedId = element.id
        return element.id
    }

    fun editText(id: String, text: String, height: Float? = null) {
        val page = page ?: return
        updatePage(page.copy(elements = page.elements.map {
            if (it.id == id) {
                val pose = height?.let { measured ->
                    it.pose.copy(height = measured, y = it.pose.y - it.pose.height / 2 + measured / 2)
                } ?: it.pose
                it.copy(text = text, pose = pose)
            } else it
        }))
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
        checkpoint()
        updatePage(page.copy(elements = page.elements.filterNot { it.id == selectedId }))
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
