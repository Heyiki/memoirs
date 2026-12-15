package com.heyiki.memoirs.app.editor

import com.heyiki.memoirs.app.journal.InkStroke
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.journal.PaperPoint
import com.heyiki.memoirs.app.journal.Pose
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

const val PAPER_WIDTH = 1000f
const val PAPER_HEIGHT = 1414f

fun Pose.local(point: PaperPoint): PaperPoint {
    val angle = Math.toRadians(-rotation.toDouble())
    val dx = point.x - x
    val dy = point.y - y
    return PaperPoint(
        (dx * cos(angle) - dy * sin(angle)).toFloat(),
        (dx * sin(angle) + dy * cos(angle)).toFloat(),
    )
}

fun Pose.contains(point: PaperPoint): Boolean = local(point).let {
    kotlin.math.abs(it.x) <= width / 2 && kotlin.math.abs(it.y) <= height / 2
}

fun Pose.clamped(): Pose = copy(
    x = x.coerceIn(24f, PAPER_WIDTH - 24f),
    y = y.coerceIn(24f, PAPER_HEIGHT - 24f),
    width = width.coerceIn(40f, 2000f),
    height = height.coerceIn(30f, 2800f),
)

fun hitElement(elements: List<PaperElement>, point: PaperPoint): PaperElement? =
    elements.lastOrNull { it.pose.contains(point) }

fun pointSegmentDistance(point: PaperPoint, a: PaperPoint, b: PaperPoint): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lengthSquared = dx * dx + dy * dy
    val t = if (lengthSquared == 0f) 0f else
        (((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared).coerceIn(0f, 1f)
    val x = point.x - a.x - t * dx
    val y = point.y - a.y - t * dy
    return sqrt(x * x + y * y)
}

fun InkStroke.hit(point: PaperPoint, radius: Float): Boolean =
    if (points.size == 1) pointSegmentDistance(point, points[0], points[0]) <= radius + width / 2
    else points.zipWithNext().any { (a, b) -> pointSegmentDistance(point, a, b) <= radius + width / 2 }

enum class PaperTool { SELECT, TEXT, PEN, ERASER }
