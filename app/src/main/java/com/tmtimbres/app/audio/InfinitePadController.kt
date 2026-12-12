package com.tmtimbres.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

class InfinitePadController(
    private val sampleRate: Int = 44100
) {
    @Volatile
    private var isRunning = false
    private var workerThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var targetGain: Float = 0.25f
    private var currentGain: Float = 0.0f

    private val rootFreqs = mapOf(
        "C" to 130.81,
        "C#" to 138.59,
        "DB" to 138.59,
        "D" to 146.83,
        "D#" to 155.56,
        "EB" to 155.56,
        "E" to 164.81,
        "F" to 174.61,
        "F#" to 185.00,
        "GB" to 185.00,
        "G" to 196.00,
        "G#" to 207.65,
        "AB" to 207.65,
        "A" to 220.00,
        "A#" to 233.08,
        "BB" to 233.08,
        "B" to 246.94
    )

    @Volatile
    private var currentRootFreq: Double = 130.81

    val notes: List<String> = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun isActive(): Boolean = isRunning

    fun setRootNote(noteName: String) {
        val normalized = noteName.trim().uppercase()
        rootFreqs[normalized]?.let { currentRootFreq = it }
    }

    fun setVolume01(vol: Float) {
        targetGain = vol.coerceIn(0f, 1f) * 0.35f
    }

    fun start(noteName: String = "C", volume01: Float = 0.75f) {
        setRootNote(noteName)
        setVolume01(volume01)
        if (isRunning) return

        val previousThread = workerThread
        if (previousThread != null && previousThread.isAlive) {
            runCatching { previousThread.join(250L) }
        }

        isRunning = true
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        val thread = Thread({
            val buffer = ShortArray(1024)
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
            var lfoPhase = 0.0

            try {
                while (isRunning || currentGain > 0.0005f) {
                    val desired = if (isRunning) targetGain else 0.0f
                    val f1 = currentRootFreq
                    val f2 = f1 * 1.498307 // Quinta justa
                    val f3 = f1 * 2.0      // Oitava

                    for (i in buffer.indices) {
                        currentGain += (desired - currentGain) * 0.00025f

                        lfoPhase += (2.0 * PI * 0.14) / sampleRate
                        if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI
                        val shimmer = 0.85 + 0.15 * sin(lfoPhase)

                        phase1 += (2.0 * PI * f1) / sampleRate
                        phase2 += (2.0 * PI * f2) / sampleRate
                        phase3 += (2.0 * PI * f3) / sampleRate
                        if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                        if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                        if (phase3 > 2.0 * PI) phase3 -= 2.0 * PI

                        val sample = (
                            sin(phase1) * 0.55 +
                                sin(phase1 * 2.0) * 0.12 +
                                sin(phase2) * 0.30 +
                                sin(phase3) * 0.22
                            ) * shimmer * currentGain

                        val pcm = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
                        buffer[i] = pcm
                    }

                    try {
                        track.write(buffer, 0, buffer.size)
                    } catch (_: Exception) {
                        break
                    }
                }
            } finally {
                currentGain = 0.0f
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }, "TmTimbres-InfinitePad").apply {
            isDaemon = true
        }

        workerThread = thread
        thread.start()
    }

    fun stop() {
        isRunning = false
    }
}
