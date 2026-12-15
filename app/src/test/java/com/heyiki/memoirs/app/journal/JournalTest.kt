package com.heyiki.memoirs.app.journal

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDateTime
import java.time.Instant
import java.time.ZoneId

class JournalTest {
    @Test fun `filter includes exact second boundaries and sorts selected time before creation time`() {
        val morning = Journal.create("2026-12-14", "09:00:01").copy(createdAt = 300)
        val evening = Journal.create("2026-12-14", "19:20:30").copy(createdAt = 100)
        val outside = Journal.create("2026-12-14", "19:20:31")
        val previous = Journal.create("2026-12-13", "23:59:59")
        assertEquals(listOf(evening, morning), filterJournals(
            listOf(morning, outside, previous, evening),
            LocalDateTime.parse("2026-12-14T09:00:01"),
            LocalDateTime.parse("2026-12-14T19:20:30"),
        ))
        assertEquals(listOf(outside, evening, morning, previous), filterJournals(listOf(previous, evening, morning, outside)))
    }

    @Test fun `old documents retain their date and derive time and font size without migration`() {
        val json = """{"id":"old","date":"2026-11-02","createdAt":0,"lastPageId":"p","pages":[{"id":"p","elements":[{"kind":"TEXT","text":"old","pose":{"width":1080}}]}]}"""
        val old = JournalJson.decodeFromString<Journal>(json)
        assertEquals("2026-11-02", old.date)
        assertEquals("daily", old.notebookId)
        assertEquals("system", old.pages.single().elements.single().fontAssetId)
        assertEquals(Instant.EPOCH.atZone(ZoneId.systemDefault()).toLocalTime().format(RECORD_TIME), old.time)
        assertEquals(62f, old.pages.single().elements.single().fontSize, .001f)
        assertEquals(old, JournalJson.decodeFromString<Journal>(JournalJson.encodeToString(old)))
    }

    @Test fun `record time survives serialization down to seconds`() {
        val json = """{"id":"record","date":"2026-12-14","time":"09:08:07","createdAt":0,"lastPageId":"page","pages":[{"id":"page"}]}"""
        val restored = JournalJson.decodeFromString<Journal>(json)
        val encoded = JournalJson.parseToJsonElement(JournalJson.encodeToString(restored)).jsonObject
        assertEquals("09:08:07", encoded.getValue("time").jsonPrimitive.content)
    }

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
