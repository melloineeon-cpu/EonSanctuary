package io.github.artcraftandroid.procraft.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.procraft.AppLog
import io.github.artcraftandroid.procraft.canvas.CanvasViewModel
import io.github.artcraftandroid.procraft.canvas.MAX_PUBLICATION_SIDE
import io.github.artcraftandroid.procraft.canvas.PublicationFile
import io.github.artcraftandroid.procraft.canvas.PublicationFormat
import io.github.artcraftandroid.procraft.canvas.PublicationOptions
import io.github.artcraftandroid.procraft.canvas.publicationSize
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun PublicationExportDialog(vm: CanvasViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (sourceWidth, sourceHeight) = remember { vm.canvasSize() }
    var size by remember { mutableStateOf(minOf(2048, maxOf(sourceWidth, sourceHeight)).toString()) }
    var format by remember { mutableStateOf(PublicationFormat.JPEG) }
    var quality by remember { mutableStateOf(90) }
    var ready by remember { mutableStateOf<PublicationFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val presetPrefs = remember(context) { context.getSharedPreferences("publication_presets", 0) }
    var presets by remember(presetPrefs) {
        mutableStateOf(presetPrefs.all.mapNotNull { (name, value) ->
            runCatching {
                val json = JSONObject(value as String)
                val side = json.getInt("side").also { require(it in 1..MAX_PUBLICATION_SIDE) }
                val quality = json.getInt("quality").also { require(it in 1..100) }
                name to PublicationOptions(side, PublicationFormat.valueOf(json.getString("format")), quality)
            }.getOrNull()
        }.toMap())
    }
    var showPresets by remember { mutableStateOf(false) }
    var namePreset by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    val maxSide = size.toIntOrNull()?.takeIf { it in 1..MAX_PUBLICATION_SIDE && sourceWidth > 0 && sourceHeight > 0 }

    fun clearResult() {
        ready?.file?.let { it.delete(); it.parentFile?.delete() }
        ready = null
        error = null
    }
    fun dismiss() {
        if (!busy) {
            clearResult()
            close()
        }
    }

    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text("Export for publishing") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create an sRGB copy. Your layered artwork stays unchanged.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        TextButton(enabled = !busy && presets.isNotEmpty(), onClick = { showPresets = true }) {
                            Text("Export presets")
                        }
                        DropdownMenu(expanded = showPresets, onDismissRequest = { showPresets = false }) {
                            presets.toSortedMap().forEach { (name, options) ->
                                DropdownMenuItem(text = { Text(name) }, onClick = {
                                    clearResult()
                                    size = options.longSide.toString()
                                    format = options.format
                                    quality = options.quality
                                    showPresets = false
                                })
                            }
                        }
                    }
                    TextButton(enabled = !busy && maxSide != null && !namePreset, onClick = { namePreset = true }) {
                        Text("Save preset")
                    }
                }
                if (namePreset) {
                    OutlinedTextField(presetName, { if (it.length <= 48) presetName = it }, singleLine = true,
                        enabled = !busy, label = { Text("Preset name") })
                    Row {
                        val name = presetName.trim()
                        TextButton(enabled = !busy && name.isNotEmpty() && maxSide != null, onClick = {
                            val options = PublicationOptions(checkNotNull(maxSide), format, quality)
                            val encoded = JSONObject().put("side", options.longSide).put("format", format.name)
                                .put("quality", quality).toString()
                            presetPrefs.edit().putString(name, encoded).apply()
                            presets = presets + (name to options)
                            namePreset = false
                        }) { Text(if (name in presets) "Replace preset" else "Keep preset") }
                        TextButton(onClick = { namePreset = false }) { Text("Cancel") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PublicationFormat.entries.forEach { choice ->
                        FilterChip(selected = choice == format, enabled = !busy, onClick = { clearResult(); format = choice }, label = { Text(choice.name) })
                    }
                }
                OutlinedTextField(
                    value = size,
                    onValueChange = { value ->
                        if (value.length <= 4 && value.all { it in '0'..'9' }) { clearResult(); size = value }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    isError = maxSide == null,
                    label = { Text("Long side (px)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text("1–$MAX_PUBLICATION_SIDE px. Smaller artworks stay at their original size.") },
                )
                maxSide?.let {
                    val (width, height) = ready?.let { file -> file.width to file.height }
                        ?: publicationSize(sourceWidth, sourceHeight, it)
                    Text("Output: $width × $height px")
                }
                if (format == PublicationFormat.JPEG) {
                    Text("JPEG quality: $quality%. Transparent areas become white.")
                    Slider(value = quality.toFloat(), onValueChange = { clearResult(); quality = it.roundToInt() }, enabled = !busy, valueRange = 1f..100f)
                }
                if (busy) Text("Preparing image…")
                ready?.let { Text("File size: ${Formatter.formatShortFileSize(context, it.bytes)}") }
                error?.let { Text(it) }
            }
        },
        dismissButton = { TextButton(onClick = ::dismiss, enabled = !busy) { Text("Close") } },
        confirmButton = {
            TextButton(enabled = maxSide != null && !busy, onClick = {
                val prepared = ready
                if (prepared != null) {
                    try {
                        shareFile(context, prepared.file, format.mime)
                        close()
                    } catch (e: Exception) {
                        AppLog.e("Publication", "sharing the image", e)
                        error = "The Android share menu could not be opened."
                    }
                } else if (maxSide != null) {
                    busy = true
                    error = null
                    val options = PublicationOptions(maxSide, format, quality)
                    scope.launch {
                        try {
                            ready = vm.preparePublication(options)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppLog.e("Publication", "preparing the image", e)
                            error = "The image could not be prepared. Try a smaller size."
                        } finally {
                            busy = false
                        }
                    }
                }
            }) { Text(if (ready == null) "Prepare" else "Share") }
        },
    )
}
