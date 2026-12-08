package io.github.artcraftandroid.procraft.canvas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class PublicationFormat(val extension: String, val mime: String, val encoding: Bitmap.CompressFormat) {
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG),
    PNG("png", "image/png", Bitmap.CompressFormat.PNG),
}

internal const val MAX_PUBLICATION_SIDE = 4096

internal data class PublicationOptions(val longSide: Int, val format: PublicationFormat, val quality: Int) {
    init {
        require(longSide in 1..MAX_PUBLICATION_SIDE)
        require(quality in 1..100)
    }
}

internal data class PublicationFile(val file: File, val width: Int, val height: Int, val bytes: Long)

/** Fits within the requested long side, preserving aspect ratio and avoiding upscaling. */
internal fun publicationSize(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
    val originalSide = maxOf(width, height)
    if (originalSide <= longSide) return width to height
    val scale = longSide.toDouble() / originalSide
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

/** Makes an sRGB copy in the share cache. The existing flattened export supplies the layers and ICC profile. */
internal suspend fun writePublication(
    folder: File,
    name: String,
    options: PublicationOptions,
    exportSource: (File) -> Unit,
): PublicationFile {
    val source = File(folder, ".source.png")
    val file = File(folder, "$name-web.${options.format.extension}")
    var finished = false
    try {
        exportSource(source)
        currentCoroutineContext().ensureActive()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("The canvas export is unreadable")
        val (width, height) = publicationSize(bounds.outWidth, bounds.outHeight, options.longSide)
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        val bitmap = decodePublication(source, bounds, width, height, srgb)
        try {
            val transparent = options.format == PublicationFormat.PNG
            val copy = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, transparent, srgb)
            try {
                val canvas = Canvas(copy)
                if (!transparent) canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
                currentCoroutineContext().ensureActive()
                val written = file.outputStream().buffered().use { copy.compress(options.format.encoding, options.quality, it) }
                if (!written || file.length() == 0L) throw IOException("The image encoder produced no file")
            } finally {
                copy.recycle()
            }
        } finally {
            bitmap.recycle()
        }
        currentCoroutineContext().ensureActive()
        finished = true
        return PublicationFile(file, width, height, file.length())
    } finally {
        source.delete()
        if (!finished) {
            file.delete()
            folder.delete()
        }
    }
}

private fun decodePublication(
    source: File,
    bounds: BitmapFactory.Options,
    width: Int,
    height: Int,
    srgb: ColorSpace,
): Bitmap {
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(srgb)
            decoder.setTargetSize(width, height)
        }
    }
    val decode = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPreferredColorSpace = srgb
        inSampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= maxOf(width, height) ||
            (bounds.outWidth / inSampleSize).toLong() * (bounds.outHeight / inSampleSize) > 4096L * 4096L) {
            inSampleSize *= 2
        }
    }
    return BitmapFactory.decodeFile(source.path, decode) ?: throw IOException("The canvas could not be decoded")
}
