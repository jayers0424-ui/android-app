package com.crownloop.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crownloop.engine.CardType
import com.crownloop.engine.Region

/** Placeholder cartoon palette: bright, saturated, thick dark outlines. */
object Palette {
    val ink = Color(0xFF2B2140)
    val parchment = Color(0xFFFFF4DC)
    val table = Color(0xFF7FC8A9)
    val gold = Color(0xFFFFC93C)

    val players = listOf(Color(0xFF3D8BFF), Color(0xFFFF5A5F), Color(0xFF4CC26B), Color(0xFFB266FF))

    fun region(r: Region) = when (r) {
        Region.THORNWOOD -> Color(0xFF8BD17C)
        Region.SALTMARSH -> Color(0xFF7FD6E8)
        Region.EMBERPEAKS -> Color(0xFFFF9F6B)
        Region.GOLDENREACH -> Color(0xFFFFE27A)
        Region.MISTVALE -> Color(0xFFC6B8F2)
        Region.SKYCROWN -> Color(0xFFA9C8FF)
    }

    fun cardType(t: CardType) = when (t) {
        CardType.CREATURE -> Color(0xFFFF8A80)
        CardType.EQUIPMENT -> Color(0xFFB0BEC5)
        CardType.SPELL -> Color(0xFFCE93D8)
        CardType.SUPPORT -> Color(0xFFFFE082)
    }

    fun cardIcon(t: CardType) = when (t) {
        CardType.CREATURE -> "🗡️" // dagger
        CardType.EQUIPMENT -> "🛡️" // shield
        CardType.SPELL -> "✨" // sparkles
        CardType.SUPPORT -> "💰" // money bag
    }
}

@Composable
fun CrownloopTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF6A4CFF),
            secondary = Palette.gold,
            background = Palette.table,
            surface = Palette.parchment,
            onSurface = Palette.ink,
        ),
        content = content,
    )
}
