package com.example.data.audio

import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mpg.MPGLib
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

data class WavFormat(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long
)

/**
 * Pure-Java LAME MP3 encoder wrapper (using de.sciss:jump3r mp3 core without javax.sound.sampled).
 * Merges one or more synthesized WAV chunks into a single valid MPEG Layer-3 (.mp3) file.
 */
object WavToMp3Encoder {

    fun parseWavHeader(file: File): WavFormat {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val wave = String(header, 8, 4, Charsets.US_ASCII)
            require(riff == "RIFF" && wave == "WAVE") { "Format WAV tidak valid." }

            var sampleRate = 22050
            var channels = 1
            var bitsPerSample = 16
            var dataOffset = 44L
            var dataSize = (file.length() - 44L).coerceAtLeast(0L)

            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHeader, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        val fmtBytes = ByteArray(min(size, 40L).toInt())
                        raf.readFully(fmtBytes)
                        val buf = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                        buf.short // audioFormat (1 = PCM)
                        channels = (buf.short.toInt() and 0xFFFF).coerceIn(1, 2)
                        sampleRate = buf.int.coerceIn(8000, 48000)
                        buf.int // byteRate
                        buf.short // blockAlign
                        bitsPerSample = (buf.short.toInt() and 0xFFFF).coerceAtLeast(8)
                        val remaining = size - fmtBytes.size
                        if (remaining > 0) raf.seek(raf.filePointer + remaining)
                    }
                    "data" -> {
                        dataOffset = raf.filePointer
                        dataSize = size.coerceAtMost(raf.length() - dataOffset)
                        break
                    }
                    else -> {
                        raf.seek((raf.filePointer + size).coerceAtMost(raf.length()))
                    }
                }
            }
            return WavFormat(sampleRate, channels, bitsPerSample, dataOffset, dataSize)
        }
    }

    /**
     * Encodes one or more PCM WAV files into a single MP3 file.
     * Inserts [pauseMsBetweenChunks] milliseconds of silence between consecutive chunks.
     * Returns total duration in milliseconds.
     */
    fun encodeWavChunksToMp3(
        wavFiles: List<File>,
        outputMp3: File,
        bitrateKbps: Int = 128,
        pauseMsBetweenChunks: Int = 220,
        title: String = "SuaraNusa Audio",
        onProgress: (Float) -> Unit = {}
    ): Long {
        require(wavFiles.isNotEmpty()) { "Tidak ada chunk audio untuk dikonversi." }
        outputMp3.parentFile?.mkdirs()

        val firstFormat = parseWavHeader(wavFiles.first())
        val sampleRate = firstFormat.sampleRate
        val channels = firstFormat.channels

        // Initialize pure-Java LAME modules (no javax.sound dependency)
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val mpg = MPGLib()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)

        val gfp = lame.lame_init()
        gfp.num_channels = channels
        gfp.in_samplerate = sampleRate
        gfp.out_samplerate = sampleRate
        gfp.brate = bitrateKbps.coerceIn(32, 320)
        gfp.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        gfp.quality = 5 // Balanced speed & quality for mobile
        gfp.VBR = VbrMode.vbr_off

        id3.id3tag_init(gfp)
        id3.id3tag_set_title(gfp, title.take(60))
        id3.id3tag_set_artist(gfp, "SuaraNusa TTS")
        id3.id3tag_set_comment(gfp, "Dibuat dengan SuaraNusa")

        val rc = lame.lame_init_params(gfp)
        check(rc >= 0) { "Gagal inisialisasi encoder MP3 (kode $rc)." }

        val chunkSamples = 4096
        val leftBuf = IntArray(chunkSamples)
        val rightBuf = IntArray(chunkSamples)
        val mp3Buf = ByteArray((1.25 * chunkSamples + 7200).toInt())
        val silenceSamples = ((sampleRate.toLong() * pauseMsBetweenChunks) / 1000L).toInt()
        var totalSamplesEncoded = 0L

        BufferedOutputStream(FileOutputStream(outputMp3)).use { out ->
            wavFiles.forEachIndexed { index, wavFile ->
                val fmt = parseWavHeader(wavFile)
                val bytesPerSample = (fmt.bitsPerSample / 8).coerceAtLeast(1)
                val frameBytes = bytesPerSample * fmt.channels
                val rawBuf = ByteArray(chunkSamples * frameBytes)

                RandomAccessFile(wavFile, "r").use { raf ->
                    raf.seek(fmt.dataOffset)
                    var remaining = fmt.dataSize
                    while (remaining >= frameBytes) {
                        val toRead = min(rawBuf.size.toLong(), remaining).toInt()
                        val aligned = (toRead / frameBytes) * frameBytes
                        if (aligned <= 0) break
                        val read = raf.read(rawBuf, 0, aligned)
                        if (read <= 0) break
                        val frames = read / frameBytes

                        for (i in 0 until frames) {
                            val base = i * frameBytes
                            // jump3r's lame_encode_buffer_int multiplies samples by 1/65536f internally
                            val left = readSampleAsInt32(rawBuf, base, bytesPerSample)
                            leftBuf[i] = left
                            rightBuf[i] = if (fmt.channels > 1) {
                                readSampleAsInt32(rawBuf, base + bytesPerSample, bytesPerSample)
                            } else {
                                left
                            }
                        }

                        val encoded = lame.lame_encode_buffer_int(
                            gfp,
                            leftBuf,
                            if (channels == 1) leftBuf else rightBuf,
                            frames,
                            mp3Buf,
                            0,
                            mp3Buf.size
                        )
                        if (encoded > 0) {
                            out.write(mp3Buf, 0, encoded)
                        }
                        totalSamplesEncoded += frames
                        remaining -= read
                    }
                }

                // Insert clean pause silence between multi-part chunks
                if (index < wavFiles.lastIndex && silenceSamples > 0) {
                    var leftSilence = silenceSamples
                    leftBuf.fill(0)
                    rightBuf.fill(0)
                    while (leftSilence > 0) {
                        val batch = min(leftSilence, chunkSamples)
                        val encoded = lame.lame_encode_buffer_int(
                            gfp,
                            leftBuf,
                            if (channels == 1) leftBuf else rightBuf,
                            batch,
                            mp3Buf,
                            0,
                            mp3Buf.size
                        )
                        if (encoded > 0) out.write(mp3Buf, 0, encoded)
                        totalSamplesEncoded += batch
                        leftSilence -= batch
                    }
                }

                onProgress((index + 1).toFloat() / wavFiles.size.toFloat())
            }

            val flushed = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.size)
            if (flushed > 0) out.write(mp3Buf, 0, flushed)
            out.flush()
        }

        lame.lame_close(gfp)
        return ((totalSamplesEncoded * 1000L) / sampleRate.toLong()).coerceAtLeast(100L)
    }

    /**
     * Converts a PCM sample (8, 16, or 24-bit little-endian) into the 32-bit scaled integer
     * range expected by jump3r's [Lame.lame_encode_buffer_int] (16-bit PCM << 16).
     */
    private fun readSampleAsInt32(data: ByteArray, offset: Int, bytesPerSample: Int): Int {
        return when (bytesPerSample) {
            1 -> (((data[offset].toInt() and 0xFF) - 128) shl 24)
            2 -> {
                val lo = data[offset].toInt() and 0xFF
                val hi = data[offset + 1].toInt()
                val sample16 = (hi shl 8) or lo
                sample16 shl 16
            }
            else -> {
                val lo = data[offset + bytesPerSample - 2].toInt() and 0xFF
                val hi = data[offset + bytesPerSample - 1].toInt()
                val sample16 = (hi shl 8) or lo
                sample16 shl 16
            }
        }
    }
}
