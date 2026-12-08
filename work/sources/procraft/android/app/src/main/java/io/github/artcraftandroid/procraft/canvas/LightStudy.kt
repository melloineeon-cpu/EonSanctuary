package io.github.artcraftandroid.procraft.canvas

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class StudyLight(val x: Float, val y: Float, val z: Float) {
    companion object {
        fun aimedAt(x: Float, y: Float): StudyLight {
            val length = sqrt(x * x + y * y)
            val limit = 0.98f
            val ratio = if (length > limit) limit / length else 1f
            val dx = x * ratio
            val dy = y * ratio
            return StudyLight(dx, dy, sqrt((1f - dx * dx - dy * dy).coerceAtLeast(0f)))
        }
    }

    fun sphereTone(x: Float, y: Float): Float? {
        val radius = x * x + y * y
        if (radius > 1f) return null
        val nz = sqrt(1f - radius)
        val cosine = this.x * x + this.y * y + z * nz
        return (0.42f + cosine * if (cosine < 0f) 0.82f else 0.58f).coerceIn(0f, 1f)
    }
}

internal data class StudyColors(val base: Int, val light: Int, val shadow: Int, val contrast: Float) {
    fun tone(amount: Float): Int {
        val stop = 0.42f
        val strength = contrast.coerceIn(0f, 1f)
        return if (amount < stop) {
            mix(base, shadow, ((stop - amount) / stop) * strength)
        } else {
            mix(base, light, ((amount - stop) / (1f - stop)) * strength)
        }
    }

    private fun mix(from: Int, to: Int, amount: Float): Int {
        var rgb = 0
        val weight = amount.coerceIn(0f, 1f).toDouble()
        for (shift in intArrayOf(16, 8, 0)) {
            val a = linear((from shr shift) and 255)
            val b = linear((to shr shift) and 255)
            val mixed = a + (b - a) * weight
            val channel = if (mixed <= 0.0031308) mixed * 12.92 else 1.055 * mixed.pow(1.0 / 2.4) - 0.055
            rgb = rgb or ((channel * 255.0).roundToInt().coerceIn(0, 255) shl shift)
        }
        return rgb
    }

    private fun linear(channel: Int): Double {
        val value = channel / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
}
