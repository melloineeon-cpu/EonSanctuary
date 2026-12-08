package io.github.artcraftandroid.procraft.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceOutlineTest {
    @Test fun sketchKeepsPencilMarksAndLeavesWhitePaperTransparent() {
        val width = 41
        val gray = IntArray(width * width) { if (it % width == 20) 75 else 244 }
        val ink = outlineAlpha(gray, width, width, OutlineMode.SKETCH, 0.5f, 1)
        assertTrue(ink[20 * width + 20] > 150)
        assertEquals(0, ink[20 * width + 5])
    }

    @Test fun photoUsesEdgesRatherThanFillingAShadow() {
        val width = 61
        val gray = IntArray(width * width) { if (it % width < 30) 80 else 220 }
        val thin = outlineAlpha(gray, width, width, OutlineMode.PHOTO, 0.5f, 1)
        val thick = outlineAlpha(gray, width, width, OutlineMode.PHOTO, 0.5f, 3)
        assertEquals(0, thin[30 * width + 10])
        assertTrue(thin[30 * width + 28] > 100)
        assertTrue(thick.count { it > 0 } > thin.count { it > 0 })
    }

    @Test fun uniformImageHasNoContour() {
        val gray = IntArray(400) { 225 }
        for (mode in OutlineMode.entries) {
            assertTrue(outlineAlpha(gray, 20, 20, mode, 1f, 2).all { it == 0 })
        }
    }
}
