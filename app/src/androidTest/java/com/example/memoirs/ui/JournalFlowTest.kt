package com.example.memoirs.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.memoirs.journal.Journal
import com.example.memoirs.journal.JournalRepository
import com.example.memoirs.media.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class JournalFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun textInkPagingAndReadingWorkTogether() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithText("写第一篇").performClick()
        compose.onNodeWithText("开始记录").performClick()
        compose.onNodeWithContentDescription("文字").performClick()
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        compose.onNode(hasSetTextAction()).performTextInput("A quiet day")
        compose.onNodeWithText("放到纸上").performClick()
        compose.waitUntil { state.page?.elements?.singleOrNull()?.text == "A quiet day" }
        compose.onNodeWithContentDescription("添加纸页").performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("画笔").performClick()
        compose.onNodeWithTag("paper").performTouchInput {
            swipe(center - Offset(80f, 0f), center + Offset(80f, 0f), 500)
        }
        compose.waitUntil { state.page?.strokes?.size == 1 }
        compose.onNodeWithContentDescription("橡皮").performClick()
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        compose.waitUntil { state.page?.strokes?.isEmpty() == true }
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.page?.strokes?.size == 1 }
        compose.onNodeWithText("完成").performClick()
        compose.waitUntil { state.reading && state.saved }
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithTag("paper").performTouchInput { swipeRight() }
        compose.waitUntil { state.document?.lastPageId == state.document?.pages?.first()?.id }
        compose.onNodeWithText("1 / 2").assertExists()
        compose.runOnIdle {
            assertEquals("A quiet day", state.document!!.pages.first().elements.single().text)
            assertFalse(repository.rows.value.single().isDraft)
        }
    }

    private class MemoryRepository : JournalRepository {
        val rows = MutableStateFlow<List<Journal>>(emptyList())
        override fun observeEntries() = rows
        override suspend fun load(id: String) = rows.value.find { it.id == id }
        override suspend fun all() = rows.value
        override suspend fun save(journal: Journal) {
            rows.value = rows.value.filterNot { it.id == journal.id } + journal
        }
        override suspend fun delete(id: String) { rows.value = rows.value.filterNot { it.id == id } }
        override suspend fun importAll(journals: List<Journal>) { journals.forEach { save(it) } }
    }
}
