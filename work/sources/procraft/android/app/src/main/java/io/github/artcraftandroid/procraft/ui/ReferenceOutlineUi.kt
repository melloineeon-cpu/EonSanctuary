package io.github.artcraftandroid.procraft.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.procraft.canvas.CanvasViewModel
import io.github.artcraftandroid.procraft.canvas.OutlineMode
import io.github.artcraftandroid.procraft.canvas.outlineAlpha
import io.github.artcraftandroid.procraft.core.ThumbnailImage
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val OUTLINE_SIDE = 1440
private data class OutlineSource(val width: Int, val height: Int, val gray: IntArray)
private data class OutlineSettings(val mode: OutlineMode, val detail: Float, val thickness: Int)
private data class OutlinePreview(val settings: OutlineSettings, val bitmap: Bitmap, val image: ThumbnailImage?)

@Composable
internal fun ReferenceOutlineDialog(vm: CanvasViewModel, uri: Uri, close: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var source by remember(uri) { mutableStateOf<OutlineSource?>(null) }
    var preview by remember(uri) { mutableStateOf<OutlinePreview?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf(OutlineMode.SKETCH) }
    var detail by remember { mutableStateOf(0.55f) }
    var thickness by remember { mutableStateOf(1f) }
    val settings = OutlineSettings(mode, detail, thickness.roundToInt())
    LaunchedEffect(uri) {
        try {
            source = withContext(Dispatchers.IO) { readOutlineSource(resolver, uri) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "This image could not be opened."
        }
    }
    LaunchedEffect(source, settings) {
        val input = source ?: return@LaunchedEffect
        delay(110)
        preview = withContext(Dispatchers.Default) { makeOutlinePreview(input, settings) }
    }
    val current = preview?.takeIf { it.settings == settings }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Outline from reference") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview?.let {
                    Image(it.bitmap.asImageBitmap(), "Outline preview",
                        Modifier.fillMaxWidth().height(190.dp).background(Color.White))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == OutlineMode.SKETCH, { mode = OutlineMode.SKETCH }, { Text("Sketch") })
                    FilterChip(mode == OutlineMode.PHOTO, { mode = OutlineMode.PHOTO }, { Text("Photo") })
                }
                Text("Detail: ${(detail * 100).roundToInt()}%")
                Slider(value = detail, onValueChange = { detail = it })
                Text("Line thickness: ${settings.thickness}")
                Slider(value = thickness, onValueChange = { thickness = it }, valueRange = 1f..4f, steps = 2)
                val status = error ?: when {
                    current == null -> "Preparing preview…"
                    current.image == null -> "No lines found. Raise the detail or switch mode."
                    else -> "Adds an editable outline and a Color layer underneath."
                }
                Text(status)
            }
        },
        confirmButton = {
            TextButton(enabled = current?.image != null, onClick = {
                val image = current?.image
                if (image != null && vm.insertReferenceOutline(image)) {
                    close()
                    vm.startOutlineFill()
                } else error = "The two layers could not be added to this canvas."
            }) { Text("Add and color") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

private fun readOutlineSource(resolver: ContentResolver, uri: Uri): OutlineSource {
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
            val scale = minOf(1f, OUTLINE_SIDE.toFloat() / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > OUTLINE_SIDE) inSampleSize *= 2
        }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("No decoded image")
    }
    return try {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val argb = pixels[i]
            val alpha = argb ushr 24
            val gray = (((argb ushr 16 and 255) * 54 + (argb ushr 8 and 255) * 183 + (argb and 255) * 19) shr 8)
            pixels[i] = (gray * alpha + 255 * (255 - alpha)) / 255
        }
        OutlineSource(width, height, pixels)
    } finally {
        bitmap.recycle()
    }
}

private fun makeOutlinePreview(source: OutlineSource, settings: OutlineSettings): OutlinePreview {
    val (width, height, gray) = source
    val alpha = outlineAlpha(gray, width, height, settings.mode, settings.detail, settings.thickness)
    val rgba = ByteArray(alpha.size * 4)
    val argb = IntArray(alpha.size) { i ->
        rgba[i * 4 + 3] = alpha[i].toByte()
        alpha[i] shl 24
    }
    val bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)
    val image = if (alpha.any { it > 20 }) ThumbnailImage(width.toUInt(), height.toUInt(), rgba) else null
    return OutlinePreview(settings, bitmap, image)
}
