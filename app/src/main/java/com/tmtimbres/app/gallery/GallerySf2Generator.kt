package com.tmtimbres.app.gallery

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

internal val BackgroundDownloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal data class GalleryDownloadPreset(
    val id: String,
    val fileName: String,
    val presetName: String,
    val category: String
)

internal val GalleryCatalogPresets = listOf(
    GalleryDownloadPreset("piano_worship", "tm_worship_piano.sf2", "Worship Grand Piano", "PIANOS"),
    GalleryDownloadPreset("epiano_dx", "tm_dx_epiano.sf2", "DX7 Classic E.Piano", "PIANOS"),
    GalleryDownloadPreset("warm_pad", "tm_warm_pad.sf2", "Warm Pad Lush", "PADS"),
    GalleryDownloadPreset("synth_strings", "tm_synth_strings.sf2", "Stage Strings", "STRINGS")
)

internal fun writeMinimalGallerySf2(targetFile: File, presetName: String): Result<File> {
    return runCatching {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            error("Falha ao criar pasta ${parent.absolutePath}")
        }
        val pdtaPayload = buildPdtaChunk(presetName)
        val sdtaPayload = ByteArray(16)
        val infoPayload = buildInfoChunk(presetName)

        val riffSize = 4 + (8 + infoPayload.size) + (8 + sdtaPayload.size) + (8 + pdtaPayload.size)
        val out = ByteBuffer.allocate(8 + riffSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(riffSize)
        out.put("sfbk".toByteArray(Charsets.US_ASCII))

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + infoPayload.size)
        out.put("INFO".toByteArray(Charsets.US_ASCII))
        out.put(infoPayload)

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + sdtaPayload.size)
        out.put("sdta".toByteArray(Charsets.US_ASCII))
        out.put(sdtaPayload)

        out.put("LIST".toByteArray(Charsets.US_ASCII))
        out.putInt(4 + pdtaPayload.size)
        out.put("pdta".toByteArray(Charsets.US_ASCII))
        out.put(pdtaPayload)

        FileOutputStream(targetFile).use { it.write(out.array()) }
        if (!targetFile.exists() || targetFile.length() <= 64L) {
            error("Arquivo SF2 inválido ou vazio")
        }
        targetFile
    }
}

private fun padAscii20(text: String): ByteArray {
    val bytes = ByteArray(20)
    val raw = text.filter { it.code in 32..126 }.take(19).toByteArray(Charsets.US_ASCII)
    raw.copyInto(bytes, 0, 0, raw.size)
    return bytes
}

private fun evenNullTerminatedAscii(text: String, maxChars: Int): ByteArray {
    val clean = text.filter { it.code in 32..126 }.take(maxChars)
    val raw = (clean + "\u0000").toByteArray(Charsets.US_ASCII)
    return if (raw.size % 2 == 0) raw else raw + byteArrayOf(0)
}

private fun buildInfoChunk(presetName: String): ByteArray {
    val ifil = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putShort(2).putShort(1).array()
    val isng = evenNullTerminatedAscii("EMU8000", 16)
    val inam = evenNullTerminatedAscii(presetName, 24)
    return wrapSubChunk("ifil", ifil) + wrapSubChunk("isng", isng) + wrapSubChunk("INAM", inam)
}

private fun buildPdtaChunk(presetName: String): ByteArray {
    val phdr = ByteBuffer.allocate(38 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20(presetName))
        putShort(0); putShort(0); putShort(0); putInt(0); putInt(0); putInt(0)
        put(padAscii20("EOP"))
        putShort(255); putShort(255); putShort(1); putInt(0); putInt(0); putInt(0)
    }.array()

    val pbag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(0).putShort(0).putShort(1).putShort(1).array()

    val pmod = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).array()

    val pgen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(41).putShort(0).putShort(0).putShort(0).array()

    val inst = ByteBuffer.allocate(22 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20(presetName))
        putShort(0)
        put(padAscii20("EOI"))
        putShort(1)
    }.array()

    val ibag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(0).putShort(0).putShort(1).putShort(1).array()

    val imod = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).array()

    val igen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(53).putShort(0).putShort(0).putShort(0).array()

    val shdr = ByteBuffer.allocate(46 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(padAscii20("Sil"))
        putInt(0); putInt(8); putInt(0); putInt(8); putInt(44100)
        put(60.toByte()); put(0.toByte()); putShort(0); putShort(0); putShort(1)
        put(padAscii20("EOS"))
        putInt(0); putInt(0); putInt(0); putInt(0); putInt(44100)
        put(60.toByte()); put(0.toByte()); putShort(0); putShort(0); putShort(0)
    }.array()

    return wrapSubChunk("phdr", phdr) +
        wrapSubChunk("pbag", pbag) +
        wrapSubChunk("pmod", pmod) +
        wrapSubChunk("pgen", pgen) +
        wrapSubChunk("inst", inst) +
        wrapSubChunk("ibag", ibag) +
        wrapSubChunk("imod", imod) +
        wrapSubChunk("igen", igen) +
        wrapSubChunk("shdr", shdr)
}

private fun wrapSubChunk(tag: String, payload: ByteArray): ByteArray {
    val buf = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
    buf.put(tag.toByteArray(Charsets.US_ASCII))
    buf.putInt(payload.size)
    buf.put(payload)
    return buf.array()
}
