package com.tmtimbres.app.data

import android.content.Context
import com.tmtimbres.app.model.SavedSfItem
import java.io.File
import java.io.FileOutputStream

data class FactorySfCatalog(
    val items: List<SavedSfItem>,
    val presetsByPath: Map<String, List<String>>
)

object FactorySoundFonts {

    private data class FactorySpec(
        val assetFileName: String,
        val displayName: String,
        val category: String,
        val fallbackPresets: List<String>
    )

    // Coloca estes .sf2 em: app/src/main/assets/factory_sf2/
    private val specs = listOf(
        FactorySpec(
            assetFileName = "stage_pianos.sf2",
            displayName = "Stage Pianos (Fabrica)",
            category = "PIANO",
            fallbackPresets = listOf("Stage Grand", "Bright Concert Piano", "Warm Upright")
        ),
        FactorySpec(
            assetFileName = "ep_organs.sf2",
            displayName = "Rhodes & Drawbar (Fabrica)",
            category = "ORGAN",
            fallbackPresets = listOf("Suitcase EP 73", "Stage Tine EP", "Drawbar Full Organ", "Rotary Jazz Organ")
        ),
        FactorySpec(
            assetFileName = "motion_pads.sf2",
            displayName = "Motion Pads & FM (Fabrica)",
            category = "PAD",
            fallbackPresets = listOf("Lush Analog Pad", "FM Glass Pad", "Warm Swell Strings")
        ),
        FactorySpec(
            assetFileName = "synth_leads_bass.sf2",
            displayName = "Synth Lead & Bass (Fabrica)",
            category = "SYNTH",
            fallbackPresets = listOf("Classic Sync Lead")
        )
    )

    private fun copyAssetSafely(context: Context, assetPath: String, outFile: File): Boolean {
        val tempFile = File(outFile.parentFile, "${outFile.name}.tmp")
        return runCatching {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return@runCatching false
            }
            if (outFile.exists() && !outFile.delete()) {
                tempFile.delete()
                return@runCatching false
            }
            val renamed = tempFile.renameTo(outFile)
            if (!renamed) {
                tempFile.delete()
            }
            renamed && outFile.exists() && outFile.length() > 0L
        }.getOrElse {
            tempFile.delete()
            false
        }
    }

    fun installAndLoadCatalog(
        context: Context,
        extractPresetsFromFile: (File) -> List<String> = { emptyList() }
    ): FactorySfCatalog {
        val targetDir = File(context.filesDir, "factory_sf2").apply { mkdirs() }
        val items = mutableListOf<SavedSfItem>()
        val presetsMap = mutableMapOf<String, List<String>>()

        for (spec in specs) {
            val assetPath = "factory_sf2/${spec.assetFileName}"
            val outFile = File(targetDir, spec.assetFileName)

            val shouldCopy = !outFile.exists() || outFile.length() <= 0L
            if (shouldCopy) {
                copyAssetSafely(context, assetPath, outFile)
            }

            val effectiveFile = if (outFile.exists() && outFile.length() > 0L) outFile else null

            val presets = if (effectiveFile != null) {
                val realPresets = runCatching { extractPresetsFromFile(effectiveFile) }
                    .getOrDefault(emptyList())
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                if (realPresets.isNotEmpty()) realPresets else spec.fallbackPresets
            } else {
                spec.fallbackPresets
            }

            // Usa o caminho real se o arquivo existir, ou uma chave virtual estável caso o .sf2 ainda não esteja em assets
            val keyPath = effectiveFile?.absolutePath ?: "factory://asset/${spec.assetFileName}"

            items += SavedSfItem(
                name = spec.displayName,
                path = keyPath,
                category = spec.category
            )
            presetsMap[keyPath] = presets
        }

        return FactorySfCatalog(items = items, presetsByPath = presetsMap)
    }
}
