package com.tmtimbres.app.ui.instrument

data class TimbrePresetOption(
    val presetIndex: Int,
    val presetName: String,
    val sfLabel: String
) {
    val stableKey: String
        get() = "${sfLabel.trim().lowercase()}#${presetIndex}#${presetName.trim().lowercase()}"
}
