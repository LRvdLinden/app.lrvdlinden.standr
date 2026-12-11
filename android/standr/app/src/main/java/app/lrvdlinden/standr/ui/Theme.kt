package app.lrvdlinden.standr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lrvdlinden.standr.data.Utility

/** Huisstijl van Standr, gelijk aan Theme.swift. */
data class StandrColors(
    val accent: Color,
    val background: Color,
    val card: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val positive: Color,
    val warning: Color,
    val chartCard: Color,
    val chartPill: Color,
    val chartGrid: Color,
    val dark: Boolean,
)

val Roller = Color(0xFF4C6BFF)
val Night = Color(0xFF121726)

private val LightColors = StandrColors(
    accent = Color(0xFF3651E8), background = Color(0xFFF3F4F8), card = Color.White, line = Color(0xFFDDE2EC),
    text = Color(0xFF121726), muted = Color(0xFF5D6578), positive = Color(0xFF1F7A4D), warning = Color(0xFFB25E00),
    chartCard = Color.White, chartPill = Color(0xFFF1F2F6), chartGrid = Color(0xFFE3E5EC), dark = false,
)
private val DarkColors = StandrColors(
    accent = Color(0xFF8A9DFF), background = Color(0xFF0B0E17), card = Color(0xFF161B27), line = Color(0xFF262D3D),
    text = Color(0xFFE9ECF4), muted = Color(0xFF98A0B3), positive = Color(0xFF6FD49B), warning = Color(0xFFFFB45C),
    chartCard = Color(0xFF1C1D26), chartPill = Color(0xFF2A2B36), chartGrid = Color(0xFF3A3C4A), dark = true,
)

val LocalColors = staticCompositionLocalOf { LightColors }

object S {
    val c: StandrColors @Composable get() = LocalColors.current
}

@Composable
fun StandrTheme(appearance: String, content: @Composable () -> Unit) {
    val dark = when (appearance) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(primary = colors.accent, background = colors.background, surface = colors.card)
    else lightColorScheme(primary = colors.accent, background = colors.background, surface = colors.card)
    CompositionLocalProvider(LocalColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

val Utility.icon: ImageVector
    get() = when (this) {
        Utility.STROOM -> Icons.Filled.Bolt
        Utility.GAS -> Icons.Filled.LocalFireDepartment
        Utility.WATER -> Icons.Filled.WaterDrop
        Utility.WARMTE -> Icons.Filled.Thermostat
    }

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(S.c.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = S.c.text, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun UtilityBadge(u: Utility, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.5).dp)).background(u.color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) { Icon(u.icon, contentDescription = null, tint = u.color, modifier = Modifier.size((size * 0.55).dp)) }
}

/** Pil-knop (zoals Homey): gekozen = lichter gevuld. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) S.c.text.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (selected) S.c.text else S.c.muted)
    }
}

@Composable
fun PillRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.clip(CircleShape).background(S.c.text.copy(alpha = 0.06f)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Keuzechip met rand, voor leveranciers. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) S.c.text else Color.Transparent)
            .border(1.dp, if (selected) S.c.text else S.c.line, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) S.c.background else S.c.text)
    }
}

@Composable
fun KeyValue(label: String, value: String, sub: String? = null, valueColor: Color? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = S.c.text)
            if (sub != null) Text(sub, fontSize = 12.sp, color = S.c.muted)
        }
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = valueColor ?: S.c.text)
    }
}
