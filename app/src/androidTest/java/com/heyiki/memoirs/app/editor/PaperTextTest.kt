package com.heyiki.memoirs.app.editor

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.heyiki.memoirs.app.journal.Pose
import com.heyiki.memoirs.app.journal.PaperElement
import com.heyiki.memoirs.app.journal.ElementKind
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaperTextTest {
    @Test fun rotatedWidthResizeKeepsOppositeTopCornerAndFont() {
        val original = PaperElement(kind = ElementKind.TEXT,
            text = "A long paragraph that will wrap to more lines once the box becomes narrow.",
            pose = Pose(500f, 500f, 540f, 180f, 90f))
        val resized = original.resizeTextWidth(160f)
        assertEquals(31f, resized.fontSize, .001f)
        assertEquals(160f, resized.pose.width, .001f)
        // At 90 degrees the top-left corner is (x + h/2, y - w/2).
        assertEquals(590f, resized.pose.x + resized.pose.height / 2, .01f)
        assertEquals(230f, resized.pose.y - resized.pose.width / 2, .01f)
        val left = original.resizeTextWidth(160f, fromLeft = true)
        assertEquals(590f, left.pose.x + left.pose.height / 2, .01f)
        assertEquals(770f, left.pose.y + left.pose.width / 2, .01f)
    }

    @Test fun widthChangesWrapWithoutChangingFontSize() {
        val text = "a long text block that must wrap into several lines when made narrower"
        val wide = paperTextLayout(text, 540f)
        val narrow = paperTextLayout(text, 160f)
        assertEquals(wide.paint.textSize, narrow.paint.textSize, .01f)
        assertTrue(narrow.lineCount > wide.lineCount)
    }

    @Test fun multilineHeightAndRotationAreIncludedInOverflow() {
        val height = paperTextLayout("first\nsecond\nthird\nfourth", 540f).height.toFloat()
        assertTrue(height > paperTextLayout("first", 540f).height)
        assertTrue(Pose(500f, 1400f, 540f, height).outsidePaper())
        assertTrue(Pose(30f, 500f, 540f, height, 45f).outsidePaper())
    }
}
