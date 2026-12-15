package com.heyiki.memoirs.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore as AndroidMediaStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import com.heyiki.memoirs.app.journal.Journal
import com.heyiki.memoirs.app.journal.JournalRepository
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.journal.PaperPage
import com.heyiki.memoirs.app.journal.ElementKind
import com.heyiki.memoirs.app.journal.Pose
import com.heyiki.memoirs.app.media.MediaStore
import com.heyiki.memoirs.app.media.JournalPicturesFolder
import com.heyiki.memoirs.app.media.illustratedStickers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class JournalFlowTest {
    @get:Rule val compose = createComposeRule()

    @SdkSuppress(minSdkVersion = 29)
    @Test fun recordMenuPreviewsBeforeSavingEachPageAsAPng() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = context.contentResolver
        val collection = AndroidMediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val entry = Journal.create("1997-04-07").let { it.copy(pages = it.pages + PaperPage(paperAssetId = "pink@1")) }
        fun exportedFiles(): List<Uri> {
            val id = AndroidMediaStore.Images.Media._ID
            val name = AndroidMediaStore.Images.Media.DISPLAY_NAME
            val path = AndroidMediaStore.Images.Media.RELATIVE_PATH
            return resolver.query(collection, arrayOf(id),
                "$name LIKE ? AND $path = ?", arrayOf("拾光手记-${entry.date}-%", "$JournalPicturesFolder/"), "$name ASC")
                ?.use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0)))
                    }
                }.orEmpty()
        }

        val previousFiles = exportedFiles().toSet()
        val repository = MemoryRepository().also { it.rows.value = listOf(entry) }
        try {
            compose.setContent {
                val state = androidx.compose.runtime.remember { JournalAppState(repository) }
                JournalTheme { JournalApp(state, MediaStore(context)) }
            }
            compose.onNodeWithContentDescription("查看全部").performClick()
            compose.onNodeWithContentDescription("手账操作").performClick()
            compose.onNodeWithText("删除手账").assertExists()
            compose.onNodeWithText("生成图片").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("第 1 页图片预览").fetchSemanticsNodes().size == 1 }
            assertEquals(previousFiles, exportedFiles().toSet())
            compose.onNodeWithText("关闭").performClick()
            compose.onNodeWithText("图片预览").assertDoesNotExist()
            assertEquals(previousFiles, exportedFiles().toSet())

            compose.onNodeWithContentDescription("手账操作").performClick()
            compose.onNodeWithText("生成图片").performClick()
            compose.onNodeWithContentDescription("下一张").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("第 2 页图片预览").fetchSemanticsNodes().size == 1 }
            assertEquals(previousFiles, exportedFiles().toSet())
            compose.onNodeWithText("保存图片").performClick()
            compose.waitUntil(10_000) {
                exportedFiles().count { it !in previousFiles } >= 2
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("图片预览").fetchSemanticsNodes().isEmpty() }
            val files = exportedFiles().filterNot { it in previousFiles }
            assertEquals(2, files.size)
            val paperColors = files.map { uri ->
                val bitmap = checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) })
                try {
                    assertEquals(1000, bitmap.width)
                    assertEquals(1414, bitmap.height)
                    bitmap.getPixel(20, 20)
                } finally {
                    bitmap.recycle()
                }
            }
            assertEquals(listOf(0xFFFFFFFC.toInt(), 0xFFFFF7F8.toInt()), paperColors)
        } finally {
            exportedFiles().filterNot { it in previousFiles }.forEach { resolver.delete(it, null, null) }
        }
    }

    @Test fun notebookStickerCanBeChangedWithoutMovingItsRecords() {
        val repository = MemoryRepository()
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithText("新建本子").performClick()
        compose.onNodeWithTag("notebookName").performTextInput("温暖日记")
        compose.onNodeWithText("选择封面贴纸").performScrollTo().performClick()
        compose.onNodeWithContentDescription("猫爪").performClick()
        compose.onNodeWithText("创建笔记本").performClick()
        compose.waitUntil { repository.notebooks.value.size == 2 }
        val book = repository.notebooks.value.last()
        assertEquals("builtin:paper-paw@1", book.coverStickerId)
        val entry = Journal.create().copy(notebookId = book.id)
        compose.runOnIdle { repository.rows.value = listOf(entry) }

        compose.onNodeWithContentDescription("管理笔记本 温暖日记").performClick()
        compose.onNodeWithText("编辑笔记本").performClick()
        compose.onNodeWithTag("notebookName").performTextReplacement("温暖旅行")
        compose.onNodeWithText("更换封面贴纸").performScrollTo().performClick()
        compose.onNodeWithContentDescription("爱心").performClick()
        compose.onNodeWithText("保存修改").performClick()
        compose.waitUntil { repository.notebooks.value.any { it.name == "温暖旅行" } }
        assertEquals("builtin:paper-heart@1", repository.notebooks.value.single { it.id == book.id }.coverStickerId)
        assertEquals(listOf(entry), repository.rows.value)
        savePreview("notebook-cover-comparison.png", "notebookShelf")
    }

    @Test fun shelfShowsFiveRecentRecordsAndHistoryShowsTheRest() {
        val repository = MemoryRepository()
        val recent = (1..7).map { Journal.create("2026-12-0$it") }
        repository.rows.value = recent
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("日期筛选").assertDoesNotExist()
        // The home list has the shelf, its header, five records and the illustration.
        compose.onNodeWithTag("journalHomeList").performScrollToIndex(6)
        compose.onNodeWithTag("journal-${recent[2].id}").assertExists()
        compose.onNodeWithTag("journal-${recent[1].id}").assertDoesNotExist()
        compose.onNodeWithTag("journalHomeList").performScrollToIndex(7)
        savePreview("recent-shelf-footer.png")
        compose.onNodeWithTag("journalHomeList").performScrollToIndex(1)
        compose.onNodeWithContentDescription("查看全部").performClick()
        compose.onNodeWithContentDescription("日期筛选").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回顶部").assertDoesNotExist()
        savePreview("notebook-timeline.png")
        val oldest = "journal-${recent[0].id}"
        compose.onNodeWithTag("notebookHistoryList").performScrollToNode(hasTestTag(oldest))
        compose.onNodeWithTag(oldest).assertIsDisplayed()
        compose.onNodeWithContentDescription("日期筛选").assertIsDisplayed()
        compose.onNodeWithText("本周").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回顶部").assertIsDisplayed().performClick()
        compose.onNodeWithTag("journal-${recent.last().id}").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回顶部").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回书架").performClick()
        compose.onNodeWithTag("journalHomeList").assertExists()
    }

    @Test fun notebookCanUseACustomColor() {
        val repository = MemoryRepository()
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithText("新建本子").performClick()
        compose.onNodeWithTag("notebookName").performTextInput("自定义封面")
        compose.onNodeWithText("自定义颜色").performClick()
        compose.onNodeWithTag("notebookColor").performTextReplacement("426FA3")
        compose.onNodeWithText("选择封面图片").assertExists()
        compose.onNodeWithText("创建笔记本").performClick()
        compose.waitUntil { repository.notebooks.value.any { it.coverColor == 0xFF426FA3L } }
    }

    @Test fun currentPageCanBeDeletedAndRestored() {
        lateinit var state: JournalAppState
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { create("2026-12-15") } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("删除当前纸页").assertIsNotEnabled()
        compose.onNodeWithContentDescription("添加纸页").performClick()
        val second = compose.runOnIdle { state.page!!.id }
        compose.onNodeWithContentDescription("删除当前纸页").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("删除当前纸页").performClick()
        compose.onNodeWithText("删除纸页").performClick()
        compose.onNodeWithText("1 / 1").assertExists()
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.runOnIdle { assertEquals(second, state.page!!.id) }
    }

    @Test fun newNotebookKeepsItsRecordsSeparateFromExistingOnes() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        repository.rows.value = listOf(Journal.create("2000-01-01"))
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithText("新建本子").performClick()
        compose.onNodeWithTag("notebookName").performTextInput("旅行手记")
        compose.onNodeWithText("创建笔记本").performClick()
        compose.onNodeWithContentDescription("手账操作").assertDoesNotExist()
        compose.onNodeWithContentDescription("写一篇").performClick()
        compose.onNodeWithText("开始记录").performClick()
        compose.waitUntil { state.document != null && state.saved }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onAllNodesWithContentDescription("手账操作").assertCountEquals(1)
        compose.onNodeWithTag("notebook-daily").performClick()
        compose.onNodeWithText("1月1日", substring = true).assertExists()
        savePreview("notebook-shelf-preview.png")
    }

    @Test fun chosenFontPersistsAndUndoRestoresThePreviousFont() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        val element = PaperElement(kind = ElementKind.TEXT, text = "今天也是可爱的一天")
        val original = Journal.create().let { it.copy(pages = listOf(it.pages.single().copy(elements = listOf(element)))) }
        compose.setContent {
            state = androidx.compose.runtime.remember {
                JournalAppState(repository).apply { open(original, false); selectedId = element.id }
            }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("文字").performClick()
        compose.onNodeWithText("字体").performClick()
        compose.onNodeWithText("站酷小薇体").assertExists()
        compose.onNodeWithText("龙藏体").performClick()
        compose.waitUntil { state.saved }
        compose.runOnIdle {
            val json = com.heyiki.memoirs.app.journal.JournalJson.encodeToString(
                Journal.serializer(), repository.rows.value.single())
            assertTrue(json.contains("\"fontAssetId\":\"builtin:longcang@1\""))
        }
        savePreview("happy-font-preview.png")
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.saved && state.page!!.elements.single() == element }
    }

    @Test fun tappingOutsideToolsClosesThemWithoutChangingPaper() {
        lateinit var state: JournalAppState
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { create("2026-12-14") } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithTag("paper").performTouchInput { click(topCenter + Offset(0f, 400f)) }
        compose.onNodeWithText("文字").assertDoesNotExist()
        compose.onNodeWithContentDescription("展开工具台").assertExists()
        compose.runOnIdle { assertTrue(state.page!!.elements.isEmpty() && state.page!!.strokes.isEmpty()) }
    }

    @Test fun paperSamplesSwipeAndApplyWithoutChangingContents() {
        lateinit var state: JournalAppState
        val element = PaperElement(kind = ElementKind.TEXT, text = "Keep this memory")
        val original = Journal.create().let { it.copy(pages = listOf(it.pages.single().copy(elements = listOf(element)))) }
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { open(original, false) } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("更多").performClick()
        compose.onNodeWithText("纸样").performClick()
        compose.onNodeWithTag("paperSamples").performTouchInput { swipeLeft() }
        compose.onNodeWithText("横线纸", substring = true).assertExists()
        savePreview("paper-samples-preview.png", "paperSamples")
        compose.onNodeWithText("使用这张纸").performClick()
        compose.waitUntil { state.page!!.paperAssetId == "line@1" && state.saved }
        compose.runOnIdle { assertEquals(listOf(element), state.page!!.elements) }
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.page!!.paperAssetId == "grid@1" }
    }

    @Test fun detailsUsePlainPagesAndRememberThePageWhenEditing() {
        lateinit var state: JournalAppState
        val original = Journal.create().let { it.copy(pages = it.pages + PaperPage()) }
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { open(original, true) } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("卷页书本").assertDoesNotExist()
        compose.onNodeWithTag("readerPages").performTouchInput { swipeLeft() }
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("继续编辑").performClick()
        compose.runOnIdle { assertEquals(original.pages[1].id, state.page!!.id) }
        compose.onNodeWithTag("paper").assertExists()
    }

    @Test fun inlineEditingSavesOnOutsideTapAndUndoRestoresOriginalText() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        val element = PaperElement(kind = ElementKind.TEXT, text = "An ordinary day",
            pose = Pose(500f, 500f, 540f, 40f))
        val page = PaperPage(elements = listOf(element))
        val journal = Journal(date = "2026-12-14", time = "09:08:07", lastPageId = page.id, pages = listOf(page))
        compose.setContent {
            state = androidx.compose.runtime.remember {
                JournalAppState(repository).apply { open(journal, false); selectedId = element.id }
            }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("文字").performClick()
        compose.onNodeWithText("编辑文字").performClick()
        compose.onNodeWithTag("inlineText").performTextInput("\nA small happy moment")
        savePreview("inline-editor-preview.png")
        compose.onNodeWithTag("paper").performTouchInput { click(centerRight - Offset(30f, 0f)) }
        compose.onNodeWithTag("inlineText").assertDoesNotExist()
        compose.waitUntil { state.saved && repository.rows.value.singleOrNull()?.pages?.single()?.elements?.single()?.text == "An ordinary day\nA small happy moment" }
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.saved && state.page!!.elements.single().text == "An ordinary day" }
        compose.runOnIdle { assertEquals(element, repository.rows.value.single().pages.single().elements.single()) }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        savePreview("floating-tools-preview.png")
    }

    @Test fun referenceStyleHomeShowsRecordsWithoutBookMode() {
        val repository = MemoryRepository()
        repository.notebooks.value += listOf(
            com.heyiki.memoirs.app.journal.Notebook(name = "旅行手记", cover = "sky"),
            com.heyiki.memoirs.app.journal.Notebook(name = "灵感收藏", cover = "sage"),
        )
        val page = PaperPage(paperAssetId = "line@1", elements = listOf(
            PaperElement(kind = ElementKind.TEXT, text = "A little day\nOne page at a time",
                pose = Pose(460f, 300f, 600f, 120f)),
            PaperElement(kind = ElementKind.STICKER, assetId = "builtin:rabbit@1", pose = Pose(680f, 900f, 280f, 280f)),
        ))
        repository.rows.value = listOf(Journal(date = "2026-12-14", time = "09:08:07",
            lastPageId = page.id, pages = listOf(page, PaperPage(paperAssetId = "pink@1"))))
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("翻书视图").assertDoesNotExist()
        compose.onNodeWithContentDescription("手账操作").assertExists()
        savePreview("reference-home-preview.png")
        compose.onNodeWithTag("journalHomeList").performScrollToIndex(3)
        savePreview("home-footer-preview.png")
    }

    @Test fun illustratedStickerCanBePlacedOnThePage() {
        lateinit var state: JournalAppState
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { create("2026-12-14") } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        savePreview("illustrated-stickers-preview.png", "illustratedStickers")
        compose.onNodeWithContentDescription("晚安月亮").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("builtin:cozy-moon@1", state.page!!.elements.single().assetId)
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithContentDescription("粉色碎花胶带").performScrollTo().performClick()
        compose.runOnIdle {
            val tape = state.page!!.elements.last()
            assertEquals("builtin:journal-tape_pink@1", tape.assetId)
            assertTrue(tape.pose.width > tape.pose.height * 2f)
        }
        compose.onNodeWithTag("paper").assertExists()
    }

    @Test fun everyBuiltInStickerHasFullSizeTransparentArt() {
        val media = MediaStore(ApplicationProvider.getApplicationContext())
        assertEquals(30, illustratedStickers.size)
        for (id in illustratedStickers.keys) {
            val art = checkNotNull(media.illustratedSticker(id)) { id }
            assertEquals(id, 1024, maxOf(art.width, art.height))
            assertTrue(id, art.hasAlpha())
            assertEquals(id, 0, android.graphics.Color.alpha(art.getPixel(0, 0)))
        }
        val tape = checkNotNull(media.illustratedSticker("builtin:journal-tape_pink@1"))
        assertTrue(android.graphics.Color.alpha(tape.getPixel(tape.width / 2, tape.height / 2)) in 1..254)
    }

    @Test fun selectedPhotoAndStickerCanBeDeletedAndRestoredWithoutOpeningTools() {
        val photo = PaperElement(kind = ElementKind.IMAGE, pose = Pose(500f, 707f, 250f, 220f))
        val sticker = PaperElement(kind = ElementKind.STICKER, assetId = "builtin:paper-cat@1", pose = photo.pose)
        val entry = Journal.create().let { it.copy(pages = listOf(it.pages.single().copy(elements = listOf(photo, sticker)))) }
        lateinit var state: JournalAppState
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { open(entry, false) } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        val delete = compose.onNodeWithContentDescription("删除选中内容")
        val undo = compose.onNodeWithContentDescription("撤销")
        delete.assertDoesNotExist()
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        delete.assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(photo), state.page!!.elements) }
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        delete.assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(state.page!!.elements.isEmpty()) }
        undo.performClick()
        compose.runOnIdle { assertEquals(listOf(photo), state.page!!.elements) }
        undo.performClick()
        compose.runOnIdle { assertEquals(listOf(photo, sticker), state.page!!.elements) }
        undo.assertIsNotEnabled()
    }

    @Test fun floatingToolsCollapseWithoutClosingTheCanvas() {
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(MemoryRepository()).apply { create("2026-12-14") } }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("文字").assertExists()
        compose.onNodeWithContentDescription("收起工具台").performClick()
        compose.onNodeWithText("文字").assertDoesNotExist()
        compose.onNodeWithTag("paper").assertExists()
        compose.onNodeWithContentDescription("展开工具台").assertExists()
    }

    @Test fun sideHandleReflowsTextAndUndoRestoresWidth() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        val element = PaperElement(kind = ElementKind.TEXT, text = "A longer line with words that wrap after narrowing",
            pose = Pose(500f, 600f, 540f, 30f))
        val page = PaperPage(elements = listOf(element))
        val journal = Journal(lastPageId = page.id, pages = listOf(page))
        compose.setContent {
            state = androidx.compose.runtime.remember {
                JournalAppState(repository).apply { open(journal, false); selectedId = element.id }
            }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithTag("paper").performTouchInput {
            val scale = minOf(width / 1000f, height / 1414f) * .92f
            val origin = Offset((width - 1000f * scale) / 2, (height - 1414f * scale) / 2)
            swipe(origin + Offset(770f, 600f) * scale, origin + Offset(420f, 600f) * scale, 600)
        }
        compose.waitUntil { state.page!!.elements.single().pose.width < 300f && state.saved }
        compose.runOnIdle {
            val resized = repository.rows.value.single().pages.single().elements.single()
            assertEquals(31f, resized.fontSize, .01f)
            assertTrue(resized.pose.height > 30f)
            assertEquals(element.text, resized.text)
        }
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.page!!.elements.single().pose.width == 540f }
        compose.runOnIdle { assertEquals(element, state.page!!.elements.single()) }
    }

    @Test fun calendarFiltersTheWholeDayAndCreatesWithoutTimeControls() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        val today = java.time.LocalDate.now()
        val first = Journal.create(today.toString(), "00:00:00")
        val last = Journal.create(today.toString(), "23:59:59")
        val yesterday = Journal.create(today.minusDays(1).toString(), "12:00:00")
        repository.rows.value = listOf(first, last, yesterday)
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("查看全部").performClick()
        compose.onNodeWithContentDescription("日期筛选").performClick()
        compose.onNodeWithTag("monthCalendar").assertExists()
        compose.onNodeWithTag("calendarYearToggle").performClick()
        compose.onNodeWithText("${today.year - 1}年").performClick()
        compose.onNodeWithContentDescription(today.minusYears(1).toString()).assertExists()
        compose.onNodeWithTag("calendarYearToggle").performClick()
        savePreview("year-picker-preview.png", "calendarDialog")
        compose.onNodeWithText("${today.year}年").performClick()
        compose.onNodeWithText("秒").assertDoesNotExist()
        compose.onNodeWithContentDescription(today.toString()).performClick()
        savePreview("calendar-preview.png", "calendarDialog")
        compose.onNodeWithText("确定").performClick()
        compose.runOnIdle {
            assertEquals(today.atStartOfDay().toString(), state.homeFilterStart)
            assertEquals(today.atTime(23, 59, 59).toString(), state.homeFilterEnd)
        }
        compose.onNodeWithTag("journal-${last.id}").assertExists()
        compose.onNodeWithTag("journal-${yesterday.id}").assertDoesNotExist()
        compose.onNodeWithText("清除筛选").performClick()
        compose.onNodeWithContentDescription("写一篇").performClick()
        compose.onNodeWithText("选择时间").assertDoesNotExist()
        compose.onNodeWithTag("calendarYearToggle").performClick()
        compose.onNodeWithText("${today.year - 1}年").performClick()
        compose.onNodeWithContentDescription("上个月").performClick()
        val chosen = today.minusYears(1).minusMonths(1).withDayOfMonth(1)
        compose.onNodeWithContentDescription(chosen.toString()).performClick()
        compose.onNodeWithText("开始记录").performClick()
        compose.waitUntil { state.document != null && state.saved }
        compose.runOnIdle {
            assertEquals(chosen.toString(), state.document!!.date)
            assertEquals(4, repository.rows.value.size)
        }
    }

    @Test fun deletionRequiresConfirmationAndCanBeUndone() {
        val repository = MemoryRepository()
        val journal = Journal.create("2026-12-14")
        repository.rows.value = listOf(journal)
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("手账操作").performClick()
        compose.onNodeWithText("删除手账").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(listOf(journal), repository.rows.value) }
        compose.onNodeWithContentDescription("手账操作").performClick()
        compose.onNodeWithText("删除手账").performClick()
        compose.onNodeWithText("确认删除").performClick()
        compose.onNodeWithText("撤销").performClick()
        compose.onNodeWithContentDescription("手账操作").assertExists()
        compose.runOnIdle { assertEquals(listOf(journal), repository.rows.value) }
    }

    @Test fun deletingNotebookRequiresConfirmationAndKeepsOtherNotebooks() {
        val repository = MemoryRepository()
        val book = com.heyiki.memoirs.app.journal.Notebook(name = "旅行手记")
        repository.notebooks.value += book
        val original = Journal.create("2026-12-14")
        repository.rows.value = listOf(original, Journal.create().copy(notebookId = book.id))
        compose.setContent {
            val state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithContentDescription("管理笔记本 旅行手记").performClick()
        compose.onNodeWithText("删除笔记本").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(2, repository.rows.value.size) }
        compose.onNodeWithContentDescription("管理笔记本 旅行手记").performClick()
        compose.onNodeWithText("删除笔记本").performClick()
        compose.onNodeWithText("确认删除").performClick()
        compose.waitUntil { repository.notebooks.value.none { it.id == book.id } }
        compose.runOnIdle { assertEquals(listOf(original), repository.rows.value) }
        compose.onNodeWithContentDescription("手账操作").assertExists()
    }

    @Test fun textInkPagingAndReadingWorkTogether() {
        lateinit var state: JournalAppState
        val repository = MemoryRepository()
        compose.setContent {
            state = androidx.compose.runtime.remember { JournalAppState(repository) }
            JournalTheme { JournalApp(state, MediaStore(ApplicationProvider.getApplicationContext())) }
        }
        compose.onNodeWithText("写第一篇").performClick()
        compose.onNodeWithText("开始记录").performClick()
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("文字").performClick()
        compose.onNodeWithText("添加文字").performClick()
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        compose.onNodeWithText("写下来").assertDoesNotExist()
        compose.onNodeWithTag("inlineText").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("A quiet day")
        compose.onNodeWithContentDescription("结束输入").performClick()
        compose.waitUntil { state.page?.elements?.singleOrNull()?.text == "A quiet day" }
        compose.onNodeWithContentDescription("添加纸页").performClick()
        compose.waitUntil { state.document?.pages?.size == 2 && state.saved }
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("更多").performClick()
        compose.onNodeWithText("画笔").performClick()
        compose.onNodeWithTag("paper").performTouchInput {
            swipe(center - Offset(80f, 0f), center + Offset(80f, 0f), 500)
        }
        compose.waitUntil { state.page?.strokes?.size == 1 }
        compose.onNodeWithContentDescription("展开工具台").performClick()
        compose.onNodeWithText("橡皮").performClick()
        compose.onNodeWithTag("paper").performTouchInput { click(center) }
        compose.waitUntil { state.page?.strokes?.isEmpty() == true }
        compose.onNodeWithContentDescription("撤销").performClick()
        compose.waitUntil { state.page?.strokes?.size == 1 }
        compose.onNodeWithText("保存").performClick()
        compose.waitUntil { state.reading && state.saved }
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithTag("readerPages").performTouchInput { swipeRight() }
        compose.waitUntil { state.document?.lastPageId == state.document?.pages?.first()?.id }
        compose.onNodeWithText("1 / 2").assertExists()
        compose.runOnIdle {
            assertEquals("A quiet day", state.document!!.pages.first().elements.single().text)
            assertFalse(repository.rows.value.single().isDraft)
        }
    }

    private class MemoryRepository : JournalRepository {
        val notebooks = MutableStateFlow(listOf(com.heyiki.memoirs.app.journal.Notebook.Default))
        override fun observeNotebooks() = notebooks
        override suspend fun allNotebooks() = notebooks.value
        override suspend fun saveNotebook(notebook: com.heyiki.memoirs.app.journal.Notebook) {
            val index = notebooks.value.indexOfFirst { it.id == notebook.id }
            notebooks.value = if (index < 0) notebooks.value + notebook
                else notebooks.value.mapIndexed { i, old -> if (i == index) notebook else old }
        }
        override suspend fun deleteNotebook(id: String) {
            notebooks.value = notebooks.value.filterNot { it.id == id }
            rows.value = rows.value.filterNot { it.notebookId == id }
        }
        val rows = MutableStateFlow<List<Journal>>(emptyList())
        override fun observeEntries() = rows
        override suspend fun load(id: String) = rows.value.find { it.id == id }
        override suspend fun all() = rows.value
        override suspend fun save(journal: Journal) {
            rows.value = rows.value.filterNot { it.id == journal.id } + journal
        }
        override suspend fun delete(id: String) { rows.value = rows.value.filterNot { it.id == id } }
        override suspend fun hasRestoredBackup(id: String) = false
        override suspend fun importAll(journals: List<Journal>, notebooks: List<com.heyiki.memoirs.app.journal.Notebook>, backupId: String?) {
            notebooks.forEach { saveNotebook(it) }; journals.forEach { save(it) }
        }
    }

    private fun savePreview(name: String, tag: String? = null) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        node.captureToImage().asAndroidBitmap().let { bitmap ->
            java.io.File(context.cacheDir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
