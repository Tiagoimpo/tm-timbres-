package com.tmtimbres.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class TmPalette(
    val id: String, val title: String, val bg: Color, val topBar: Color,
    val card: Color, val scanBanner: Color, val well: Color, val border: Color,
    val accent: Color, val secondary: Color, val green: Color, val red: Color,
    val text: Color, val muted: Color, val ink: Color
) {
    companion object {
        val all = listOf(
            TmPalette("studio", "STUDIO DARK", Color(0xFF050811), Color(0xFF0B1120), Color(0xFF0D1424), Color(0xFF142238), Color(0xFF070B14), Color(0xFF1E2B42), Color(0xFF00D5F2), Color(0xFFFFB300), Color(0xFF00D68F), Color(0xFFFF5B65), Color(0xFFF1F5F9), Color(0xFF8292A8), Color(0xFF050811)),
            TmPalette("neon", "NEON", Color(0xFF090611), Color(0xFF150D24), Color(0xFF1B1030), Color(0xFF26133C), Color(0xFF10091C), Color(0xFF42245F), Color(0xFF00E5FF), Color(0xFFB967FF), Color(0xFF65FFB5), Color(0xFFFF4F9A), Color(0xFFF8F2FF), Color(0xFFAA91C4), Color(0xFF090611)),
            TmPalette("classic", "CLASSIC MIXER", Color(0xFF171A1D), Color(0xFF24292D), Color(0xFF2C3236), Color(0xFF354047), Color(0xFF101416), Color(0xFF465158), Color(0xFF55D98A), Color(0xFFFFC857), Color(0xFF55D98A), Color(0xFFE65B5B), Color(0xFFF2F4F5), Color(0xFF9BA7AD), Color(0xFF101416)),
            TmPalette("stage", "STAGE RED", Color(0xFF0C090A), Color(0xFF1B1012), Color(0xFF241416), Color(0xFF35191D), Color(0xFF120B0D), Color(0xFF51252B), Color(0xFFFF454F), Color(0xFFFFB547), Color(0xFF5FE0A0), Color(0xFFFF454F), Color(0xFFFFF1F2), Color(0xFFB99A9D), Color(0xFF0C090A)),
            TmPalette("light", "LIGHT STUDIO", Color(0xFFE9EEF3), Color(0xFFDCE4EC), Color(0xFFF7F9FB), Color(0xFFE1EAF2), Color(0xFFD2DCE5), Color(0xFFB8C5D0), Color(0xFF087EAA), Color(0xFFB66A00), Color(0xFF16834A), Color(0xFFCB3445), Color(0xFF18232D), Color(0xFF637382), Color(0xFFFFFFFF))
        )
        fun fromId(id: String): TmPalette = all.firstOrNull { it.id == id } ?: all.first()
    }
}

val LocalTmPalette = staticCompositionLocalOf { TmPalette.fromId("studio") }

@Composable
fun TmThemeProvider(palette: TmPalette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTmPalette provides palette, content = content)
}
