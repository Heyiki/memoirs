package com.heyiki.memoirs.app.editor

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class CurlVertex(val x: Float, val y: Float, val shade: Float, val back: Boolean)

/** Roll the page around a cylinder; the front stays flat before reaching the fold. */
fun curlVertex(width: Float, height: Float, u: Float, v: Float, progress: Float, touchY: Float): CurlVertex {
    val p = progress.coerceIn(0f, 1f)
    val wave = sin(PI * p).toFloat().coerceAtLeast(0f)
    val radius = (width * .075f * sqrt(wave)).coerceAtLeast(.01f)
    val fold = width * (1f - 1.2f * p) + (v - .5f) * width * .22f * (touchY - .5f) * wave
    val sourceX = width * u
    val distance = sourceX - fold
    if (distance <= 0) return CurlVertex(sourceX, height * v, 1f, false)
    val angle = (distance / radius).coerceAtMost(PI.toFloat())
    val x = if (distance <= PI * radius) fold + radius * sin(angle)
        else fold - (distance - PI.toFloat() * radius)
    val y = height * v + (.5f - v) * radius * .22f * (1f - cos(angle))
    return CurlVertex(x, y, 1f - .22f * sin(angle), angle > PI / 2)
}
