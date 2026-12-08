package io.github.artcraftandroid.procraft.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.procraft.canvas.CanvasViewModel
import io.github.artcraftandroid.procraft.canvas.StudyColors
import io.github.artcraftandroid.procraft.canvas.StudyLight
import kotlin.math.roundToInt

@Composable
internal fun LightStudyPanel(vm: CanvasViewModel, availableWidth: Dp, availableHeight: Dp) {
    val starting = vm.lightStudyBase
    var base by remember(starting) { mutableIntStateOf(starting) }
    var lightColor by remember { mutableIntStateOf(0xffdfac) }
    var shadowColor by remember { mutableIntStateOf(0x524362) }
    var contrast by remember { mutableFloatStateOf(0.83f) }
    var light by remember { mutableStateOf(StudyLight.aimedAt(-0.72f, -0.56f)) }
    var aiming by remember { mutableStateOf(false) }
    var assigning by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    if (!vm.lightStudyOpen || vm.barsHidden || vm.cropRect != null) return

    val width = (availableWidth - 20.dp).coerceIn(220.dp, 308.dp)
    val top = Pc.barShown + 10.dp
    val maxHeight = (availableHeight - top - 12.dp).coerceAtLeast(138.dp)
    val density = LocalDensity.current
    val rangeX = with(density) { (availableWidth - width - 16.dp).toPx().coerceAtLeast(0f) }
    val rangeY = with(density) { (maxHeight - 390.dp).toPx().coerceAtLeast(0f) }
    val ink = if (Pc.light) Color(0xff252a32) else Color(0xffeef0f2)
    val card = if (Pc.light) Color(0xfff5f2ec) else Color(0xff272b34)
    val stroke = if (Pc.light) Color(0xffd1c7b7) else Color(0xff505363)
    val emphasis = if (Pc.light) Color(0xff35506b) else Color(0xffb9d8fa)
    val colors = StudyColors(base, lightColor, shadowColor, contrast)

    Surface(
        modifier = Modifier.offset(x = 8.dp, y = top).offset {
            IntOffset((rangeX + drag.x).coerceIn(0f, rangeX).roundToInt(), drag.y.coerceIn(0f, rangeY).roundToInt())
        }.width(width).pointerInput(Unit) {
            awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() }
        },
        shape = RoundedCornerShape(16.dp), color = card, contentColor = ink,
        shadowElevation = 11.dp, border = androidx.compose.foundation.BorderStroke(1.dp, stroke),
    ) {
        Column(Modifier.heightIn(max = maxHeight).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Light Study", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(vertical = 11.dp).pointerInput(rangeX, rangeY) {
                        detectDragGestures { change, delta ->
                            change.consume()
                            drag = Offset((drag.x + delta.x).coerceIn(-rangeX, 0f), (drag.y + delta.y).coerceIn(0f, rangeY))
                        }
                    },
                )
                TextButton(onClick = vm::closeLightStudy) { Text("Close", color = emphasis) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { aiming = false }) { Text("Pick tone", color = emphasis, fontWeight = if (!aiming) FontWeight.Bold else FontWeight.Normal) }
                    TextButton(onClick = { aiming = true }) { Text("Aim light", color = emphasis, fontWeight = if (aiming) FontWeight.Bold else FontWeight.Normal) }
                }
                StudySphere(colors, light, aiming, onAim = { light = it }, onPick = vm::setRgb)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Shadow" to colors.tone(0f), "Midtone" to base, "Light" to colors.tone(1f)).forEach { (label, rgb) ->
                        Column(Modifier.weight(1f).clickable { vm.setRgb(rgb) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(27.dp).clip(RoundedCornerShape(5.dp))
                                .background(studyColor(rgb)).border(1.dp, stroke, RoundedCornerShape(5.dp)))
                            Text(label, fontSize = 11.sp)
                        }
                    }
                }
                Text("Contrast ${(contrast * 100).roundToInt()}%", fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
                Slider(value = contrast, onValueChange = { contrast = it }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Box {
                        TextButton(onClick = { assigning = true }) { Text("Use brush color", color = emphasis) }
                        DropdownMenu(expanded = assigning, onDismissRequest = { assigning = false }) {
                            DropdownMenuItem(text = { Text("Set base color") }, onClick = { base = vm.colorRgb(); assigning = false })
                            DropdownMenuItem(text = { Text("Set light color") }, onClick = { lightColor = vm.colorRgb(); assigning = false })
                            DropdownMenuItem(text = { Text("Set shadow color") }, onClick = { shadowColor = vm.colorRgb(); assigning = false })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(studyColor(vm.colorRgb())))
                        Text("Brush color", fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudySphere(colors: StudyColors, light: StudyLight, aiming: Boolean, onAim: (StudyLight) -> Unit, onPick: (Int) -> Unit) {
    val aim by rememberUpdatedState(onAim)
    val pick by rememberUpdatedState(onPick)
    val latestLight by rememberUpdatedState(light)
    val latestColors by rememberUpdatedState(colors)
    val image = remember(colors, light) {
        val side = 128
        val ramp = IntArray(256) { colors.tone(it / 255f) or 0xff000000.toInt() }
        val pixels = IntArray(side * side) { index ->
            val x = ((index % side) + 0.5f) * 2 / side - 1f
            val y = ((index / side) + 0.5f) * 2 / side - 1f
            light.sphereTone(x, y)?.let { ramp[(it * 255).roundToInt()] } ?: 0
        }
        Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(Modifier.size(137.dp).pointerInput(aiming) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pointer = down.id
            fun at(point: Offset) {
                val x = 2 * point.x / size.width - 1
                val y = 2 * point.y / size.height - 1
                if (aiming) aim(StudyLight.aimedAt(x, y))
                else latestLight.sphereTone(x, y)?.let { pick(latestColors.tone(it)) }
            }
            down.consume()
            at(down.position)
            do {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == pointer } ?: break
                change.consume()
                if (change.pressed) at(change.position)
            } while (change.pressed)
        }
    }) {
        Image(image, if (aiming) "Drag to move the light" else "Tap the sphere to pick a tone", Modifier.matchParentSize())
        if (aiming) Canvas(Modifier.matchParentSize()) {
            val at = Offset((light.x + 1) * size.width / 2, (light.y + 1) * size.height / 2)
            drawCircle(Color.Black.copy(alpha = 0.65f), radius = 6.dp.toPx(), center = at, style = Stroke(2.dp.toPx()))
            drawCircle(Color.White, radius = 5.dp.toPx(), center = at, style = Stroke(1.4.dp.toPx()))
        }
    }
}

private fun studyColor(rgb: Int) = Color(rgb or 0xff000000.toInt())
