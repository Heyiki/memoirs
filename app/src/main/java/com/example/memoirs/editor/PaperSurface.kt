package com.example.memoirs.editor

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.memoirs.journal.InkStroke
import com.example.memoirs.journal.PaperElement
import com.example.memoirs.journal.PaperPage
import com.example.memoirs.journal.PaperPoint
import com.example.memoirs.journal.Pose
import com.example.memoirs.media.MediaStore
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

private val PaperInk = Color(0xFF304B46)
private val Accent = Color(0xFF27756A)

@Composable
fun PaperSurface(
    page: PaperPage,
    media: MediaStore,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    tool: PaperTool = PaperTool.SELECT,
    selectedId: String? = null,
    penColor: Long = 0xFF304B46,
    penWidth: Float = 5f,
    onSelect: (String?) -> Unit = {},
    onBegin: () -> Unit = {},
    onChange: (PaperPage) -> Unit = {},
    onEnd: () -> Unit = {},
    onText: (String?, PaperPoint) -> Unit = { _, _ -> },
) {
    val currentPage by rememberUpdatedState(page)
    val currentSelectedId by rememberUpdatedState(selectedId)
    val callbacks by rememberUpdatedState(SurfaceCallbacks(onSelect, onBegin, onChange, onEnd, onText))
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(page.id) { mutableFloatStateOf(1f) }
    var pan by remember(page.id) { mutableStateOf(Offset.Zero) }
    var liveStroke by remember(page.id) { mutableStateOf<List<PaperPoint>>(emptyList()) }
    var lastTapId by remember { mutableStateOf<String?>(null) }
    var lastTapTime by remember { mutableStateOf(0L) }
    val images = remember(page.elements.map { it.assetId }) {
        page.elements.filter { it.assetId.isNotBlank() && !it.assetId.startsWith("builtin:") }
            .associate { element ->
                val file = media.fileFor(element.assetId)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (file != null) BitmapFactory.decodeFile(file.path, bounds)
                val sample = BitmapFactory.Options().apply {
                    var factor = 1
                    while (bounds.outWidth / factor > 1800 || bounds.outHeight / factor > 1800) factor *= 2
                    inSampleSize = factor
                }
                element.assetId to file?.let { BitmapFactory.decodeFile(it.path, sample)?.asImageBitmap() }
            }
    }
    Canvas(
        modifier.testTag("paper").onSizeChanged { canvasSize = it }
            .then(if (!editable) Modifier else Modifier.pointerInput(page.id, tool, penColor, penWidth) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val baseScale = min(canvasSize.width / PAPER_WIDTH, canvasSize.height / PAPER_HEIGHT) * .92f
                    if (baseScale <= 0) return@awaitEachGesture
                    fun toPaper(position: Offset): PaperPoint {
                        val origin = Offset(
                            (canvasSize.width - PAPER_WIDTH * baseScale * zoom) / 2,
                            (canvasSize.height - PAPER_HEIGHT * baseScale * zoom) / 2,
                        ) + pan
                        return PaperPoint((position.x - origin.x) / (baseScale * zoom), (position.y - origin.y) / (baseScale * zoom))
                    }
                    val startPoint = toPaper(down.position)
                    if (startPoint.x !in 0f..PAPER_WIDTH || startPoint.y !in 0f..PAPER_HEIGHT) return@awaitEachGesture
                    val selected = currentPage.elements.firstOrNull { it.id == currentSelectedId }
                    val local = selected?.pose?.local(startPoint)
                    val tolerance = 24f / (baseScale * zoom)
                    val scaleHandle = selected != null && local != null &&
                        kotlin.math.abs(local.x - selected.pose.width / 2) < tolerance &&
                        kotlin.math.abs(local.y - selected.pose.height / 2) < tolerance
                    val rotateHandle = selected != null && local != null &&
                        kotlin.math.abs(local.x - selected.pose.width / 2) < tolerance &&
                        kotlin.math.abs(local.y + selected.pose.height / 2 + 40) < tolerance
                    val hit = if (scaleHandle || rotateHandle) selected else hitElement(currentPage.elements, startPoint)
                    if (tool == PaperTool.SELECT) callbacks.select(hit?.id)
                    var points = listOf(startPoint)
                    var previousPoint = startPoint
                    var moved = false
                    var began = false
                    var multiple = false
                    val originalPose = hit?.pose
                    if (tool == PaperTool.PEN || tool == PaperTool.ERASER) {
                        callbacks.begin()
                        began = true
                    }
                    if (tool == PaperTool.PEN) liveStroke = points
                    if (tool == PaperTool.ERASER) {
                        callbacks.change(currentPage.copy(strokes = currentPage.strokes.filterNot { it.hit(startPoint, 20f) }))
                    }
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > 1 && tool == PaperTool.SELECT) {
                            multiple = true
                            val before = event.calculateCentroid(useCurrent = false)
                            val zoomFactor = event.calculateZoom()
                            val newZoom = (zoom * zoomFactor).coerceIn(1f, 4f)
                            val ratio = newZoom / zoom
                            val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                            pan = (pan + center - before) * ratio - center + before + event.calculatePan()
                            zoom = newZoom
                            event.changes.forEach { it.consume() }
                        } else if (!multiple) {
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null) {
                                val point = toPaper(change.position)
                                val dx = point.x - startPoint.x
                                val dy = point.y - startPoint.y
                                if (sqrt(dx * dx + dy * dy) > 3f) moved = true
                                if (change.pressed && tool == PaperTool.PEN) {
                                    points = points + point
                                    liveStroke = points
                                } else if (change.pressed && tool == PaperTool.ERASER) {
                                    callbacks.change(currentPage.copy(strokes = currentPage.strokes.filterNot { stroke ->
                                        // Test along the eraser segment so fast movements cannot skip thin strokes.
                                        stroke.points.any { pointSegmentDistance(it, previousPoint, point) <= 20 + stroke.width / 2 } ||
                                            stroke.hit(point, 20f)
                                    }))
                                } else if (change.pressed && tool == PaperTool.SELECT && hit != null && originalPose != null && moved) {
                                    if (!began) {
                                        callbacks.begin()
                                        began = true
                                    }
                                    val pose = when {
                                        scaleHandle -> {
                                            val initial = sqrt((startPoint.x - originalPose.x) * (startPoint.x - originalPose.x) +
                                                (startPoint.y - originalPose.y) * (startPoint.y - originalPose.y)).coerceAtLeast(1f)
                                            val distance = sqrt((point.x - originalPose.x) * (point.x - originalPose.x) +
                                                (point.y - originalPose.y) * (point.y - originalPose.y))
                                            val factor = (distance / initial).coerceIn(.15f, 8f)
                                            originalPose.copy(width = originalPose.width * factor, height = originalPose.height * factor)
                                        }
                                        rotateHandle -> {
                                            val before = atan2(startPoint.y - originalPose.y, startPoint.x - originalPose.x)
                                            val after = atan2(point.y - originalPose.y, point.x - originalPose.x)
                                            originalPose.copy(rotation = originalPose.rotation + Math.toDegrees((after - before).toDouble()).toFloat())
                                        }
                                        else -> originalPose.copy(x = originalPose.x + dx, y = originalPose.y + dy)
                                    }.clamped()
                                    callbacks.change(currentPage.copy(elements = currentPage.elements.map {
                                        if (it.id == hit.id) it.copy(pose = pose) else it
                                    }))
                                }
                                previousPoint = point
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (tool == PaperTool.PEN && !multiple) {
                        callbacks.change(currentPage.copy(strokes = currentPage.strokes +
                            InkStroke(UUID.randomUUID().toString(), points, penColor, penWidth)))
                        liveStroke = emptyList()
                    }
                    if (!multiple && !moved) {
                        if (tool == PaperTool.TEXT) callbacks.text(hit?.takeIf { it.kind.name == "TEXT" }?.id, startPoint)
                        else if (tool == PaperTool.SELECT && hit?.kind?.name == "TEXT") {
                            val now = System.currentTimeMillis()
                            if (lastTapId == hit.id && now - lastTapTime < 400) callbacks.text(hit.id, startPoint)
                            lastTapId = hit.id
                            lastTapTime = now
                        }
                    }
                    if (began) callbacks.end()
                }
            }),
    ) {
        val baseScale = min(size.width / PAPER_WIDTH, size.height / PAPER_HEIGHT) * .92f
        val scale = baseScale * zoom
        val origin = Offset((size.width - PAPER_WIDTH * scale) / 2, (size.height - PAPER_HEIGHT * scale) / 2) + pan
        translate(origin.x, origin.y) {
            scale(scale, scale, Offset.Zero) {
                drawRect(Color(0x180F3B2F), Offset(9f, 12f), Size(PAPER_WIDTH, PAPER_HEIGHT))
                drawPaper(page.paperAssetId)
                clipRect(0f, 0f, PAPER_WIDTH, PAPER_HEIGHT) {
                page.elements.forEach { element ->
                    val pose = element.pose
                    rotate(pose.rotation, Offset(pose.x, pose.y)) {
                        when (element.kind.name) {
                            "TEXT" -> {
                                val layout = paperTextLayout(element.text, pose.width)
                                drawContext.canvas.nativeCanvas.apply {
                                    save()
                                    translate(pose.x - pose.width / 2, pose.y - pose.height / 2)
                                    layout.draw(this)
                                    restore()
                                }
                            }
                            else -> {
                                val image = images[element.assetId]
                                if (image != null) {
                                    drawImage(image, dstOffset = IntOffset((pose.x - pose.width / 2).toInt(), (pose.y - pose.height / 2).toInt()),
                                        dstSize = IntSize(pose.width.toInt().coerceAtLeast(1), pose.height.toInt().coerceAtLeast(1)))
                                } else if (element.assetId.startsWith("builtin:")) {
                                    translate(pose.x - pose.width / 2, pose.y - pose.height / 2) {
                                        scale(pose.width / 200, pose.height / 200, Offset.Zero) { drawAnimal(element.assetId) }
                                    }
                                }
                            }
                        }
                    }
                }
                (page.strokes + if (liveStroke.isEmpty()) emptyList() else listOf(InkStroke("live", liveStroke, penColor, penWidth))).forEach { stroke ->
                    val color = Color(stroke.color)
                    if (stroke.points.size == 1) drawCircle(color, stroke.width / 2, Offset(stroke.points[0].x, stroke.points[0].y))
                    else stroke.points.zipWithNext().forEach { (a, b) ->
                        drawLine(color, Offset(a.x, a.y), Offset(b.x, b.y), stroke.width, StrokeCap.Round)
                    }
                }
                }
                if (editable && tool == PaperTool.SELECT) {
                    page.elements.firstOrNull { it.id == selectedId }?.pose?.let { pose ->
                        rotate(pose.rotation, Offset(pose.x, pose.y)) {
                            drawRect(Accent, Offset(pose.x - pose.width / 2 - 5, pose.y - pose.height / 2 - 5),
                                Size(pose.width + 10, pose.height + 10), style = Stroke(3f))
                            val bottom = Offset(pose.x + pose.width / 2, pose.y + pose.height / 2)
                            val top = Offset(pose.x + pose.width / 2, pose.y - pose.height / 2 - 40)
                            drawLine(Accent, Offset(top.x, top.y + 40), top, 3f)
                            drawCircle(Color.White, 16f, bottom)
                            drawCircle(Accent, 16f, bottom, style = Stroke(3f))
                            drawCircle(Accent, 16f, top)
                            drawArc(Color.White, 10f, 290f, false, top - Offset(8f, 8f), Size(16f, 16f), style = Stroke(2.5f))
                        }
                    }
                }
            }
        }
    }
}

private data class SurfaceCallbacks(
    val select: (String?) -> Unit,
    val begin: () -> Unit,
    val change: (PaperPage) -> Unit,
    val end: () -> Unit,
    val text: (String?, PaperPoint) -> Unit,
)

private fun DrawScope.drawPaper(id: String) {
    drawRect(if (id.contains("pink")) Color(0xFFFFF7F8) else Color(0xFFFFFFFC), size = Size(PAPER_WIDTH, PAPER_HEIGHT))
    when {
        id.contains("line") -> {
            for (y in 110..1340 step 54) drawLine(Color(0xFFD5E2DF), Offset(60f, y.toFloat()), Offset(940f, y.toFloat()), 1.5f)
            drawLine(Color(0xFFF0C9C9), Offset(115f, 50f), Offset(115f, 1360f), 2f)
        }
        id.contains("pink") -> {
            for (x in 40..960 step 34) for (y in 40..1380 step 34) drawCircle(Color(0xFFE7CECE), 1.6f, Offset(x.toFloat(), y.toFloat()))
        }
        else -> {
            for (x in 0..1000 step 40) drawLine(Color(0xFFE1EAE2), Offset(x.toFloat(), 0f), Offset(x.toFloat(), PAPER_HEIGHT), 1.2f)
            for (y in 0..1414 step 40) drawLine(Color(0xFFE1EAE2), Offset(0f, y.toFloat()), Offset(PAPER_WIDTH, y.toFloat()), 1.2f)
        }
    }
}

fun DrawScope.drawAnimal(id: String) {
    val bunny = id.contains("rabbit")
    val duck = id.contains("duck")
    val fill = when { bunny -> Color(0xFFFFF5EB); duck -> Color(0xFFFFDB75); else -> Color(0xFFD5AD8A) }
    if (bunny) {
        drawOval(fill, Offset(48f, 5f), Size(40f, 108f))
        drawOval(fill, Offset(114f, 3f), Size(38f, 111f))
        drawOval(Color(0xFFEAA8AA), Offset(59f, 15f), Size(17f, 73f))
        drawOval(Color(0xFFEAA8AA), Offset(124f, 15f), Size(17f, 73f))
    } else if (!duck) {
        drawCircle(fill, 28f, Offset(53f, 52f))
        drawCircle(fill, 28f, Offset(147f, 52f))
    }
    drawOval(fill, Offset(21f, 57f), Size(158f, 127f))
    drawCircle(PaperInk, 5.5f, Offset(71f, 111f))
    drawCircle(PaperInk, 5.5f, Offset(128f, 111f))
    drawOval(Color(0xFFEB9B94), Offset(41f, 129f), Size(24f, 13f))
    drawOval(Color(0xFFEB9B94), Offset(137f, 129f), Size(24f, 13f))
    if (duck) drawOval(Color(0xFFEA9C49), Offset(80f, 124f), Size(43f, 22f))
    else {
        val mouth = Path().apply { moveTo(90f, 132f); quadraticTo(100f, 143f, 110f, 132f) }
        drawPath(mouth, PaperInk, style = Stroke(3f, cap = StrokeCap.Round))
    }
}
