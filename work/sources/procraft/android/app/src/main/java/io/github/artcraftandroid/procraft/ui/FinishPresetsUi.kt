package io.github.artcraftandroid.procraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.procraft.canvas.CanvasViewModel
import kotlin.math.roundToInt

private enum class FinishPreset(val label: String, val filter: String, val value: Float) {
    WARM("Warm light", "temperature", 0.28f),
    COOL("Cool dusk", "temperature", -0.30f),
    VALUE("Value check", "saturation", -1f),
}

@Composable
internal fun FinishPresetsDialog(vm: CanvasViewModel, close: () -> Unit) {
    var preset by remember { mutableStateOf(FinishPreset.WARM) }
    var strength by remember { mutableStateOf(1f) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Finish presets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (item in FinishPreset.entries) {
                    FilterChip(preset == item, { preset = item; failed = false }, { Text(item.label) })
                }
                Text("Strength: ${(strength * 100).roundToInt()}%")
                Slider(value = strength, onValueChange = { strength = it })
                Text(if (failed) "The effect layer could not be added."
                    else "Adds an editable filter above the selected layer. Hide it in Layers to compare.")
            }
        },
        confirmButton = {
            TextButton(enabled = strength > 0f, onClick = {
                if (vm.applyFinishPreset(preset.filter, preset.label, preset.value * strength)) close()
                else failed = true
            }) { Text("Add effect layer") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}
