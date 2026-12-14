package com.example.memoirs.journal

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

const val PAPER_WIDTH = 1000f
const val PAPER_HEIGHT = 1414f

fun newId(): String = UUID.randomUUID().toString()

val JournalJson = Json { encodeDefaults = true }

@Serializable
data class Journal(
    val id: String = newId(),
    val date: String = LocalDate.now().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    val isDraft: Boolean = true,
    val lastPageId: String,
    val pages: List<PaperPage>,
) {
    companion object {
        fun create(date: String = LocalDate.now().toString()): Journal {
            val page = PaperPage()
            return Journal(date = date, lastPageId = page.id, pages = listOf(page))
        }
    }
}

@Serializable
data class PaperPage(
    val id: String = newId(),
    val paperAssetId: String = "grid@1",
    val elements: List<PaperElement> = emptyList(),
    val strokes: List<InkStroke> = emptyList(),
)

@Serializable
enum class ElementKind { TEXT, IMAGE, STICKER }

@Serializable
data class Pose(
    val x: Float = 500f,
    val y: Float = 500f,
    val width: Float = 400f,
    val height: Float = 200f,
    val rotation: Float = 0f,
)

@Serializable
data class PaperElement(
    val id: String = newId(),
    val kind: ElementKind,
    val text: String = "",
    val assetId: String = "",
    val pose: Pose = Pose(),
)

@Serializable
data class PaperPoint(val x: Float, val y: Float)

@Serializable
data class InkStroke(
    val id: String = newId(),
    val points: List<PaperPoint>,
    val color: Long = 0xFF334155,
    val width: Float = 5f,
)
