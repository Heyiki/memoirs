package com.heyiki.memoirs.app.editor

import org.junit.Assert.*
import org.junit.Test

class CurlGeometryTest {
    @Test fun flatPageStartsAtItsOriginalCoordinates() {
        val point = curlVertex(1000f, 1414f, 1f, .25f, 0f, .8f)
        assertEquals(1000f, point.x, .01f)
        assertEquals(353.5f, point.y, .01f)
        assertFalse(point.back)
    }

    @Test fun rightEdgeRollsBackWhileLeftSideStaysAnchored() {
        val left = curlVertex(1000f, 1414f, .1f, .5f, .5f, .5f)
        assertEquals(100f, left.x, .01f)
        val edge = curlVertex(1000f, 1414f, 1f, .5f, .5f, .5f)
        assertTrue(edge.back)
        assertTrue(edge.x < 1000f)
        assertEquals(707f, edge.y, .01f)
        assertTrue(curlVertex(1000f, 1414f, 1f, .5f, 1f, .5f).x < 0f)
    }

    @Test fun curlRemainsFiniteAtEveryCornerAndExtreme() {
        for (progress in listOf(0f, .001f, .25f, .5f, .999f, 1f)) {
            for (u in listOf(0f, .5f, 1f)) for (v in listOf(0f, .5f, 1f)) {
                val point = curlVertex(1000f, 1414f, u, v, progress, v)
                assertTrue(point.x.isFinite() && point.y.isFinite())
                assertTrue(point.shade in .7f..1f)
            }
        }
    }
}
