package com.tmtimbres.app.model

data class LayerUiState(
    val index: Int,
    val enabled: Boolean = false,
    val sfPath: String = "",
    val sfLabel: String = "",
    val presetIndex: Int = -1,
    val presetName: String = "",
    val minKey: Int = 0,
    val maxKey: Int = 127,
    val octaveOffset: Int = 0,
    val volume01: Float = 1.0f,
    val pan: Float = 0f,
    val brightness01: Float = 0.55f,
    val bass01: Float = 0.5f,
    val mid01: Float = 0.5f,
    val treble01: Float = 0.5f,
    val reverb01: Float = 0.25f
)
