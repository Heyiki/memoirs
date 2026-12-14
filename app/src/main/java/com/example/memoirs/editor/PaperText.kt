package com.example.memoirs.editor

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.memoirs.journal.Pose
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

fun paperTextLayout(text: String, width: Float): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(48, 75, 70)
        textSize = 31f * (width / 540f).coerceIn(.4f, 3f)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setLineSpacing(8f, 1f)
        .build()
}

fun Pose.outsidePaper(): Boolean {
    val angle = Math.toRadians(rotation.toDouble())
    val halfWidth = (abs(cos(angle)) * width + abs(sin(angle)) * height) / 2
    val halfHeight = (abs(sin(angle)) * width + abs(cos(angle)) * height) / 2
    return x - halfWidth < 0 || x + halfWidth > PAPER_WIDTH ||
        y - halfHeight < 0 || y + halfHeight > PAPER_HEIGHT
}
