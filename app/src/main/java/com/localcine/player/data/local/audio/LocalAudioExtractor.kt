package com.localcine.player.data.local.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

data class ExtractedAudioSegment(
    val wavFile: File,
    val startMs: Long,
    val endMs: Long,
    val sampleRateHz: Int = 16_000
)

/**
 * Extracts lightweight 16kHz mono 16-bit PCM WAV dialogue windows directly from local video files
 * using Android's MediaExtractor + MediaCodec so Gemini can align spoken audio with SRT cues.
 */
@Singleton
class LocalAudioExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun extractSegments(
        videoUri: Uri,
        windowsMs: List<LongRange>
    ): List<ExtractedAudioSegment> = withContext(Dispatchers.IO) {
        val outputDir = File(context.cacheDir, "ai_sync").apply { mkdirs() }
        // Clean stale audio segments from earlier sync runs
        outputDir.listFiles()?.forEach { it.delete() }

        val results = mutableListOf<ExtractedAudioSegment>()
        windowsMs.forEachIndexed { idx, range ->
            val targetWav = File(outputDir, "segment_$idx.wav")
            val success = decodeWindowToWav(
                videoUri = videoUri,
                startMs = range.first.coerceAtLeast(0L),
                endMs = range.last.coerceAtLeast(range.first + 5_000L),
                outFile = targetWav
            )
            if (success && targetWav.length() > 44L) {
                results.add(
                    ExtractedAudioSegment(
                        wavFile = targetWav,
                        startMs = range.first.coerceAtLeast(0L),
                        endMs = range.last
                    )
                )
            }
        }
        results
    }

    private fun decodeWindowToWav(
        videoUri: Uri,
        startMs: Long,
        endMs: Long,
        outFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, videoUri, null)
            val trackIndex = findAudioTrackIndex(extractor)
            if (trackIndex < 0) return false

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false

            var sourceSampleRate = format.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 48_000)
            var sourceChannels = format.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            extractor.seekTo(startMs * 1_000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val pcmOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos) {
                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleSize < 0 || sampleTimeUs > endMs * 1_000L) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                sampleTimeUs,
                                0
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sourceSampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sourceSampleRate)
                        sourceChannels = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, sourceChannels)
                    }
                    outputIndex >= 0 -> {
                        val outBuffer = codec.getOutputBuffer(outputIndex)
                        if (outBuffer != null && bufferInfo.size > 0) {
                            val presentationMs = bufferInfo.presentationTimeUs / 1_000L
                            if (presentationMs in startMs..endMs) {
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                val chunk = ByteArray(bufferInfo.size)
                                outBuffer.get(chunk)
                                val downsampled = downsampleTo16kMono(
                                    pcm16Le = chunk,
                                    sourceSampleRate = sourceSampleRate,
                                    channels = sourceChannels
                                )
                                pcmOut.write(downsampled)
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            val pcmBytes = pcmOut.toByteArray()
            if (pcmBytes.isEmpty()) return false
            writeWavFile(outFile, pcmBytes, sampleRate = TARGET_SAMPLE_RATE, channels = 1)
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultValue: Int): Int {
        return if (containsKey(key)) getInteger(key) else defaultValue
    }

    private fun downsampleTo16kMono(
        pcm16Le: ByteArray,
        sourceSampleRate: Int,
        channels: Int
    ): ByteArray {
        val safeChannels = channels.coerceAtLeast(1)
        val totalFrames = pcm16Le.size / (2 * safeChannels)
        if (totalFrames == 0) return ByteArray(0)

        val src = ByteBuffer.wrap(pcm16Le).order(ByteOrder.LITTLE_ENDIAN)
        val monoSamples = ShortArray(totalFrames)
        for (i in 0 until totalFrames) {
            var acc = 0
            for (ch in 0 until safeChannels) {
                acc += src.short.toInt()
            }
            monoSamples[i] = (acc / safeChannels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        if (sourceSampleRate == TARGET_SAMPLE_RATE) {
            val out = ByteBuffer.allocate(monoSamples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            monoSamples.forEach { out.putShort(it) }
            return out.array()
        }

        val ratio = sourceSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val outCount = (totalFrames / ratio).toInt().coerceAtLeast(1)
        val out = ByteBuffer.allocate(outCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outCount) {
            val srcPos = (i * ratio).toInt().coerceIn(0, totalFrames - 1)
            out.putShort(monoSamples[srcPos])
        }
        return out.array()
    }

    private fun writeWavFile(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int) {
        val byteRate = sampleRate * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcmData.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort())
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }
        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(pcmData)
        }
    }

    companion object {
        private const val TARGET_SAMPLE_RATE = 16_000
    }
}
