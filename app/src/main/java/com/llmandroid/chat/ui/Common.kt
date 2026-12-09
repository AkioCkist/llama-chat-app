package com.llmandroid.chat.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.llmandroid.chat.DeviceStats
import com.llmandroid.chat.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Google Drive palette (also used by the app icon)
val DriveBlue = Color(0xFF3388FF)
val DriveGreen = Color(0xFF11B95C)
val DriveYellow = Color(0xFFFFC800)
val DriveSky = Color(0xFF7AC8FF)
val DriveLavender = Color(0xFFA9A6FF)
// darker shades of the same hues, for text on light tints
val BlueInk = Color(0xFF1A6CE8)
val GreenInk = Color(0xFF0A8A43)
val YellowInk = Color(0xFF9A7200)
val LavenderInk = Color(0xFF6A64E0)

val Ink = Color(0xFF1B1D29)
val Muted = Color(0xFF6B7080)
val PageBg = Color(0xFFF6F8FC)
val Danger = Color(0xFFD93025)
val Blue = DriveBlue

/** Translucent white "glass" without blur: blur is costly on a phone that also runs the model. */
val Glass = Color.White.copy(alpha = 0.72f)
val GlassStrong = Color.White.copy(alpha = 0.92f)
val BrandBrush = Brush.linearGradient(listOf(DriveGreen, DriveBlue))
val Card24 = RoundedCornerShape(24.dp)

fun Modifier.glass(shape: Shape = Card24, color: Color = Glass): Modifier =
    background(color, shape).border(1.dp, Color.White, shape)

/**
 * Soft pastel background (blue, green, yellow, lavender glows). Drawn in its own layer from cached
 * brushes, so it is rasterised once and never redrawn while chat text streams on top of it.
 */
@Composable
fun AppBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Spacer(
            Modifier.fillMaxSize().graphicsLayer { }.drawWithCache {
                val w = size.width
                val h = size.height
                val r = maxOf(w, h)
                fun glow(c: Color, a: Float, x: Float, y: Float, k: Float) =
                    Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), Offset(x, y), r * k)
                val glows = listOf(
                    glow(DriveSky, 0.38f, 0f, 0f, 0.65f),
                    glow(DriveLavender, 0.26f, w, h * 0.05f, 0.5f),
                    glow(DriveGreen, 0.14f, w, h * 0.55f, 0.55f),
                    glow(DriveYellow, 0.20f, 0f, h, 0.6f),
                )
                onDrawBehind {
                    drawRect(PageBg)
                    glows.forEach { drawRect(it) }
                }
            },
        )
        content()
    }
}

@Composable
fun CircleButton(
    icon: ImageVector, desc: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = Ink,
) {
    Box(
        modifier.size(size).clip(CircleShape).glass(CircleShape, GlassStrong).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, Modifier.size(20.dp), tint = tint) }
}

/** The app logo (recoloured "Vision" eye) in a white disc. */
@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_logo), null, Modifier.size(size * 0.72f))
    }
}

/** Small tinted label, e.g. "Q4_K_M". */
@Composable
fun Tag(text: String, color: Color, ink: Color) {
    Text(
        text,
        Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1,
    )
}

/** Temperature and RAM in one glass chip. */
@Composable
fun DeviceChip(s: DeviceStats, modifier: Modifier = Modifier) {
    Row(
        modifier.glass(RoundedCornerShape(50), GlassStrong).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        s.batteryTempC?.let { t ->
            val hot = t >= 40f
            Icon(Icons.Outlined.Thermostat, null, Modifier.size(16.dp), tint = if (hot) Danger else YellowInk)
            Text(
                String.format(Locale.US, "%.0f°", t), style = MaterialTheme.typography.labelLarge,
                color = if (hot) Danger else Ink,
            )
            Spacer(Modifier.size(6.dp))
        }
        Icon(Icons.Outlined.Memory, null, Modifier.size(16.dp), tint = BlueInk)
        Text(
            "${fmtGb(s.usedRamBytes)}/${fmtGb(s.totalRamBytes)} GB",
            style = MaterialTheme.typography.labelLarge, color = Ink, fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun IconText(icon: ImageVector, text: String, modifier: Modifier = Modifier, tint: Color = Muted) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(text, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val GB = 1024.0 * 1024 * 1024
private const val MB = 1024.0 * 1024

fun fmtBytes(b: Long): String = when {
    b < 0 -> "?"
    b >= GB -> String.format(Locale.US, "%.1f GB", b / GB)
    else -> String.format(Locale.US, "%.0f MB", b / MB)
}

fun fmtGb(b: Long): String = String.format(Locale.US, "%.1f", b / GB)

fun fmtCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1e6).replace(".0M", "M")
    n >= 1_000 -> "${n / 1000}K"
    else -> n.toString()
}

/** "2024-09-20T06:31:38.000Z" -> "09/2024" */
fun fmtHfDate(iso: String): String =
    if (iso.length >= 7) "${iso.substring(5, 7)}/${iso.substring(0, 4)}" else ""

fun fmtEta(sec: Double): String = when {
    sec < 60 -> "${sec.toInt()} giây"
    sec < 3600 -> String.format(Locale.US, "%.1f phút", sec / 60)
    else -> String.format(Locale.US, "%.1f giờ", sec / 3600)
}

fun fmtTime(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
