package io.github.artcraftandroid.procraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.procraft.canvas.CanvasViewModel
import io.github.artcraftandroid.procraft.core.LayerInfo

@Composable
internal fun LayerSearchDialog(vm: CanvasViewModel, onClose: () -> Unit, onSelect: (LayerInfo) -> Unit) {
    var query by remember { mutableStateOf("") }
    var color by remember { mutableStateOf<UInt?>(null) }
    var colorMenu by remember { mutableStateOf(false) }
    var labelHelp by remember { mutableStateOf<String?>(null) }
    val colors = vm.layers.mapNotNull { it.label }.distinct()
    val matches = vm.layers.filter { it.name.contains(query.trim(), ignoreCase = true) && (color == null || color == it.label) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Find layer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Layer name") })
                if (colors.isNotEmpty()) {
                    Box {
                        TextButton(onClick = { colorMenu = true }) {
                            color?.let { LayerLabelDot(it) }
                            Text(if (color == null) "All labels" else "Selected label", Modifier.padding(start = 6.dp))
                        }
                        DropdownMenu(expanded = colorMenu, onDismissRequest = { colorMenu = false }) {
                            DropdownMenuItem(text = { Text("All labels") }, onClick = { color = null; colorMenu = false })
                            colors.forEachIndexed { index, value ->
                                DropdownMenuItem(
                                    text = { Text("Label ${index + 1}") },
                                    leadingIcon = { LayerLabelDot(value) },
                                    onClick = { color = value; colorMenu = false },
                                )
                            }
                        }
                    }
                } else if (labelHelp == null) {
                    TextButton(onClick = {
                        labelHelp = if (vm.enableLayerLabels()) "Use Colour label in a layer's options to assign a label."
                            else "Colour labels are unavailable in this installation."
                    }) { Text("Enable colour labels") }
                }
                labelHelp?.let { Text(it) }
                if (matches.isEmpty()) Text("No matching layers.")
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(matches, key = { it.id.toLong() }) { layer ->
                        Row(Modifier.fillMaxWidth().clickable { onSelect(layer) }.padding(vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            layer.label?.let { LayerLabelDot(it) }
                            Text(layer.name, Modifier.padding(start = if (layer.label == null) 0.dp else 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
private fun LayerLabelDot(color: UInt) {
    Box(Modifier.size(14.dp).background(Color((0xff000000u or color).toInt()), CircleShape))
}
