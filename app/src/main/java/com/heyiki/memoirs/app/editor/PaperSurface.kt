package com.heyiki.memoirs.app.editor

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.heyiki.memoirs.app.journal.InkStroke
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.journal.PaperPage
import com.heyiki.memoirs.app.journal.PaperPoint
import com.heyiki.memoirs.app.journal.Pose
import com.heyiki.memoirs.app.media.MediaStore
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

private val PaperInk = Color(0xFF493629)
private val Accent = Color(0xFFA76938)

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
    editingTextId: String? = null,
    onTextChange: (String, String, Float) -> Unit = { _, _, _ -> },
    onFinishText: () -> Unit = {},
) {
    val currentPage by rememberUpdatedState(page)
    val currentSelectedId by rememberUpdatedState(selectedId)
    val callbacks by rememberUpdatedState(SurfaceCallbacks(onSelect, onBegin, onChange, onEnd, onText))
    val currentEditingId by rememberUpdatedState(editingTextId)
    val finishText by rememberUpdatedState(onFinishText)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(page.id) { mutableFloatStateOf(1f) }
    var pan by remember(page.id) { mutableStateOf(Offset.Zero) }
    var liveStroke by remember(page.id) { mutableStateOf<List<PaperPoint>>(emptyList()) }
    var lastTapId by remember { mutableStateOf<String?>(null) }
    var lastTapTime by remember { mutableStateOf(0L) }
    val density = LocalDensity.current
    val binding = if (editable) ImageBitmap.imageResource(com.heyiki.memoirs.app.R.drawable.reference_binding) else null
    LaunchedEffect(editingTextId, canvasSize) {
        val element = currentPage.elements.firstOrNull { it.id == editingTextId } ?: return@LaunchedEffect
        val scale = min(canvasSize.width / PAPER_WIDTH, canvasSize.height / PAPER_HEIGHT) * .92f * zoom
        val top = (canvasSize.height - PAPER_HEIGHT * scale) / 2 + pan.y + (element.pose.y - element.pose.height / 2) * scale
        val safeTop = with(density) { 94.dp.toPx() }
        val safeBottom = canvasSize.height - with(density) { 76.dp.toPx() }
        val visibleHeight = (element.pose.height * scale).coerceAtMost((safeBottom - safeTop).coerceAtLeast(1f))
        if (top < safeTop) pan += Offset(0f, safeTop - top)
        else if (top + visibleHeight > safeBottom) pan += Offset(0f, safeBottom - top - visibleHeight)
    }
    val images = remember(page.elements.map { it.assetId }) {
        loadPaperImages(page, media)
    }
    Box(modifier.onSizeChanged { canvasSize = it }) {
    Canvas(
        Modifier.matchParentSize().testTag("paper")
            .then(if (!editable) Modifier else Modifier.pointerInput(page.id, tool, penColor, penWidth) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentEditingId != null) {
                        finishText()
                        return@awaitEachGesture
                    }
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
                    val widthHandle = selected?.kind?.name == "TEXT" && local != null &&
                        kotlin.math.abs(kotlin.math.abs(local.x) - selected.pose.width / 2) < tolerance &&
                        kotlin.math.abs(local.y) < tolerance &&
                        kotlin.math.abs(local.y) < kotlin.math.abs(local.y - selected.pose.height / 2)
                    val scaleHandle = !widthHandle && selected != null && local != null &&
                        kotlin.math.abs(local.x - selected.pose.width / 2) < tolerance &&
                        kotlin.math.abs(local.y - selected.pose.height / 2) < tolerance
                    val rotateHandle = selected != null && local != null &&
                        kotlin.math.abs(local.x - selected.pose.width / 2) < tolerance &&
                        kotlin.math.abs(local.y + selected.pose.height / 2 + 40) < tolerance
                    val fromLeft = local != null && local.x < 0
                    val hit = if (scaleHandle || rotateHandle || widthHandle) selected else hitElement(currentPage.elements, startPoint)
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
                                    var fontSize = hit.fontSize
                                    val resized = if (widthHandle) {
                                        val start = originalPose.local(startPoint)
                                        val now = originalPose.local(point)
                                        hit.resizeTextWidth(originalPose.width + (now.x - start.x) * if (fromLeft) -1 else 1, fromLeft, media.typefaceFor(hit.fontAssetId))
                                    } else null
                                    val pose = if (resized != null) resized.pose else when {
                                        scaleHandle -> {
                                            val initial = sqrt((startPoint.x - originalPose.x) * (startPoint.x - originalPose.x) +
                                                (startPoint.y - originalPose.y) * (startPoint.y - originalPose.y)).coerceAtLeast(1f)
                                            val distance = sqrt((point.x - originalPose.x) * (point.x - originalPose.x) +
                                                (point.y - originalPose.y) * (point.y - originalPose.y))
                                            val factor = (distance / initial).coerceIn(.15f, 8f)
                                            val width = (originalPose.width * factor).coerceIn(40f, 2000f)
                                            fontSize = (hit.fontSize * width / originalPose.width).coerceIn(8f, 280f)
                                            originalPose.copy(width = width, height = if (hit.kind.name == "TEXT")
                                                paperTextLayout(hit.text, width, fontSize, media.typefaceFor(hit.fontAssetId)).height.toFloat().coerceAtLeast(30f)
                                                else originalPose.height * factor)
                                        }
                                        rotateHandle -> {
                                            val before = atan2(startPoint.y - originalPose.y, startPoint.x - originalPose.x)
                                            val after = atan2(point.y - originalPose.y, point.x - originalPose.x)
                                            originalPose.copy(rotation = originalPose.rotation + Math.toDegrees((after - before).toDouble()).toFloat())
                                        }
                                        else -> originalPose.copy(
                                            x = (originalPose.x + dx).coerceIn(24f, PAPER_WIDTH - 24f),
                                            y = (originalPose.y + dy).coerceIn(24f, PAPER_HEIGHT - 24f),
                                        )
                                    }.let { if (hit.kind.name == "TEXT") it else it.clamped() }
                                    callbacks.change(currentPage.copy(elements = currentPage.elements.map {
                                        if (it.id == hit.id) it.copy(pose = pose, fontSize = fontSize) else it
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
                            if (lastTapId == hit.id && now - lastTapTime < 400) {
                                callbacks.text(hit.id, startPoint)
                            }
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
                drawPaperPage(page, images, media, editingTextId,
                    if (liveStroke.isEmpty()) emptyList() else listOf(InkStroke("live", liveStroke, penColor, penWidth)))
                binding?.let {
                    drawImage(it, dstOffset = IntOffset(-32, 32), dstSize = IntSize(53, 1349))
                }
                if (editable && tool == PaperTool.SELECT && editingTextId == null) {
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
                            if (page.elements.firstOrNull { it.id == selectedId }?.kind?.name == "TEXT") {
                                listOf(-1, 1).forEach { side ->
                                    val handle = Offset(pose.x + side * pose.width / 2, pose.y)
                                    drawLine(Color.White, handle - Offset(18f, 0f), handle + Offset(18f, 0f), 16f, StrokeCap.Round)
                                    drawLine(Accent, handle - Offset(18f, 0f), handle + Offset(18f, 0f), 8f, StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    page.elements.firstOrNull { it.id == editingTextId }?.let { element ->
        val baseScale = min(canvasSize.width / PAPER_WIDTH, canvasSize.height / PAPER_HEIGHT) * .92f
        val scale = baseScale * zoom
        val origin = Offset((canvasSize.width - PAPER_WIDTH * scale) / 2,
            (canvasSize.height - PAPER_HEIGHT * scale) / 2) + pan
        if (scale > 0f) InlinePaperText(element, scale, origin, media, onTextChange)
    }
    }
}

@Composable
private fun InlinePaperText(element: PaperElement, scale: Float, origin: Offset, media: MediaStore,
    onChange: (String, String, Float) -> Unit) {
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember(element.id) { FocusRequester() }
    var value by remember(element.id) { mutableStateOf(TextFieldValue(element.text, TextRange(element.text.length))) }
    LaunchedEffect(element.id) { focus.requestFocus(); keyboard?.show() }
    val pose = element.pose
    BasicTextField(
        value = value,
        onValueChange = {
            value = it
            onChange(element.id, it.text, paperTextLayout(it.text, pose.width, element.fontSize, media.typefaceFor(element.fontAssetId)).height.toFloat().coerceAtLeast(30f))
        },
        modifier = Modifier.offset {
            IntOffset((origin.x + (pose.x - pose.width / 2) * scale).toInt(),
                (origin.y + (pose.y - pose.height / 2) * scale).toInt())
        }.requiredSize(with(density) { (pose.width * scale).toDp() },
            with(density) { (pose.height.coerceAtLeast(element.fontSize + 10) * scale).toDp() })
            .graphicsLayer { rotationZ = pose.rotation }
            .border(1.dp, Accent.copy(alpha = .55f))
            .focusRequester(focus).testTag("inlineText"),
        textStyle = TextStyle(
            fontFamily = FontFamily(media.typefaceFor(element.fontAssetId)),
            color = PaperInk, fontSize = (element.fontSize * scale / density.density / density.fontScale).sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        cursorBrush = SolidColor(Accent),
    )
}

private data class SurfaceCallbacks(
    val select: (String?) -> Unit,
    val begin: () -> Unit,
    val change: (PaperPage) -> Unit,
    val end: () -> Unit,
    val text: (String?, PaperPoint) -> Unit,
)

private fun loadPaperImages(page: PaperPage, media: MediaStore): Map<String, ImageBitmap?> =
    page.elements.filter { it.assetId.isNotBlank() }
        .distinctBy { it.assetId }.associate { element ->
            if (element.assetId.startsWith("builtin:")) {
                return@associate element.assetId to media.illustratedSticker(element.assetId)?.asImageBitmap()
            }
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

/** Reading snapshots use exactly the same paper, text, sticker and ink renderer as the editor. */
fun renderPaperBitmap(page: PaperPage, media: MediaStore): Bitmap {
    val bitmap = createBitmap(1000, 1414)
    val images = loadPaperImages(page, media)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()),
        Size(PAPER_WIDTH, PAPER_HEIGHT)) { drawPaperPage(page, images, media) }
    return bitmap
}

private fun DrawScope.drawPaperPage(page: PaperPage, images: Map<String, ImageBitmap?>, media: MediaStore,
    hiddenId: String? = null, live: List<InkStroke> = emptyList()) {
    drawPaper(page.paperAssetId)
    clipRect(0f, 0f, PAPER_WIDTH, PAPER_HEIGHT) {
        page.elements.filterNot { it.id == hiddenId }.forEach { element ->
            val pose = element.pose
            rotate(pose.rotation, Offset(pose.x, pose.y)) {
                if (element.kind.name == "TEXT") {
                    val layout = paperTextLayout(element.text, pose.width, element.fontSize, media.typefaceFor(element.fontAssetId))
                    drawContext.canvas.nativeCanvas.apply {
                        save()
                        translate(pose.x - pose.width / 2, pose.y - pose.height / 2)
                        layout.draw(this)
                        restore()
                    }
                } else {
                    val image = images[element.assetId]
                    if (image != null) {
                        drawImage(image, dstOffset = IntOffset((pose.x - pose.width / 2).toInt(), (pose.y - pose.height / 2).toInt()),
                            dstSize = IntSize(pose.width.toInt().coerceAtLeast(1), pose.height.toInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.Medium)
                    } else if (element.assetId.startsWith("builtin:")) {
                        translate(pose.x - pose.width / 2, pose.y - pose.height / 2) {
                            scale(pose.width / 200, pose.height / 200, Offset.Zero) { drawAnimal(element.assetId) }
                        }
                    }
                }
            }
        }
        (page.strokes + live).forEach { stroke ->
            val color = Color(stroke.color)
            if (stroke.points.size == 1) drawCircle(color, stroke.width / 2, Offset(stroke.points[0].x, stroke.points[0].y))
            else stroke.points.zipWithNext().forEach { (a, b) ->
                drawLine(color, Offset(a.x, a.y), Offset(b.x, b.y), stroke.width, StrokeCap.Round)
            }
        }
    }
}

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
    if (id == "builtin:cat@1") {
        scale(200f / 240f, 200f / 145f, Offset.Zero) { drawSleepingCat() }
        return
    }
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

/** Small original illustration, drawn locally without downloaded image assets. */
fun DrawScope.drawSleepingCat() {
    val outline = Color(0xFF846146)
    val cream = Color(0xFFFFEBD0)
    val ginger = Color(0xFFE9B778)
    val stroke = Stroke(3f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    drawOval(Color(0x189A6C36), Offset(21f, 126f), Size(211f, 13f))
    drawOval(ginger, Offset(92f, 40f), Size(135f, 91f))
    drawOval(outline, Offset(92f, 40f), Size(135f, 91f), style = stroke)
    val tail = Path().apply { moveTo(219f, 92f); cubicTo(244f, 136f, 160f, 140f, 156f, 119f); cubicTo(151f, 100f, 187f, 101f, 193f, 114f) }
    drawPath(tail, outline, style = Stroke(19f, cap = StrokeCap.Round))
    drawPath(tail, ginger, style = Stroke(13f, cap = StrokeCap.Round))
    listOf(132f, 159f, 186f).forEach { x ->
        drawPath(Path().apply { moveTo(x, 45f); quadraticTo(x - 9f, 62f, x + 4f, 73f) },
            Color(0xFFC78F57), style = Stroke(9f, cap = StrokeCap.Round))
    }
    val head = Path().apply {
        moveTo(34f, 84f); lineTo(28f, 36f); quadraticTo(30f, 29f, 60f, 53f)
        quadraticTo(83f, 44f, 102f, 53f); quadraticTo(130f, 27f, 133f, 38f)
        lineTo(130f, 87f); cubicTo(142f, 139f, 20f, 146f, 34f, 84f); close()
    }
    drawPath(head, cream); drawPath(head, outline, style = stroke)
    drawPath(Path().apply { moveTo(36f, 45f); lineTo(40f, 72f); lineTo(55f, 59f); close() }, Color(0xFFEAB6A0))
    drawPath(Path().apply { moveTo(124f, 45f); lineTo(119f, 72f); lineTo(106f, 59f); close() }, Color(0xFFEAB6A0))
    drawPath(Path().apply { moveTo(68f, 54f); lineTo(76f, 73f); lineTo(85f, 53f); lineTo(93f, 72f); lineTo(101f, 54f) },
        ginger, style = Stroke(7f, cap = StrokeCap.Round))
    listOf(57f, 104f).forEach { x ->
        drawPath(Path().apply { moveTo(x - 8f, 94f); quadraticTo(x, 101f, x + 8f, 93f) }, outline, style = stroke)
    }
    drawOval(Color(0xFFE7B29E), Offset(39f, 103f), Size(19f, 9f))
    drawOval(Color(0xFFE7B29E), Offset(109f, 102f), Size(18f, 9f))
    drawPath(Path().apply { moveTo(77f, 104f); lineTo(85f, 104f); lineTo(81f, 109f); close() }, outline)
    drawPath(Path().apply { moveTo(71f, 112f); quadraticTo(77f, 118f, 81f, 110f); quadraticTo(86f, 117f, 92f, 111f) }, outline, style = stroke)
    drawOval(cream, Offset(100f, 115f), Size(36f, 17f))
    drawOval(outline, Offset(100f, 115f), Size(36f, 17f), style = stroke)
    drawLine(outline, Offset(111f, 120f), Offset(111f, 127f), 2f)
    drawLine(outline, Offset(120f, 120f), Offset(120f, 127f), 2f)
}
