package com.tmtimbres.app.audio

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.tmtimbres.app.model.DawTrackState
import com.tmtimbres.app.model.RecordedEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

class DawWavExporter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onRequestMicPermission: () -> Unit = {}
) {
    private companion object {
        const val SAMPLE_RATE = 44100
        const val MAX_EXPORT_DURATION_MS = 600_000L
    }

    private var audioRecord: AudioRecord? = null
    private var micThread: Thread? = null

    @Volatile
    private var recordingMic = false
    private val micBufferOut = ByteArrayOutputStream()

    fun startMicCapture() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onRequestMicPermission()
            return
        }
        stopMicCapture()

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        runCatching {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                synchronized(micBufferOut) {
                    micBufferOut.reset()
                }
                recordingMic = true
                audioRecord = rec
                rec.startRecording()

                val thread = Thread({
                    val buf = ByteArray(minBuf)
                    while (recordingMic) {
                        val read = runCatching { rec.read(buf, 0, buf.size) }.getOrDefault(-1)
                        if (read > 0) {
                            synchronized(micBufferOut) {
                                if (recordingMic) {
                                    micBufferOut.write(buf, 0, read)
                                }
                            }
                        } else if (read < 0) {
                            break
                        }
                    }
                }, "TmTimbres-MicCapture").apply {
                    isDaemon = true
                }
                micThread = thread
                thread.start()
            } else {
                rec.release()
            }
        }
    }

    fun stopMicCapture(): ByteArray {
        recordingMic = false
        val currentThread = micThread
        micThread = null
        if (currentThread != null && currentThread.isAlive) {
            runCatching { currentThread.join(250L) }
        }
        val currentRecord = audioRecord
        audioRecord = null
        if (currentRecord != null) {
            runCatching {
                if (currentRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    currentRecord.stop()
                }
            }
            runCatching { currentRecord.release() }
        }
        synchronized(micBufferOut) {
            val out = micBufferOut.toByteArray()
            micBufferOut.reset()
            return out
        }
    }

    fun renderAndExportWav(
        projectName: String,
        tracks: List<DawTrackState>,
        onDone: (String?) -> Unit
    ) {
        scope.launch {
            val exportedLabel = withContext(Dispatchers.IO) {
                runCatching {
                    val activeTracks = tracks.filter { !it.muted }
                    val maxMidiMs = activeTracks
                        .filter { it.sourceType != "VOZ / MIC" }
                        .flatMap { it.events }
                        .maxOfOrNull { ev: RecordedEvent -> ev.timeMs.coerceAtLeast(0L) } ?: 0L
                    val micSamples = activeTracks
                        .filter { it.sourceType == "VOZ / MIC" }
                        .maxOfOrNull { it.pcmBytes.size / 2 } ?: 0
                    val micDurationMs = (micSamples.toLong() * 1000L) / SAMPLE_RATE
                    val totalMs = maxOf(maxMidiMs + 1200L, micDurationMs, 2000L)
                        .coerceAtMost(MAX_EXPORT_DURATION_MS)
                    val totalSamples = ((totalMs * SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(SAMPLE_RATE)
                    val mixBuffer = DoubleArray(totalSamples)

                    activeTracks.filter { it.sourceType == "VOZ / MIC" && it.pcmBytes.size >= 2 }.forEach { tr ->
                        val bb = ByteBuffer.wrap(tr.pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                        var i = 0
                        while (bb.remaining() >= 2 && i < totalSamples) {
                            val s = bb.short / 32768.0
                            mixBuffer[i] = (mixBuffer[i] + s * 0.85).coerceIn(-1.2, 1.2)
                            i++
                        }
                    }

                    activeTracks.filter { it.sourceType != "VOZ / MIC" }.forEach { tr ->
                        val activeMap = mutableMapOf<Int, Pair<Long, Float>>()
                        val sorted = tr.events.sortedBy { ev: RecordedEvent -> ev.timeMs }
                        sorted.forEach { ev: RecordedEvent ->
                            if (ev.isNoteOn) {
                                activeMap[ev.key] = ev.timeMs.coerceAtLeast(0L) to ev.velocity
                            } else {
                                val startPair = activeMap.remove(ev.key)
                                if (startPair != null) {
                                    addSynthNoteToMix(
                                        mixBuffer = mixBuffer,
                                        sampleRate = SAMPLE_RATE,
                                        midiNote = ev.key,
                                        velocity = startPair.second,
                                        startMs = startPair.first,
                                        endMs = ev.timeMs.coerceAtLeast(startPair.first + 90L)
                                    )
                                }
                            }
                        }
                        activeMap.forEach { (key, startPair) ->
                            addSynthNoteToMix(
                                mixBuffer = mixBuffer,
                                sampleRate = SAMPLE_RATE,
                                midiNote = key,
                                velocity = startPair.second,
                                startMs = startPair.first,
                                endMs = (startPair.first + 450L).coerceAtMost(totalMs)
                            )
                        }
                    }

                    val safeTitle = projectName.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "musica_tm" }
                    val fileName = "$safeTitle.wav"

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/TMTimbres")
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                writePcm16WavToStream(out, mixBuffer, SAMPLE_RATE)
                            }
                            values.clear()
                            values.put(MediaStore.Downloads.IS_PENDING, 0)
                            context.contentResolver.update(uri, values, null, null)
                            return@runCatching "Downloads/TMTimbres/$fileName"
                        }
                    }

                    val publicDir = runCatching {
                        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TMTimbres").apply { mkdirs() }
                    }.getOrNull()
                    val targetDir = if (publicDir != null && publicDir.canWrite()) publicDir
                    else File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "TMTimbres").apply { mkdirs() }

                    val outFile = File(targetDir, fileName)
                    FileOutputStream(outFile).use { fos ->
                        writePcm16WavToStream(fos, mixBuffer, SAMPLE_RATE)
                    }
                    outFile.absolutePath
                }.getOrNull()
            }
            onDone(exportedLabel)
        }
    }

    private fun addSynthNoteToMix(
        mixBuffer: DoubleArray,
        sampleRate: Int,
        midiNote: Int,
        velocity: Float,
        startMs: Long,
        endMs: Long
    ) {
        val startIdx = ((startMs * sampleRate) / 1000L).toInt().coerceIn(0, mixBuffer.size - 1)
        val releaseTailSamples = (sampleRate * 0.25).toInt()
        val endIdx = (((endMs * sampleRate) / 1000L).toInt() + releaseTailSamples).coerceIn(startIdx + 1, mixBuffer.size)
        val noteOffIdx = ((endMs * sampleRate) / 1000L).toInt().coerceIn(startIdx + 1, endIdx)
        val freq = 440.0 * 2.0.pow((midiNote - 69) / 12.0)
        val amp = velocity.coerceIn(0.1f, 1.0f) * 0.24

        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toDouble() / sampleRate
            val env = if (i < noteOffIdx) {
                val attack = ((i - startIdx) / (sampleRate * 0.015)).coerceIn(0.0, 1.0)
                attack * (0.65 + 0.35 * exp(-t * 1.4))
            } else {
                val rem = (endIdx - i).toDouble() / releaseTailSamples.coerceAtLeast(1)
                rem.coerceIn(0.0, 1.0) * 0.5
            }
            val wave = sin(2.0 * PI * freq * t) * 0.72 +
                sin(2.0 * PI * freq * 2.0 * t) * 0.20 +
                sin(2.0 * PI * freq * 3.0 * t) * 0.08
            mixBuffer[i] = (mixBuffer[i] + wave * amp * env).coerceIn(-1.2, 1.2)
        }
    }

    private fun writePcm16WavToStream(out: OutputStream, mixBuffer: DoubleArray, sampleRate: Int) {
        val dataSize = mixBuffer.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())

        val chunk = ByteArray(8192)
        val bb = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
        var idx = 0
        while (idx < mixBuffer.size) {
            bb.clear()
            while (bb.remaining() >= 2 && idx < mixBuffer.size) {
                val sample = mixBuffer[idx].coerceIn(-1.0, 1.0)
                bb.putShort((sample * Short.MAX_VALUE).toInt().toShort())
                idx++
            }
            out.write(chunk, 0, bb.position())
        }
        out.flush()
    }
}
