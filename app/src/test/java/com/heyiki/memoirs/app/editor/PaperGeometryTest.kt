package com.heyiki.memoirs.app.editor

import com.heyiki.memoirs.app.journal.InkStroke
import com.heyiki.memoirs.app.journal.PaperPoint
import com.heyiki.memoirs.app.journal.Pose
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperGeometryTest {
    @Test
    fun rotationIsIncludedInHitTesting() {
        val pose = Pose(x = 100f, y = 100f, width = 100f, height = 20f, rotation = 90f)
        assertTrue(pose.contains(PaperPoint(100f, 140f)))
        assertFalse(pose.contains(PaperPoint(140f, 100f)))
    }

    @Test
    fun eraserFindsBetweenSparseStrokePoints() {
        val stroke = InkStroke(points = listOf(PaperPoint(0f, 0f), PaperPoint(20f, 0f)), width = 1f)
        assertTrue(stroke.hit(PaperPoint(10f, 2f), 3f))
        assertFalse(stroke.hit(PaperPoint(10f, 8f), 3f))
    }
}
