package app.daystride.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.daystride.JournalModel
import app.daystride.Loaded
import app.daystride.R
import app.daystride.data.*
import java.util.Locale

private fun Int.hex() = String.format(Locale.ROOT, "%06X", this and 0xFFFFFF)
private fun Int.hsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(this or 0xFF000000.toInt(), it) }

@Composable
fun ThemePage(model: JournalModel, state: Loaded) {
    val customBlock = remember { BringIntoViewRequester() }
    var mode by rememberSaveable { mutableStateOf(state.prefs.appearance) }
    var accent by rememberSaveable { mutableIntStateOf(state.prefs.accent) }
    var custom by rememberSaveable { mutableStateOf(accent !in themes) }
    var hex by rememberSaveable { mutableStateOf(accent.hex()) }
    var hue by rememberSaveable { mutableFloatStateOf(accent.hsv()[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(accent.hsv()[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(accent.hsv()[2]) }
    fun setRgb(rgb: Int) {
        accent = rgb
        hex = rgb.hex()
        val hsv = rgb.hsv()
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }
    fun setHsv() {
        accent = Color.hsv(hue, saturation, brightness).toArgb() and 0xFFFFFF
        hex = accent.hex()
    }
    LaunchedEffect(mode, accent) { model.preview = mode to accent }
    DisposableEffect(model) { onDispose { model.preview = null } }
    Frame("Appearance", model::back, action = {
        TextButton({ setRgb(DUSK); mode = Appearance.System; custom = false }) { Text("Reset", style = label) }
    }, footer = {
        ActionButton("Apply theme", icon = R.drawable.ic_check, enabled = hex.length == 6 && !model.saving) {
            model.saveTheme(mode, accent)
        }
    }) {
        SurfaceCard {
            Box(Modifier.fillMaxWidth().heightIn(min = 128.dp)) {
                Hills(Modifier.matchParentSize())
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(stringResource(R.string.app_name), style = label, color = Color.White.copy(alpha = .87f))
                    Text(if (custom) "Custom" else themes[accent] ?: "Custom", color = Color.White, style = display)
                    Track(.68f, colors.glow, Modifier.fillMaxWidth(.46f), empty = Color.White.copy(alpha = .2f))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                BadgeIcon(R.drawable.ic_footprints, colors.primary, 36.dp)
                Text("Daily goal", style = strong, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                Box(Modifier.background(colors.primary, CircleShape).padding(horizontal = 17.dp, vertical = 8.dp)) {
                    Text("${state.prefs.steps.grouped()} steps", color = colors.onPrimary, style = label)
                }
            }
        }
        Text("Display", style = section)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Appearance.entries.forEach { item ->
                val active = mode == item
                val color = if (active) colors.primary else colors.muted
                Column(
                    Modifier.weight(1f).clip(controlShape).background(colors.card)
                        .then(if (active) Modifier.border(2.dp, color, controlShape) else Modifier)
                        .clickable { mode = item }.semantics { selected = active }.padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Glyph(when (item) {
                        Appearance.Light -> R.drawable.ic_sun
                        Appearance.Dark -> R.drawable.ic_moon_star
                        Appearance.System -> R.drawable.ic_sun_moon
                    }, color)
                    Text(item.name, style = label, color = color)
                }
            }
        }
        Text("Color palette", style = section)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            themes.forEach { (key, name) ->
                val active = !custom && accent == key
                Column(
                    Modifier.weight(1f).clip(controlShape).clickable {
                        custom = false
                        setRgb(key)
                    }.semantics { selected = active }.padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.size(46.dp).then(if (active) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
                            .padding(5.dp).background(rgb(key), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (active) Glyph(R.drawable.ic_check, Color.White, 19.dp) }
                    Text(name, style = caption, color = if (active) colors.primary else colors.muted)
                }
            }
        }
        SurfaceCard {
            InfoRow(R.drawable.ic_swatch_book, "Custom color", if (custom) "#$hex" else "Pick a shade or enter a hex code",
                end = {
                    Box(Modifier.size(34.dp).background(
                        if (custom) Brush.linearGradient(listOf(rgb(accent), rgb(accent)))
                        else Brush.sweepGradient((0..12).map { Color.hsv(it * 30f, .64f, .94f) }),
                        CircleShape,
                    ).border(1.dp, colors.line, CircleShape))
                },
            ) { custom = true }
            if (custom) {
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    customBlock.bringIntoView()
                }
                Column(Modifier.bringIntoViewRequester(customBlock).padding(start = 16.dp, end = 16.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    ColorPad(hue, saturation, brightness) { s, v -> saturation = s; brightness = v; setHsv() }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(14.dp).background(
                            Brush.horizontalGradient((0..12).map { Color.hsv(it * 30f, .78f, .95f) }), CircleShape))
                        Slider(hue, { hue = it; setHsv() }, valueRange = 0f..360f,
                            modifier = Modifier.semantics { contentDescription = "Hue" },
                            colors = SliderDefaults.colors(thumbColor = colors.primary,
                                activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
                    }
                    TextFieldBox(hex, "Hex color", keyboard = KeyboardType.Ascii, maxLength = 7, error = hex.length != 6) { input ->
                        val next = input.removePrefix("#").uppercase(Locale.ROOT)
                        if (next.length <= 6 && next.all { it in "0123456789ABCDEF" }) {
                            hex = next
                            if (next.length == 6) setRgb(next.toInt(16))
                        }
                    }
                    Hint("Text and controls adjust for contrast in both modes.")
                }
            }
        }
    }
}

@Composable
private fun ColorPad(hue: Float, saturation: Float, brightness: Float, update: (Float, Float) -> Unit) {
    val latest by rememberUpdatedState(update)
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    fun choose(pos: Offset) {
        if (bounds.width > 0 && bounds.height > 0) {
            latest((pos.x / bounds.width).coerceIn(0f, 1f), (1f - pos.y / bounds.height).coerceIn(0f, 1f))
        }
    }
    Canvas(Modifier.fillMaxWidth().height(144.dp).clip(controlShape).onSizeChanged { bounds = it }
        .pointerInput(Unit) { detectTapGestures(onTap = ::choose) }
        .pointerInput(Unit) { detectDragGestures(onDragStart = ::choose) { change, _ -> change.consume(); choose(change.position) } }
        .semantics { contentDescription = "Saturation and brightness. You can also type a hex color below." }
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val point = Offset(saturation * size.width, (1f - brightness) * size.height)
        drawCircle(Color.Black.copy(alpha = .3f), 10.dp.toPx(), point, style = Stroke(3.dp.toPx()))
        drawCircle(Color.White, 9.dp.toPx(), point, style = Stroke(2.dp.toPx()))
    }
}
