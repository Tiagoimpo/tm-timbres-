package com.tmtimbres.app.audio

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.StemTrackState
import kotlin.math.roundToInt

class TmPlaybackController(
    private val context: Context,
    private val onNoteOn: (Int, Float) -> Unit,
    private val onNoteOff: (Int) -> Unit,
    private val onAllNotesOff: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeNotes = LinkedHashSet<Int>()
    private val sustainedNotes = LinkedHashSet<Int>()

    var sustainPedal: Boolean = false
        private set

    var rhythmOn: Boolean = false
        private set

    private var rhythmRunnable: Runnable? = null

    fun noteOn(note: Int, velocity: Float) {
        val n = note.coerceIn(0, 127)
        val vel = velocity.coerceIn(0.05f, 1f)

        // Evita sobrepor a mesma nota em cima dela mesma (principal causa de embaçar repetindo tecla)
        if (activeNotes.contains(n) || sustainedNotes.contains(n)) {
            onNoteOff(n)
            sustainedNotes.remove(n)
        }

        activeNotes.add(n)
        onNoteOn(n, vel)
    }

    fun noteOff(note: Int) {
        val n = note.coerceIn(0, 127)
        activeNotes.remove(n)

        if (sustainPedal) {
            sustainedNotes.add(n)
        } else {
            sustainedNotes.remove(n)
            onNoteOff(n)
        }
    }

    fun setSustainPedal(down: Boolean) {
        if (sustainPedal == down) return
        sustainPedal = down

        if (!down) {
            val toRelease = sustainedNotes.toList()
            sustainedNotes.clear()
            toRelease.forEach { n ->
                if (!activeNotes.contains(n)) {
                    onNoteOff(n)
                }
            }
        }
    }

    fun releaseActivePads() {
        val all = (activeNotes + sustainedNotes).distinct()
        activeNotes.clear()
        sustainedNotes.clear()
        all.forEach { onNoteOff(it) }
    }

    fun panicNotes() {
        sustainPedal = false
        val all = (activeNotes + sustainedNotes).distinct()
        activeNotes.clear()
        sustainedNotes.clear()
        all.forEach { onNoteOff(it) }
        onAllNotesOff()
    }

    fun startRhythm(rhythm: String, bpm: Int, volume: Float, muted: Boolean) {
        stopRhythm()
        if (muted) return
        rhythmOn = true
        val safeBpm = bpm.coerceIn(50, 220)
        val intervalMs = (60_000.0 / safeBpm).roundToInt().coerceAtLeast(180).toLong()
        val vel = (volume.coerceIn(0.1f, 1f) * 0.7f).coerceIn(0.1f, 0.85f)
        var step = 0

        val runnable = object : Runnable {
            override fun run() {
                if (!rhythmOn) return
                val note = when (rhythm.uppercase()) {
                    "GOSPEL", "WORSHIP" -> if (step % 2 == 0) 36 else 43
                    else -> if (step % 4 == 0) 36 else 38
                }
                onNoteOn(note, vel)
                mainHandler.postDelayed({ onNoteOff(note) }, (intervalMs * 0.45f).toLong().coerceAtLeast(70L))
                step++
                mainHandler.postDelayed(this, intervalMs)
            }
        }
        rhythmRunnable = runnable
        mainHandler.post(runnable)
    }

    fun stopRhythm() {
        rhythmOn = false
        rhythmRunnable?.let { mainHandler.removeCallbacks(it) }
        rhythmRunnable = null
    }

    fun stopDaw() {
        // Gancho reservado para parar reprodução de faixas/DAW quando necessário
    }

    fun syncStems(stems: List<StemTrackState>, players: Map<Int, MediaPlayer>) {
        stems.forEachIndexed { idx, stem ->
            val mp = players[idx] ?: return@forEachIndexed
            val vol = if (stem.muted) 0f else stem.volume.coerceIn(0f, 1f)
            runCatching { mp.setVolume(vol, vol) }
        }
    }

    fun releaseAll(players: Map<Int, MediaPlayer>) {
        stopRhythm()
        stopDaw()
        panicNotes()
        players.values.forEach { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }

    fun exportPlaceholder(tracks: List<DawTrackState>): Boolean = tracks.isNotEmpty()
}
