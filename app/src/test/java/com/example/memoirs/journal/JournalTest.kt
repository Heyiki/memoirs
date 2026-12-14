package com.example.memoirs.journal

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class JournalTest {
    @Test
    fun `new journal points to its first page and uses unique IDs`() {
        val first = Journal.create("2026-12-14")
        val second = Journal.create("2026-12-14")
        assertEquals("2026-12-14", first.date)
        assertEquals(first.pages.single().id, first.lastPageId)
        assertNotEquals(first.id, second.id)
        assertNotEquals(first.pages.single().id, second.pages.single().id)
    }

    @Test
    fun `serialization preserves two pages with editable elements and ink`() {
        val firstPage = PaperPage(elements = listOf(
            PaperElement(
                kind = ElementKind.TEXT,
                text = "今天写了一页\n明天继续",
                pose = Pose(x = 120f, y = 240f, width = 250f, height = 300f, rotation = 37f),
            ),
        ))
        val secondPage = PaperPage(
            paperAssetId = "lined@1",
            elements = listOf(PaperElement(kind = ElementKind.STICKER, assetId = "rabbit@1")),
            strokes = listOf(InkStroke(
                points = listOf(PaperPoint(0f, 0f), PaperPoint(300f, 200f)),
                color = 0xFFAABBCC,
                width = 7f,
            )),
        )
        val journal = Journal(
            date = "2026-12-14",
            lastPageId = secondPage.id,
            pages = listOf(firstPage, secondPage),
        )
        assertEquals(journal, JournalJson.decodeFromString<Journal>(JournalJson.encodeToString(journal)))
    }
}
