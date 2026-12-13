package com.tmtimbres.app.ui.tabs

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmtimbres.app.gallery.GalleryCatalogPresets
import com.tmtimbres.app.gallery.GalleryDownloadPreset

internal val AppBg = Color(0xFF050811)
internal val AppCard = Color(0xFF0B1120)
internal val AppWell = Color(0xFF070B14)
internal val AppBorder = Color(0xFF1E2B42)
internal val AppCyan = Color(0xFF00E5FF)
internal val AppAmber = Color(0xFFFFB300)
internal val AppGreen = Color(0xFF00E676)
internal val AppText = Color(0xFFF1F5F9)
internal val AppMuted = Color(0xFF64748B)
internal val AppInk = Color(0xFF050811)

@Composable
internal fun SetupsTab(
    timbreCount: Int,
    activeSceneName: String,
    savedScenesCount: Int,
    soundFontsDirPath: String,
    activeDownloadIds: List<String>,
    isPresetInGallery: (String) -> Boolean,
    onImportSingleSf2: () -> Unit,
    onPickSf2Folder: () -> Unit,
    onDownloadPreset: (GalleryDownloadPreset) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(AppBg, Color(0xFF080E1C))
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppCard)
                .border(1.dp, AppCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "BIBLIOTECA DE TIMBRES (.SF2) · $timbreCount SALVOS",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppCyan
            )

            Text(
                text = "Cena ativa: $activeSceneName · Cenas salvas no disco: $savedScenesCount",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = AppAmber
            )

            Text(
                text = "Armazenamento interno: $soundFontsDirPath",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = AppGreen,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(AppGreen)
                        .clickable { onImportSingleSf2() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+SF2 (IMPORTAR)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppInk
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(AppWell)
                        .border(1.dp, AppCyan, RoundedCornerShape(7.dp))
                        .clickable { onPickSf2Folder() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "PASTA .SF2",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppCyan
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppCard)
                .border(1.dp, AppAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "BAIXAR TIMBRES PARA A GALERIA",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = AppAmber
            )

            GalleryCatalogPresets.forEach { preset ->
                val alreadyInGallery = isPresetInGallery(preset.presetName)
                val isDownloading = activeDownloadIds.contains(preset.id)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppWell)
                        .border(0.8.dp, AppBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = preset.presetName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${preset.category} · ${preset.fileName}",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AppMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (alreadyInGallery) AppWell else AppAmber)
                            .border(
                                0.9.dp,
                                if (alreadyInGallery) AppGreen else AppAmber,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable(enabled = !isDownloading) {
                                onDownloadPreset(preset)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = when {
                                isDownloading -> "BAIXANDO..."
                                alreadyInGallery -> "NA GALERIA"
                                else -> "BAIXAR P/ GALERIA"
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = if (alreadyInGallery) AppGreen else AppInk
                        )
                    }
                }
            }
        }
    }
}
