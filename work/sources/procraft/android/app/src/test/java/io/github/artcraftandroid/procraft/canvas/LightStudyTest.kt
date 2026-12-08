package io.github.artcraftandroid.procraft.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightStudyTest {
    @Test fun movingTheLightMovesTheBrightSide() {
        val left = StudyLight.aimedAt(-0.9f, 0f)
        val right = StudyLight.aimedAt(0.9f, 0f)
        assertTrue(left.sphereTone(-0.8f, 0f)!! > left.sphereTone(0.8f, 0f)!!)
        assertEquals(left.sphereTone(-0.8f, 0f), right.sphereTone(0.8f, 0f))
        assertNull(left.sphereTone(0.9f, 0.9f))
    }

    @Test fun theThreeStopsRemainExactAndZeroContrastKeepsTheBase() {
        val colors = StudyColors(0x9f6549, 0xffd79b, 0x4a385c, 1f)
        assertEquals(0x4a385c, colors.tone(0f))
        assertEquals(0x9f6549, colors.tone(0.42f))
        assertEquals(0xffd79b, colors.tone(1f))
        val flat = colors.copy(contrast = 0f)
        assertTrue(listOf(0f, 0.3f, 0.42f, 0.8f, 1f).all { flat.tone(it) == flat.base })
    }

    @Test fun theLightStaysOnTheSphereAtTheEdgeOfTheControl() {
        val light = StudyLight.aimedAt(3f, -3f)
        assertEquals(1f, light.x * light.x + light.y * light.y + light.z * light.z, 0.00001f)
        assertTrue(light.z > 0f)
    }
}
