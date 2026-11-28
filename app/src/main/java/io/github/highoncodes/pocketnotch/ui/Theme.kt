package io.github.highoncodes.pocketnotch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Dark, like the black pill, with its glowing pink-violet accents. */
object NotchColors {
    val bg = Color(0xFF0B0B10)
    val card = Color(0xFF16151E)
    val card2 = Color(0xFF1E1C29)
    val line = Color(0xFF2A2836)
    val accent = Color(0xFFFF4D79)
    val violet = Color(0xFF9B6BFF)
    val green = Color(0xFF34D359)
    val orange = Color(0xFFFF9F0A)
    val text = Color(0xFFF4F3F8)
    val dim = Color(0xFFA0A2AE)
    val glow = Brush.horizontalGradient(listOf(Color(0xFFFF4D79), Color(0xFF9B6BFF)))
}

@Composable
fun NotchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NotchColors.accent,
            onPrimary = Color.White,
            secondary = NotchColors.violet,
            background = NotchColors.bg,
            onBackground = NotchColors.text,
            surface = NotchColors.card,
            onSurface = NotchColors.text,
            surfaceVariant = NotchColors.card2,
            onSurfaceVariant = NotchColors.dim,
            outline = NotchColors.line,
            surfaceContainer = NotchColors.card,
            surfaceContainerHigh = NotchColors.card2,
        ),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = NotchColors.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
        modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun NotchCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(NotchColors.card)
            .border(1.dp, NotchColors.line, RoundedCornerShape(20.dp))
    ) { content() }
}

/** A row with a title, a short description and a switch; the whole row toggles. */
@Composable
fun ToggleRow(title: String, desc: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) NotchColors.text else NotchColors.dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (desc != null) Text(desc, color = NotchColors.dim, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
        }
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = NotchColors.accent, checkedThumbColor = Color.White),
        )
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).size(width = 1.dp, height = 1.dp).background(NotchColors.line))
}

/** A soft glowing status dot. */
@Composable
fun StatusDot(color: Color) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.size(width = 0.dp, height = h.dp))

@Composable
fun HGap(w: Int) = Spacer(Modifier.width(w.dp))

val Spaced = Arrangement.spacedBy(10.dp)
