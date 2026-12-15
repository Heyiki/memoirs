package com.heyiki.memoirs.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas.VertexMode
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heyiki.memoirs.app.editor.curlVertex
import com.heyiki.memoirs.app.editor.renderPaperBitmap
import com.heyiki.memoirs.app.journal.PaperPage
import com.heyiki.memoirs.app.media.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
internal fun CurlBook(pages: List<PaperPage>, media: MediaStore, modifier: Modifier = Modifier,
    initialPage: Int = 0, onPageChanged: (Int) -> Unit = {}) {
    var index by remember { mutableIntStateOf(initialPage.coerceIn(0, pages.lastIndex)) }
    var progress by remember { mutableFloatStateOf(0f) }
    var direction by remember { mutableIntStateOf(0) }
    var touchY by remember { mutableFloatStateOf(.8f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var settling by remember { mutableStateOf(false) }
    var animation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onPageChanged)
    val snapshots by produceState<Map<String, Bitmap>>(emptyMap(), pages, index) {
        val needed = pages.subList((index - 1).coerceAtLeast(0), (index + 2).coerceAtMost(pages.size))
        val previous = value
        value = withContext(Dispatchers.IO) {
            needed.associate { page -> page.id to (previous[page.id] ?: renderPaperBitmap(page, media)) }
        }
    }
    fun settle(complete: Boolean) {
        settling = true
        animation = scope.launch {
            animate(progress, if (complete) 1f else 0f, animationSpec = tween(360)) { value, _ -> progress = value }
            if (complete && direction != 0) {
                index = (index + direction).coerceIn(0, pages.lastIndex)
                callback(index)
            }
            direction = 0
            progress = 0f
            settling = false
        }
    }
    fun turn(step: Int) {
        if (settling || index + step !in pages.indices) return
        direction = step
        touchY = .8f
        settle(true)
    }
    Column(modifier.testTag("bookPager")) {
        Canvas(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("paper")
            .semantics { contentDescription = "卷页书本"; stateDescription = "第 ${index + 1} 页，共 ${pages.size} 页" }
            .onSizeChanged { canvasSize = it }
            .pointerInput(pages.size) {
                var total = 0f
                detectDragGestures(
                    onDragStart = {
                        if (!settling) {
                            animation?.cancel()
                            total = 0f
                            direction = 0
                            touchY = (it.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        if (!settling) {
                            total += amount.x
                            if (direction == 0) {
                                val step = if (total < 0) 1 else -1
                                if (index + step in pages.indices) direction = step
                            }
                            if (direction != 0) progress = (-total * direction / (canvasSize.width * .75f)).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = { if (!settling && direction != 0) settle(progress >= .35f) },
                    onDragCancel = { if (!settling && direction != 0) settle(false) },
                )
            }) {
            val width = min(size.width * .83f, size.height * .9f / 1.414f)
            val height = width * 1.414f
            val spine = width * .085f
            val left = (size.width - width + spine) / 2
            val top = (size.height - height) / 2
            // Cover, stacked paper edges and the narrow rolled left leaf stay anchored.
            drawRoundRect(Color(0x22000000), Offset(left - spine + 2.dp.toPx(), top + 6.dp.toPx()),
                Size(width + spine + 8.dp.toPx(), height + 4.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
            drawRect(Color(0xFF8A9175), Offset(left - spine - 4.dp.toPx(), top - 4.dp.toPx()),
                Size(width + spine + 12.dp.toPx(), height + 10.dp.toPx()))
            repeat(4) { layer ->
                drawRect(if (layer % 2 == 0) Color(0xFFE2D7C2) else PaperWhite,
                    Offset(left + (4 - layer) * 2.dp.toPx(), top + (4 - layer) * 1.dp.toPx()),
                    Size(width, height))
            }
            drawRect(Brush.horizontalGradient(listOf(Color(0xFFC7B99B), PaperWhite, Color(0xFFBDAF94), Color(0xFF8D806B)),
                startX = left - spine, endX = left), Offset(left - spine, top), Size(spine, height))
            val native = drawContext.canvas.nativeCanvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            native.withTranslation(left, top) {
            native.clipRect(-spine, 0f, width + 2, height + 2)
            val underIndex = if (direction == 1) index + 1 else index
            snapshots[pages[underIndex.coerceIn(pages.indices)].id]?.let {
                native.drawBitmap(it, null, android.graphics.RectF(0f, 0f, width, height), paint)
            }
            val turningIndex = if (direction == -1) index - 1 else index
            val turnProgress = when (direction) { -1 -> 1f - progress; 1 -> progress; else -> 0f }
            snapshots[pages[turningIndex.coerceIn(pages.indices)].id]?.let { bitmap ->
                if (turnProgress <= 0f) native.drawBitmap(bitmap, null, android.graphics.RectF(0f, 0f, width, height), paint)
                else drawCurledPage(native, bitmap, width, height, turnProgress, touchY)
            }
            }
            drawRect(Brush.horizontalGradient(listOf(Color(0x33000000), Color.Transparent)),
                Offset(left, top), Size(width * .06f, height))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.ChevronLeft, "上一页", index > 0 && !settling) { turn(-1) }
            Text("${index + 1} / ${pages.size}", Modifier.padding(horizontal = 20.dp), fontSize = 12.sp, color = Teal)
            ToolButton(Icons.Outlined.ChevronRight, "下一页", index < pages.lastIndex && !settling) { turn(1) }
        }
    }
}

private fun drawCurledPage(canvas: android.graphics.Canvas, bitmap: Bitmap, width: Float, height: Float,
    progress: Float, touchY: Float) {
    val columns = 48
    val rows = 16
    val points = Array((columns + 1) * (rows + 1)) { index ->
        curlVertex(width, height, (index % (columns + 1)).toFloat() / columns,
            (index / (columns + 1)).toFloat() / rows, progress, touchY)
    }
    val vertices = FloatArray(points.size * 2)
    val shades = IntArray(points.size)
    points.forEachIndexed { i, point ->
        vertices[i * 2] = point.x
        vertices[i * 2 + 1] = point.y
        val gray = (point.shade * 255).toInt()
        shades[i] = android.graphics.Color.rgb(gray, gray, gray)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val edge = points.maxOf { it.x }
    paint.shader = LinearGradient(edge - width * .07f, 0f, edge + width * .08f, 0f,
        intArrayOf(0x00000000, 0x35000000, 0x00000000), null, Shader.TileMode.CLAMP)
    canvas.drawRect(edge - width * .07f, 0f, edge + width * .08f, height, paint)
    paint.shader = null
    canvas.drawBitmapMesh(bitmap, columns, rows, vertices, 0, shades, 0, paint)
    // Opaque paper backs cover mirrored front content; vertex lighting follows the bend.
    val back = ArrayList<Float>()
    val colors = ArrayList<Int>()
    for (row in 0 until rows) for (column in 0 until columns) {
        val a = row * (columns + 1) + column
        val b = a + 1
        val c = a + columns + 1
        val d = c + 1
        if (points[a].back && points[b].back) {
            listOf(a, b, c, b, d, c).forEach { vertex ->
                val point = points[vertex]
                back.add(point.x); back.add(point.y)
                colors.add(android.graphics.Color.rgb((250 * point.shade).toInt(), (244 * point.shade).toInt(), (229 * point.shade).toInt()))
            }
        }
    }
    if (back.isNotEmpty()) canvas.drawVertices(VertexMode.TRIANGLES, back.size, back.toFloatArray(), 0,
        null, 0, colors.toIntArray(), 0, null, 0, 0, paint)
}
