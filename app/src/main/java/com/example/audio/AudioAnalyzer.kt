package com.example.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

data class AnalyzedAudio(
    val sampleRate: Int,
    val durationMs: Long,
    val rmsPer50Ms: FloatArray,
    val beatTimesMs: List<Long>
)

object AudioAnalyzer {
    private const val TAG = "AudioAnalyzer"

    /**
     * Decodes an audio file into mono PCM16 at the requested sampleRate (simple linear resample).
     * Used for VAD alignment, beat detection, MP4 audio mixing, and Whisper chunk decoding.
     */
    fun decodeToMonoPcm16(filePath: String, targetSampleRate: Int = 44100, maxDurationMs: Long = 180_000L): ShortArray {
        val file = File(filePath)
        if (!file.exists()) return ShortArray(0)

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(filePath)
            var trackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (trackIndex < 0 || inputFormat == null) return ShortArray(0)

            extractor.selectTrack(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return ShortArray(0)
            val srcRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val monoSamples = ArrayList<Short>(srcRate * 10)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxSrcSamples = (srcRate.toLong() * maxDurationMs) / 1000L

            while (!outputDone && monoSamples.size < maxSrcSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameCount = shortBuf.remaining() / srcChannels.coerceAtLeast(1)
                        for (f in 0 until frameCount) {
                            var sum = 0
                            for (c in 0 until srcChannels) {
                                sum += shortBuf.get()
                            }
                            monoSamples.add((sum / srcChannels).toShort())
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (srcRate == targetSampleRate) {
                ShortArray(monoSamples.size) { monoSamples[it] }
            } else {
                resampleLinear(monoSamples, srcRate, targetSampleRate)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "decodeToMonoPcm16 failed", t)
            ShortArray(0)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resampleLinear(input: List<Short>, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0) return ShortArray(0)
        val outLen = ((input.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        return ShortArray(outLen) { i ->
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = pos - idx0
            (input[idx0] * (1.0 - frac) + input[idx1] * frac).toInt().toShort()
        }
    }

    fun analyzeAudio(filePath: String): AnalyzedAudio {
        val sampleRate = 16000
        val pcm = decodeToMonoPcm16(filePath, targetSampleRate = sampleRate)
        if (pcm.isEmpty()) {
            return AnalyzedAudio(sampleRate, 0L, FloatArray(0), emptyList())
        }
        val windowSamples = sampleRate / 20 // 50ms
        val numWindows = (pcm.size + windowSamples - 1) / windowSamples
        val rms = FloatArray(numWindows)
        for (w in 0 until numWindows) {
            val start = w * windowSamples
            val end = minOf(pcm.size, start + windowSamples)
            var sumSq = 0.0
            for (i in start until end) {
                val v = pcm[i] / 32768.0
                sumSq += v * v
            }
            rms[w] = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
        }

        // Beat detection using local RMS peak jumps
        val avg = rms.average().toFloat().coerceAtLeast(0.01f)
        val beats = mutableListOf<Long>()
        var lastBeatIdx = -6
        for (i in 1 until rms.lastIndex) {
            if (rms[i] > avg * 1.45f && rms[i] >= rms[i - 1] && rms[i] >= rms[i + 1] && (i - lastBeatIdx) >= 7) {
                beats.add(i * 50L)
                lastBeatIdx = i
            }
        }
        val durationMs = (pcm.size * 1000L) / sampleRate
        return AnalyzedAudio(sampleRate, durationMs, rms, beats)
    }

    fun detectSpeechSegments(rmsPer50Ms: FloatArray, minSegmentMs: Long = 350L): List<Pair<Long, Long>> {
        if (rmsPer50Ms.isEmpty()) return emptyList()
        val sorted = rmsPer50Ms.sortedArray()
        val noiseFloor = sorted[(sorted.size * 0.2f).toInt().coerceIn(0, sorted.lastIndex)]
        val peak = sorted[(sorted.size * 0.92f).toInt().coerceIn(0, sorted.lastIndex)]
        val threshold = maxOf(0.025f, noiseFloor + (peak - noiseFloor) * 0.22f)

        val segments = mutableListOf<Pair<Long, Long>>()
        var startIdx = -1
        var silenceCount = 0
        for (i in rmsPer50Ms.indices) {
            if (rmsPer50Ms[i] >= threshold) {
                if (startIdx < 0) startIdx = i
                silenceCount = 0
            } else if (startIdx >= 0) {
                silenceCount++
                if (silenceCount >= 5) { // 250ms pause ends segment
                    val endIdx = i - silenceCount + 1
                    val sMs = startIdx * 50L
                    val eMs = endIdx * 50L
                    if (eMs - sMs >= minSegmentMs) segments.add(sMs to eMs)
                    startIdx = -1
                    silenceCount = 0
                }
            }
        }
        if (startIdx >= 0) {
            val sMs = startIdx * 50L
            val eMs = rmsPer50Ms.size * 50L
            if (eMs - sMs >= minSegmentMs) segments.add(sMs to eMs)
        }
        return segments
    }

    fun getAudioDurationMs(filePath: String): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(filePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    return fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                }
            }
            0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }
}
