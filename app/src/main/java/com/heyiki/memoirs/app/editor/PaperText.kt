package com.heyiki.memoirs.app.editor

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.heyiki.memoirs.app.journal.Pose
import com.heyiki.memoirs.app.journal.PaperElement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

fun paperTextLayout(text: String, width: Float, fontSize: Float = 31f,
    font: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(73, 54, 41)
        textSize = fontSize
        typeface = font
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setLineSpacing(8f, 1f)
        .build()
}

/** Keep the opposite top corner fixed, including when the block is rotated. */
fun PaperElement.resizeTextWidth(width: Float, fromLeft: Boolean = false,
    font: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)): PaperElement {
    val newWidth = width.coerceIn(80f, 2000f)
    val height = paperTextLayout(text, newWidth, fontSize, font).height.toFloat().coerceAtLeast(30f)
    val dx = (newWidth - pose.width) / 2 * if (fromLeft) -1 else 1
    val dy = (height - pose.height) / 2
    val angle = Math.toRadians(pose.rotation.toDouble())
    return copy(pose = pose.copy(
        x = pose.x + (dx * cos(angle) - dy * sin(angle)).toFloat(),
        y = pose.y + (dx * sin(angle) + dy * cos(angle)).toFloat(),
        width = newWidth, height = height,
    ))
}

fun Pose.outsidePaper(): Boolean {
    val angle = Math.toRadians(rotation.toDouble())
    val halfWidth = (abs(cos(angle)) * width + abs(sin(angle)) * height) / 2
    val halfHeight = (abs(sin(angle)) * width + abs(cos(angle)) * height) / 2
    return x - halfWidth < 0 || x + halfWidth > PAPER_WIDTH ||
        y - halfHeight < 0 || y + halfHeight > PAPER_HEIGHT
}
