package app.daystride.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.daystride.R
import app.daystride.data.*
import kotlin.math.roundToInt

val cardShape = RoundedCornerShape(23.dp)
val controlShape = RoundedCornerShape(16.dp)
val inset = 20.dp

// Use extra rows and shorter date formats when available space is tight at the user's text scale.
val compact: Boolean
    @Composable get() {
        val density = LocalDensity.current
        return LocalWindowInfo.current.containerSize.width / density.density / density.fontScale < 342f
    }

fun fit(min: Int, max: Int) = TextAutoSize.StepBased(minFontSize = min.sp, maxFontSize = max.sp, stepSize = 1.sp)

@Composable
fun Glyph(
    @DrawableRes id: Int,
    color: Color = colors.ink,
    size: Dp = 22.dp,
    description: String? = null,
) {
    Icon(painterResource(id), contentDescription = description, tint = color, modifier = Modifier.size(size))
}

@Composable
fun RoundButton(
    icon: Int,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = colors.ink,
    fill: Color = colors.card,
    size: Dp = 41.dp,
    enabled: Boolean = true,
    action: () -> Unit,
) {
    IconButton(onClick = action, enabled = enabled, modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
        Box(Modifier.size(size).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(icon, if (enabled) tint else colors.muted.copy(alpha = .5f), if (size >= 40.dp) 21.dp else 18.dp, description)
        }
    }
}

@Composable
fun BadgeIcon(icon: Int, color: Color, diameter: Dp = 43.dp, shape: androidx.compose.ui.graphics.Shape = CircleShape) {
    Box(Modifier.size(diameter).background(colors.tint(color), shape), contentAlignment = Alignment.Center) {
        Glyph(icon, color, diameter * .51f)
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    fill: Color = colors.card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(cardShape).background(fill)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
        content = content,
    )
}

@Composable
fun Line(start: Dp = 0.dp) {
    HorizontalDivider(Modifier.padding(start = start), thickness = 1.dp, color = colors.line)
}

@Composable
fun SectionTitle(text: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 39.dp).padding(start = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = section, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick, contentPadding = PaddingValues(horizontal = 5.dp)) {
            Text(action, style = label)
        }
    }
}

@Composable
fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    enabled: Boolean = true,
    quiet: Boolean = false,
    danger: Boolean = false,
    action: () -> Unit,
) {
    val tint = if (danger) colors.danger else colors.primary
    Button(
        onClick = action,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
        enabled = enabled,
        shape = controlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (quiet) colors.tint(tint) else tint,
            contentColor = if (quiet) tint else if (danger) Color.White else colors.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
    ) {
        if (icon != null) {
            Glyph(icon, LocalContentColor.current, 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = strong, textAlign = TextAlign.Center, maxLines = 2, autoSize = fit(11, 15))
    }
}

@Composable
fun InfoRow(
    icon: Int,
    title: String,
    description: String? = null,
    tint: Color = colors.primary,
    value: String? = null,
    end: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 15.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BadgeIcon(icon, tint, 40.dp, RoundedCornerShape(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = strong)
            if (!description.isNullOrBlank()) Text(description, style = detail, color = colors.muted)
        }
        if (value != null) Text(value, style = label, color = colors.muted, maxLines = 2, modifier = Modifier.widthIn(max = if (compact) 100.dp else 145.dp))
        if (end != null) end() else if (onClick != null) Glyph(R.drawable.ic_chevron_right, colors.muted, 17.dp)
    }
}

@Composable
fun SwitchRow(
    icon: Int, title: String, description: String? = null, value: Boolean,
    onChange: (Boolean) -> Unit,
) {
    InfoRow(icon, title, description, end = { Switch(value, onCheckedChange = null) }) { onChange(!value) }
}

@Composable
fun Track(value: Float, tint: Color, modifier: Modifier = Modifier, empty: Color = colors.soft, height: Dp = 7.dp) {
    val fill by animateFloatAsState(value.coerceIn(0f, 1f), tween(420), label = "Progress")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(empty).semantics {
        progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
    }) {
        if (fill > 0f) Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(tint, CircleShape))
    }
}

@Composable
fun TextFieldBox(
    text: String,
    hint: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    suffix: String? = null,
    maxLength: Int = 150,
    multiline: Boolean = false,
    error: Boolean = false,
    onValue: (String) -> Unit,
) {
    OutlinedTextField(
        value = text, onValueChange = {
            if (it.length <= maxLength) onValue(if (multiline) it else it.replace("\n", " "))
        },
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        maxLines = if (multiline) 6 else 1,
        label = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = body.copy(fontWeight = FontWeight.SemiBold),
        modifier = modifier.fillMaxWidth(),
        suffix = if (suffix == null) null else ({ Text(suffix, style = detail) }),
        shape = controlShape, isError = error,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = colors.line, unfocusedContainerColor = colors.card, focusedContainerColor = colors.card
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            imeAction = if (multiline) ImeAction.Default else ImeAction.Next,
        ),
    )
}

@Composable
fun NumberBox(
    value: String, hint: String, modifier: Modifier = Modifier, suffix: String? = null, whole: Boolean = false,
    onChange: (String) -> Unit,
) {
    TextFieldBox(value, hint, modifier, if (whole) KeyboardType.Number else KeyboardType.Decimal, suffix, maxLength = 10) {
        if (it.all { c -> c in '0'..'9' || (!whole && (c == ',' || c == '.')) } && it.count { c -> c == '.' || c == ',' } < 2) {
            onChange(it)
        }
    }
}

@Composable
fun Chip(text: String, active: Boolean, modifier: Modifier = Modifier, icon: Int? = null, click: () -> Unit) {
    val ink = if (active) colors.onPrimary else colors.ink
    Row(
        modifier.clip(CircleShape).background(if (active) colors.primary else colors.card)
            .then(if (active) Modifier else Modifier.border(1.dp, colors.line, CircleShape))
            .clickable(onClick = click).semantics { selected = active }
            .heightIn(min = 42.dp).padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Glyph(icon, ink, 17.dp)
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = ink, style = label, textAlign = TextAlign.Center, maxLines = 1, autoSize = fit(9, 13))
    }
}

@Composable
fun <T> Chips(
    items: List<T>,
    current: T?,
    text: (T) -> String = { it.toString() },
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) { items.forEach { item -> Chip(text(item), current == item) { onSelect(item) } } }
}

@Composable
fun <T> Segments(
    items: List<T>, current: T, text: (T) -> String = { it.toString() }, select: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(colors.soft, controlShape).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val active = item == current
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                    .background(if (active) colors.card else Color.Transparent)
                    .clickable { select(item) }.semantics { selected = active }
                    .heightIn(min = 40.dp).padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text(item), style = label, color = if (active) colors.primary else colors.muted, textAlign = TextAlign.Center, maxLines = 1, autoSize = fit(8, 13))
            }
        }
    }
}

@Composable
fun PageHeader(title: String, back: () -> Unit, action: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(R.drawable.ic_arrow_left, "Back", action = back)
        Spacer(Modifier.width(9.dp))
        Text(title, style = section, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        action()
    }
}

@Composable
fun Frame(
    title: String,
    back: () -> Unit,
    action: @Composable RowScope.() -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        PageHeader(title, back, action)
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(start = inset, end = inset, top = 6.dp, bottom = if (scroll) 24.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
            content = content,
        )
        if (footer != null) Column(Modifier.padding(horizontal = inset, vertical = 12.dp)) { footer() }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = colors.muted) {
    Text(text, color = color, style = detail, modifier = modifier)
}

@Composable
fun Notice(text: String, icon: Int = R.drawable.ic_info, color: Color = colors.primary) {
    Row(
        Modifier.fillMaxWidth().background(colors.tint(color), controlShape).padding(15.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, color, 19.dp)
        Text(text, style = detail, modifier = Modifier.weight(1f))
    }
}

@Composable
fun Confirm(title: String, detail: String, accept: String, dismiss: () -> Unit, destructive: Boolean = false, submit: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) }, text = { Text(detail) },
        confirmButton = {
            TextButton(onClick = submit) { Text(accept, color = if (destructive) colors.danger else colors.primary) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
fun MacroBar(name: String, value: Double, goal: Int, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, style = label)
        Track(value.toFloat() / goal, color, height = 6.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value.roundToInt().toString(), style = label)
            Text(" / ${goal}g", style = small, color = colors.muted)
        }
    }
}

@Composable
fun Macros(day: Day, prefs: Preferences, modifier: Modifier = Modifier) {
    if (compact || listOf(prefs.protein, prefs.carbs, prefs.fat).any { it >= 1000 }) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("Protein", day.protein to prefs.protein, colors.protein),
                Triple("Carbs", day.carbs to prefs.carbs, colors.carbs),
                Triple("Fat", day.fat to prefs.fat, colors.fat),
            ).forEach { (name, values, color) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = label, modifier = Modifier.weight(1f))
                    Text("${values.first.roundToInt()} / ${values.second} g", style = small, color = colors.muted)
                }
                Track(values.first.toFloat() / values.second, color, height = 5.dp)
            }
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MacroBar("Protein", day.protein, prefs.protein, colors.protein, Modifier.weight(1f))
        MacroBar("Carbs", day.carbs, prefs.carbs, colors.carbs, Modifier.weight(1f))
        MacroBar("Fat", day.fat, prefs.fat, colors.fat, Modifier.weight(1f))
    }
}

fun Kind.icon() = when (this) {
    Kind.Food -> R.drawable.ic_utensils
    Kind.Workout -> R.drawable.ic_dumbbell
    Kind.Sleep -> R.drawable.ic_moon
    Kind.Weight -> R.drawable.ic_scale
    Kind.Water -> R.drawable.ic_droplet
    Kind.Steps -> R.drawable.ic_footprints
    Kind.Journal -> R.drawable.ic_smile
}

@Composable
fun Kind.tint() = when (this) {
    Kind.Food -> colors.primary
    Kind.Workout -> colors.orange
    Kind.Steps -> colors.primary
    Kind.Water -> colors.blue
    Kind.Sleep -> colors.purple
    Kind.Weight -> colors.berry
    Kind.Journal -> colors.orange
}
