package com.tmtimbres.app.model

import android.media.midi.MidiDeviceInfo

data class MidiPortOption(
    val id: Int,
    val label: String
)

data class MidiDeviceEntry(
    val id: Int,
    val name: String,
    val info: MidiDeviceInfo
)

data class AudioDeviceEntry(
    val id: Int,
    val label: String,
    val typeName: String,
    val isUsbPlate: Boolean = false
)
