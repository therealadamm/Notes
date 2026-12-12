package com.adam.catat.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

object C {
    val Bg = Color(0xFF0B0E14)
    val Text = Color(0xFFEEF1F6)
    val Soft = Color(0xFFC9CFD9)
    val Secondary = Color(0xFFA9B0BD)
    val Muted = Color(0xFF8A93A3)
    val Faint = Color(0xFF6B7383)
    val Accent = Color(0xFFF2C14E)
    val OnAccent = Color(0xFF1A1405)
    val Danger = Color(0xFFE8716B)
    val Sheet = Color(0xFF1A202B)
}

@Composable
fun CatatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent,
            onPrimary = C.OnAccent,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Sheet,
            onSurface = C.Text,
        ),
        content = content,
    )
}

/** The deep navy room with soft coloured light in it. Glass needs something behind it to bend. */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(C.Bg)
        fun glow(color: Color, x: Float, y: Float, r: Float, a: Float) {
            val c = Offset(x, y)
            drawCircle(
                brush = Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), center = c, radius = r),
                radius = r,
                center = c,
            )
        }
        glow(Color(0xFFF2C14E), size.width * 0.92f, size.height * 0.06f, size.width * 0.8f, 0.22f)
        glow(Color(0xFF4F7FE0), size.width * 0.02f, size.height * 0.46f, size.width * 0.9f, 0.20f)
        glow(Color(0xFFC46FA0), size.width * 0.95f, size.height * 0.94f, size.width * 0.75f, 0.15f)
    }
}

private val edgeLight = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)))

/** Frosted pane for cards: light fill with a brighter top edge, like light catching glass. */
fun Modifier.glass(shape: Shape, strength: Float = 0.06f): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = strength + 0.04f), Color.White.copy(alpha = strength))
        )
    )
    .border(1.dp, edgeLight, shape)

/** Real blurred glass for bars that float over scrolling content. */
fun Modifier.glassBar(state: HazeState, shape: Shape): Modifier = this
    .clip(shape)
    .hazeEffect(state = state) {
        backgroundColor = C.Bg
        tints = listOf(HazeTint(C.Bg.copy(alpha = 0.42f)))
        blurRadius = 26.dp
        noiseFactor = 0.05f
    }
    .border(1.dp, edgeLight, shape)

@Composable
fun CheckBox(done: Boolean) {
    val shape = RoundedCornerShape(7.dp)
    val fill by animateColorAsState(if (done) C.Secondary else Color.Transparent, label = "box")
    Box(
        Modifier.size(22.dp).clip(shape).background(fill)
            .border(1.6.dp, if (done) Color.Transparent else C.Muted, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Filled.Check, contentDescription = null, tint = C.Bg, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, tint: Color = C.Secondary, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun Pill(text: String, painter: Painter?, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val color = if (active) C.Accent else C.Secondary
    Row(
        Modifier.height(40.dp).clip(shape)
            .background(if (active) C.Accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (active) C.Accent.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (painter != null) {
            Icon(painter, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AccentButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(16.dp)).background(C.Accent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = C.OnAccent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(50.dp).clip(shape).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = C.Text, fontSize = 16.sp)
    }
}
