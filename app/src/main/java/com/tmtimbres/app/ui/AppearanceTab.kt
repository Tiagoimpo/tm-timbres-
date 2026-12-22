package com.tmtimbres.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.ui.theme.TmPalette

@Composable
fun AppearanceTab(selectedThemeId: String, onSelectTheme: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(TmPalette.fromId(selectedThemeId).bg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("APARÊNCIA DO TM TIMBRES", color = TmPalette.fromId(selectedThemeId).text, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Text("Escolha um tema. A seleção fica salva neste aparelho.", color = TmPalette.fromId(selectedThemeId).muted, fontSize = 12.sp)
        TmPalette.all.forEach { palette ->
            val selected = selectedThemeId == palette.id
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(if (selected) 2.dp else 1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                    .clickable { onSelectTheme(palette.id) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(palette.bg, palette.accent, palette.secondary, palette.green, palette.red).forEach { swatch ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(swatch).padding(vertical = 15.dp))
                    }
                }
                Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(palette.title, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(if (selected) "ATIVO" else "Toque para aplicar", color = if (selected) palette.accent else palette.muted, fontSize = 10.sp)
                }
                if (selected) Text("✓", color = palette.accent, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
