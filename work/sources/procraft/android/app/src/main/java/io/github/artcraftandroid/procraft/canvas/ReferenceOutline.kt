package io.github.artcraftandroid.procraft.canvas

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class OutlineMode { SKETCH, PHOTO }

internal fun outlineAlpha(
    gray: IntArray,
    width: Int,
    height: Int,
    mode: OutlineMode,
    detail: Float,
    thickness: Int,
): IntArray {
    require(width > 0 && height > 0 && width.toLong() * height == gray.size.toLong())
    val sensitivity = detail.coerceIn(0f, 1f)
    val alpha = when (mode) {
        OutlineMode.SKETCH -> {
            val paper = boxBlur(gray, width, height, (maxOf(width, height) / 72).coerceAtLeast(2))
            val threshold = (30 - 24 * sensitivity).roundToInt()
            IntArray(gray.size) { ((paper[it] - gray[it] - threshold) * 7).coerceIn(0, 255) }
        }
        OutlineMode.PHOTO -> {
            val smooth = boxBlur(gray, width, height, (maxOf(width, height) / 450).coerceAtLeast(1))
            val threshold = (93 - 60 * sensitivity).roundToInt()
            val edges = IntArray(gray.size)
            for (y in 1 until height - 1) for (x in 1 until width - 1) {
                val i = y * width + x
                val left = smooth[i - width - 1] + 2 * smooth[i - 1] + smooth[i + width - 1]
                val right = smooth[i - width + 1] + 2 * smooth[i + 1] + smooth[i + width + 1]
                val top = smooth[i - width - 1] + 2 * smooth[i - width] + smooth[i - width + 1]
                val bottom = smooth[i + width - 1] + 2 * smooth[i + width] + smooth[i + width + 1]
                edges[i] = ((abs(right - left) + abs(bottom - top) - threshold) * 3).coerceIn(0, 255)
            }
            edges
        }
    }
    val radius = thickness.coerceIn(1, 4) - 1
    if (radius == 0) return alpha
    val horizontal = IntArray(gray.size)
    for (y in 0 until height) for (x in 0 until width) {
        val row = y * width
        var strongest = 0
        for (dx in maxOf(0, x - radius)..minOf(width - 1, x + radius)) strongest = maxOf(strongest, alpha[row + dx])
        horizontal[row + x] = strongest
    }
    return IntArray(gray.size) { i ->
        val y = i / width
        val x = i % width
        var strongest = 0
        for (dy in maxOf(0, y - radius)..minOf(height - 1, y + radius)) strongest = maxOf(strongest, horizontal[dy * width + x])
        strongest
    }
}

private fun boxBlur(gray: IntArray, width: Int, height: Int, radius: Int): IntArray {
    val span = 2 * radius + 1
    val horizontal = IntArray(gray.size)
    for (y in 0 until height) {
        val row = y * width
        var sum = (-radius..radius).sumOf { gray[row + it.coerceIn(0, width - 1)] }
        for (x in 0 until width) {
            horizontal[row + x] = sum / span
            sum += gray[row + minOf(width - 1, x + radius + 1)] - gray[row + maxOf(0, x - radius)]
        }
    }
    val result = IntArray(gray.size)
    for (x in 0 until width) {
        var sum = (-radius..radius).sumOf { horizontal[it.coerceIn(0, height - 1) * width + x] }
        for (y in 0 until height) {
            result[y * width + x] = sum / span
            sum += horizontal[minOf(height - 1, y + radius + 1) * width + x] - horizontal[maxOf(0, y - radius) * width + x]
        }
    }
    return result
}
