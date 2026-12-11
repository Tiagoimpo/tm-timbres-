package com.tmtimbres.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.GospelRhythm
import com.tmtimbres.app.model.PadPresetItem
import com.tmtimbres.app.model.RecordedEvent
import com.tmtimbres.app.model.StemTrackUi
import com.tmtimbres.app.ui.tabs.DrumEffectPadItem
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TmPlaybackController(
    private val context: Context,
    private val onNoteOn: (Int, Float) -> Unit,
    private val onNoteOff: (Int) -> Unit,
    private val onAllNotesOff: () -> Unit
) {
    private val rhythmHandler = Handler(Looper.getMainLooper())
    private val dawHandler = Handler(Looper.getMainLooper())

    private var effectPlayer: MediaPlayer? = null
    private var micPlayer: MediaPlayer? = null

    private val heldKeys = mutableSetOf<Int>()
    private val sustainedNotes = mutableSetOf<Int>()

    var sustainActive: Boolean = false
        private set

    val activePadNotes = mutableListOf<Int>()
    var activePadKey: String? = null
        private set

    var rhythmOn: Boolean = false
        private set
    private var rhythmStep: Int = 0

    var playingDaw: Boolean = false
        private set

    fun noteOn(note: Int, velocity: Float) {
        val clamped = note.coerceIn(0, 127)
        sustainedNotes.remove(clamped)
        heldKeys.add(clamped)
        onNoteOn(clamped, velocity)
    }

    fun noteOff(note: Int) {
        val clamped = note.coerceIn(0, 127)
        heldKeys.remove(clamped)
        if (sustainActive) {
            sustainedNotes.add(clamped)
        } else {
            sustainedNotes.remove(clamped)
            onNoteOff(clamped)
        }
    }

    fun setSustainPedal(pressed: Boolean) {
        sustainActive = pressed
        if (!pressed) {
            val toRelease = (sustainedNotes + heldKeys).toList()
            sustainedNotes.clear()
            heldKeys.clear()
            toRelease.forEach { n -> onNoteOff(n) }
            onAllNotesOff()
        }
    }

    fun handleControlChange(cc: Int, value: Int) {
        if (cc == 64) {
            setSustainPedal(value.coerceIn(0, 127) >= 64)
        }
    }

    fun panicNotes() {
        heldKeys.clear()
        sustainedNotes.clear()
        sustainActive = false
        onAllNotesOff()
    }

    fun releaseActivePads() {
        val notesToStop = activePadNotes.toList()
        activePadNotes.clear()
        activePadKey = null
        notesToStop.forEach { n ->
            heldKeys.remove(n)
            sustainedNotes.remove(n)
            onNoteOff(n)
        }
        runCatching {
            effectPlayer?.stop()
            effectPlayer?.release()
        }
        effectPlayer = null
    }

    fun triggerPad(pad: PadPresetItem, baseVolume01: Float, vel: Float = baseVolume01) {
        releaseActivePads()
        activePadKey = pad.title
        val effectiveVel = (baseVolume01 * vel).coerceIn(0.15f, 1.0f)
        pad.notes.forEach { n ->
            val clamped = n.coerceIn(0, 127)
            activePadNotes.add(clamped)
            noteOn(clamped, effectiveVel)
        }
    }

    fun triggerChromaticNotes(notes: List<Int>, label: String, vel: Float) {
        releaseActivePads()
        activePadKey = label
        val effectiveVel = vel.coerceIn(0.15f, 1.0f)
        notes.forEach { n ->
            val clamped = n.coerceIn(0, 127)
            activePadNotes.add(clamped)
            noteOn(clamped, effectiveVel)
        }
    }

    fun triggerDrumEffectPad(
        fx: DrumEffectPadItem,
        vol: Float,
        customEffectUris: Map<String, String>
    ) {
        val g = vol.coerceIn(0.05f, 1.0f)
        val uriStr = fx.customAudioUri ?: customEffectUris[fx.id]
        if (!uriStr.isNullOrBlank()) {
            runCatching {
                effectPlayer?.stop()
                effectPlayer?.release()
                effectPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, Uri.parse(uriStr))
                    setVolume(g, g)
                    prepare()
                    start()
                }
            }
            return
        }
        val midiNote = when (fx.id) {
            "fx_kick" -> 36
            "fx_snare" -> 38
            "fx_hat_c" -> 42
            "fx_hat_o" -> 46
            "fx_clap" -> 39
            "fx_tom" -> 45
            "fx_crash" -> 49
            "fx_impact" -> 57
            else -> 36
        }
        onNoteOn(midiNote, g)
        dawHandler.postDelayed({ onNoteOff(midiNote) }, 220L)
    }

    fun stopRhythm() {
        rhythmHandler.removeCallbacksAndMessages(null)
        rhythmOn = false
        rhythmStep = 0
        onNoteOff(36)
        onNoteOff(42)
    }

    fun startRhythm(
        rhythm: GospelRhythm,
        bpm: Int,
        rhythmVol: Float,
        muted: Boolean
    ) {
        stopRhythm()
        if (muted || rhythmVol <= 0.02f) return
        rhythmOn = true
        rhythmHandler.post(object : Runnable {
            override fun run() {
                if (!rhythmOn) return
                val total = if (rhythm == GospelRhythm.PENTEC_6_8) 6 else 8
                val s = rhythmStep % total
                val v = (rhythmVol * if (s % 4 == 0) 0.9f else 0.55f).coerceIn(0.15f, 1f)
                onNoteOff(36)
                onNoteOff(42)
                val kick = when (rhythm) {
                    GospelRhythm.ADORA_4_4 -> s == 0 || s == 5
                    GospelRhythm.PENTEC_6_8 -> s == 0 || s == 3
                    GospelRhythm.MARCHA_FORTE -> s % 2 == 0
                    GospelRhythm.BALLAD_GOSPEL -> s == 0 || s == 4 || s == 6
                }
                if (kick) onNoteOn(36, v)
                if (s % 2 == 1 || s == 0) onNoteOn(42, (v * 0.65f).coerceIn(0.12f, 0.85f))
                rhythmStep = (s + 1) % total
                rhythmHandler.postDelayed(
                    this,
                    ((60_000L / bpm.coerceIn(50, 190)) / 2L).coerceAtLeast(90L)
                )
            }
        })
    }

    fun stopDaw() {
        dawHandler.removeCallbacksAndMessages(null)
        playingDaw = false
        runCatching {
            micPlayer?.stop()
            micPlayer?.release()
        }
        micPlayer = null
        panicNotes()
    }

    fun startDaw(tracks: List<DawTrackState>) {
        stopDaw()
        playingDaw = true
        var maxT = 0L
        tracks.filter { !it.muted && it.sourceType != "VOZ / MIC" }.forEach { tr ->
            tr.events.forEach { ev ->
                if (ev.timeMs > maxT) maxT = ev.timeMs
                dawHandler.postDelayed({
                    if (playingDaw) {
                        if (ev.isNoteOn) noteOn(ev.key, ev.velocity) else noteOff(ev.key)
                    }
                }, ev.timeMs)
            }
        }
        val micTrack = tracks.firstOrNull { !it.muted && it.sourceType == "VOZ / MIC" && it.pcmBytes.isNotEmpty() }
        if (micTrack != null) {
            runCatching {
                val tempWav = File(context.cacheDir, "daw_preview_${micTrack.id}.wav")
                val samples = DoubleArray(micTrack.pcmBytes.size / 2) { idx ->
                    val lo = micTrack.pcmBytes[idx * 2].toInt() and 0xFF
                    val hi = micTrack.pcmBytes[idx * 2 + 1].toInt()
                    val s = ((hi shl 8) or lo).toShort().toDouble()
                    (s / 32768.0).coerceIn(-1.0, 1.0)
                }
                val bb = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                val dataSize = samples.size * 2
                bb.put("RIFF".toByteArray(Charsets.US_ASCII))
                bb.putInt(36 + dataSize)
                bb.put("WAVE".toByteArray(Charsets.US_ASCII))
                bb.put("fmt ".toByteArray(Charsets.US_ASCII))
                bb.putInt(16)
                bb.putShort(1)
                bb.putShort(1)
                bb.putInt(44100)
                bb.putInt(88200)
                bb.putShort(2)
                bb.putShort(16)
                bb.put("data".toByteArray(Charsets.US_ASCII))
                bb.putInt(dataSize)
                samples.forEach { bb.putShort((it * Short.MAX_VALUE).toInt().toShort()) }
                FileOutputStream(tempWav).use { it.write(bb.array()) }
                val mp = MediaPlayer().apply {
                    setDataSource(tempWav.absolutePath)
                    prepare()
                    start()
                }
                micPlayer = mp
                maxT = maxOf(maxT, mp.duration.toLong())
            }
        }
        dawHandler.postDelayed({ if (playingDaw) stopDaw() }, maxT + 250L)
    }

    fun playTake(events: List<RecordedEvent>) {
        stopDaw()
        playingDaw = true
        var maxT = 0L
        events.forEach { ev ->
            if (ev.timeMs > maxT) maxT = ev.timeMs
            dawHandler.postDelayed({
                if (playingDaw) {
                    if (ev.isNoteOn) noteOn(ev.key, ev.velocity) else noteOff(ev.key)
                }
            }, ev.timeMs)
        }
        dawHandler.postDelayed({ if (playingDaw) stopDaw() }, maxT + 250L)
    }

    fun syncStems(stems: List<StemTrackUi>, players: Map<Int, MediaPlayer>) {
        val hasSolo = stems.any { it.solo && it.uriString.isNotBlank() }
        stems.forEach { st ->
            val g = if (st.uriString.isBlank() || st.muted || (hasSolo && !st.solo)) {
                0f
            } else {
                st.volume01.coerceIn(0f, 1f)
            }
            runCatching { players[st.id]?.setVolume(g, g) }
        }
    }

    fun releaseAll(players: MutableMap<Int, MediaPlayer>) {
        dawHandler.removeCallbacksAndMessages(null)
        rhythmHandler.removeCallbacksAndMessages(null)
        heldKeys.clear()
        sustainedNotes.clear()
        sustainActive = false
        runCatching {
            effectPlayer?.stop()
            effectPlayer?.release()
            micPlayer?.stop()
            micPlayer?.release()
        }
        effectPlayer = null
        micPlayer = null
        players.values.forEach { runCatching { it.release() } }
        players.clear()
    }
}
