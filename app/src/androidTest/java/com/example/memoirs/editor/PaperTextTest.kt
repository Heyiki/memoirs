package com.example.memoirs.editor

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.memoirs.journal.Pose
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaperTextTest {
    @Test fun multilineHeightAndRotationAreIncludedInOverflow() {
        val height = paperTextLayout("first\nsecond\nthird\nfourth", 540f).height.toFloat()
        assertTrue(height > paperTextLayout("first", 540f).height)
        assertTrue(Pose(500f, 1400f, 540f, height).outsidePaper())
        assertTrue(Pose(30f, 500f, 540f, height, 45f).outsidePaper())
    }
}
