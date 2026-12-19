package com.example

import com.example.data.audio.TtsEngineManager
import com.example.data.audio.WavToMp3Encoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class SuaraNusaUnitTest {

    @Test
    fun chunkerHandlesLongTextWithoutDroppingWords() {
        val sentence = "Ini adalah kalimat Bahasa Indonesia yang panjang untuk menguji pembagian naskah tanpa batas. "
        val longText = sentence.repeat(120) // > 10,000 chars
        val chunks = TtsEngineManager.splitIntoChunks(longText, maxChunkSize = 2000)

        assertTrue("Expected multiple chunks", chunks.size >= 5)
        assertTrue("Every chunk must fit limit", chunks.all { it.length <= 2000 })
        val originalWords = longText.trim().split(Regex("\\s+")).size
        val chunkWords = chunks.sumOf { it.trim().split(Regex("\\s+")).size }
        assertEquals(originalWords, chunkWords)
    }

    @Test
    fun wavToMp3EncoderProducesNonEmptyMp3WithHeader() {
        val wavFile = File.createTempFile("suaranusa_test_", ".wav")
        val mp3File = File.createTempFile("suaranusa_test_", ".mp3")
        try {
            writeSineWaveWav(wavFile, sampleRate = 22050, durationMs = 600)
            val durationMs = WavToMp3Encoder.encodeWavChunksToMp3(
                wavFiles = listOf(wavFile),
                outputMp3 = mp3File,
                bitrateKbps = 128,
                title = "Unit Test"
            )
            assertTrue("MP3 file must exist and have real encoded bytes", mp3File.length() > 1000L)
            assertTrue("Encoded duration should be ~600ms, got $durationMs", durationMs in 450L..750L)

            val bytes = mp3File.readBytes()
            val startsWithId3 = bytes.size >= 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()
            val hasMpegSync = bytes.indices.any { i ->
                i + 1 < bytes.size &&
                    (bytes[i].toInt() and 0xFF) == 0xFF &&
                    (bytes[i + 1].toInt() and 0xE0) == 0xE0
            }
            assertTrue("Output must contain ID3 header or MPEG frame sync", startsWithId3 || hasMpegSync)
        } finally {
            wavFile.delete()
            mp3File.delete()
        }
    }

    private fun writeSineWaveWav(file: File, sampleRate: Int, durationMs: Int) {
        val sampleCount = (sampleRate * durationMs) / 1000
        val dataSize = sampleCount * 2
        val baos = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // Mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        baos.write(header.array())

        val samples = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
            samples.putShort(s)
        }
        baos.write(samples.array())
        file.writeBytes(baos.toByteArray())
    }
}
