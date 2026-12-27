package com.example.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import android.view.Surface
import com.example.audio.AudioAnalyzer
import com.example.audio.SoundEffectEngine
import com.example.model.AspectRatioMode
import com.example.model.SfxRecordEvent
import com.example.model.StudioUiState
import com.example.renderer.StageRenderer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

class VideoRecorderEngine {

    private val isRecording = AtomicBoolean(false)
    private var videoEncoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var outputFile: File? = null
    private var tempVideoOnlyFile: File? = null
    private var startTimeNs: Long = 0L
    private var frameCount: Long = 0L
    private var targetWidth: Int = 720
    private var targetHeight: Int = 1280
    private val fps = 30
    private val sfxEvents = CopyOnWriteArrayList<SfxRecordEvent>()
    private val renderExecutor = Executors.newSingleThreadExecutor()

    private var rawMuxer: MediaMuxer? = null
    private var videoTrackIdx = -1
    private var muxerStarted = false

    fun start(
        outputDir: File,
        aspectRatio: AspectRatioMode
    ): File {
        stopInternalClean()
        outputDir.mkdirs()
        val ts = System.currentTimeMillis()
        val finalMp4 = File(outputDir, "funny_short_$ts.mp4")
        val videoTemp = File(outputDir, "tmp_video_$ts.mp4")
        outputFile = finalMp4
        tempVideoOnlyFile = videoTemp
        targetWidth = aspectRatio.videoWidth
        targetHeight = aspectRatio.videoHeight
        sfxEvents.clear()
        frameCount = 0L
        videoTrackIdx = -1
        muxerStarted = false

        val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, targetWidth, targetHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        enc.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = enc.createInputSurface()
        enc.start()

        val muxer = MediaMuxer(videoTemp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        videoEncoder = enc
        inputSurface = surface
        rawMuxer = muxer
        startTimeNs = System.nanoTime()
        isRecording.set(true)
        return finalMp4
    }

    fun recordSfx(event: SfxRecordEvent) {
        if (isRecording.get()) {
            sfxEvents.add(event)
        }
    }

    fun captureFrame(
        state: StudioUiState,
        customBg: Bitmap?,
        blurredBg: Bitmap?,
        elapsedMs: Long,
        subtitleTypeface: Typeface?
    ) {
        if (!isRecording.get()) return
        val expectedFrame = (elapsedMs * fps) / 1000L
        if (expectedFrame < frameCount) return
        frameCount = expectedFrame + 1L

        val stateSnapshot = state.copy(playbackPositionMs = elapsedMs)
        renderExecutor.execute {
            if (!isRecording.get()) return@execute
            val surface = inputSurface ?: return@execute
            val enc = videoEncoder ?: return@execute
            val muxer = rawMuxer ?: return@execute
            try {
                val canvas: Canvas = surface.lockCanvas(null)
                try {
                    StageRenderer.renderStageFrame(
                        canvas = canvas,
                        width = targetWidth.toFloat(),
                        height = targetHeight.toFloat(),
                        state = stateSnapshot,
                        customBg = customBg,
                        blurredBg = blurredBg,
                        timeMs = elapsedMs,
                        subtitleTypeface = subtitleTypeface,
                        isRecordingExport = true
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drainVideoEncoder(enc, muxer, endOfStream = false)
            } catch (t: Throwable) {
                Log.e("VideoRecorder", "captureFrame error", t)
            }
        }
    }

    fun stopAndFinalize(
        audioPath: String?,
        totalDurationMs: Long
    ): File? {
        if (!isRecording.getAndSet(false)) return null
        val enc = videoEncoder
        val muxer = rawMuxer
        val videoTemp = tempVideoOnlyFile
        val finalMp4 = outputFile

        try {
            // Ensure all queued frame renders finish cleanly
            renderExecutor.submit {}.get()
            if (enc != null && muxer != null) {
                runCatching { enc.signalEndOfInputStream() }
                drainVideoEncoder(enc, muxer, endOfStream = true)
            }
        } catch (t: Throwable) {
            Log.e("VideoRecorder", "finalize video drain error", t)
        } finally {
            runCatching { enc?.stop() }
            runCatching { enc?.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            videoEncoder = null
            inputSurface = null
            rawMuxer = null
        }

        if (videoTemp == null || !videoTemp.exists() || finalMp4 == null) {
            return null
        }

        val effectiveDuration = maxOf(totalDurationMs, 1000L)
        val hasAudio = !audioPath.isNullOrBlank() || sfxEvents.isNotEmpty()
        if (!hasAudio) {
            videoTemp.copyTo(finalMp4, overwrite = true)
            videoTemp.delete()
            return finalMp4
        }

        // Mix uploaded audio + all live triggered SFX into AAC and mux with video track!
        val mixedOk = runCatching {
            muxVideoWithMixedAudio(
                videoTemp = videoTemp,
                outputMp4 = finalMp4,
                audioPath = audioPath,
                sfxEvents = sfxEvents.toList(),
                durationMs = effectiveDuration
            )
        }.getOrDefault(false)

        if (!mixedOk) {
            videoTemp.copyTo(finalMp4, overwrite = true)
        }
        videoTemp.delete()
        return finalMp4
    }

    private fun drainVideoEncoder(enc: MediaCodec, muxer: MediaMuxer, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        val timeoutUs = if (endOfStream) 10_000L else 0L
        var loops = 0
        while (loops < 100) {
            loops++
            val outIdx = enc.dequeueOutputBuffer(info, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        videoTrackIdx = muxer.addTrack(enc.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    val buf = enc.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0 && muxerStarted &&
                        (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(videoTrackIdx, buf, info)
                    }
                    enc.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                else -> break
            }
        }
    }

    private fun muxVideoWithMixedAudio(
        videoTemp: File,
        outputMp4: File,
        audioPath: String?,
        sfxEvents: List<SfxRecordEvent>,
        durationMs: Long
    ): Boolean {
        val sampleRate = SoundEffectEngine.SAMPLE_RATE
        val totalSamples = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(sampleRate)
        val mixed = IntArray(totalSamples)

        // Base audio track
        if (!audioPath.isNullOrBlank()) {
            val basePcm = AudioAnalyzer.decodeToMonoPcm16(audioPath, targetSampleRate = sampleRate, maxDurationMs = durationMs + 500L)
            val copyLen = min(mixed.size, basePcm.size)
            for (i in 0 until copyLen) mixed[i] += basePcm[i].toInt()
        }

        // Overlay every SFX at exact live timestamp
        sfxEvents.forEach { ev ->
            val pcm = SoundEffectEngine.getPcm(ev.type)
            val offset = ((ev.timestampMs * sampleRate) / 1000L).toInt().coerceAtLeast(0)
            for (i in pcm.indices) {
                val idx = offset + i
                if (idx >= mixed.size) break
                mixed[idx] += (pcm[i] * 0.9f).toInt()
            }
        }

        val finalPcm = ShortArray(totalSamples) { i ->
            mixed[i].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        // Encode mixed PCM to AAC
        val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val aacEnc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        aacEnc.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        aacEnc.start()

        val extractor = android.media.MediaExtractor()
        extractor.setDataSource(videoTemp.absolutePath)
        var srcVideoTrack = -1
        var videoFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/")) {
                srcVideoTrack = i
                videoFormat = fmt
                break
            }
        }
        if (srcVideoTrack < 0 || videoFormat == null) {
            runCatching { aacEnc.stop(); aacEnc.release(); extractor.release() }
            return false
        }

        val outMuxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val dstVideoTrack = outMuxer.addTrack(videoFormat)
        var dstAudioTrack = -1
        var outStarted = false

        val pendingAudio = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>()
        val aInfo = MediaCodec.BufferInfo()
        var pcmOffset = 0
        var inputDone = false
        var outputDone = false
        val chunkSize = 1024

        while (!outputDone) {
            if (!inputDone) {
                val inIdx = aacEnc.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val inBuf = aacEnc.getInputBuffer(inIdx) ?: continue
                    inBuf.clear()
                    val remaining = finalPcm.size - pcmOffset
                    if (remaining <= 0) {
                        aacEnc.queueInputBuffer(inIdx, 0, 0, (pcmOffset * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val take = min(chunkSize, remaining)
                        val shortBuf = inBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        shortBuf.put(finalPcm, pcmOffset, take)
                        val ptsUs = (pcmOffset * 1_000_000L) / sampleRate
                        aacEnc.queueInputBuffer(inIdx, 0, take * 2, ptsUs, 0)
                        pcmOffset += take
                    }
                }
            }

            val outIdx = aacEnc.dequeueOutputBuffer(aInfo, 5_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    dstAudioTrack = outMuxer.addTrack(aacEnc.outputFormat)
                    outMuxer.start()
                    outStarted = true
                }
                outIdx >= 0 -> {
                    val buf = aacEnc.getOutputBuffer(outIdx)
                    if (buf != null && aInfo.size > 0 && (aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        buf.position(aInfo.offset)
                        buf.limit(aInfo.offset + aInfo.size)
                        val bytes = ByteArray(aInfo.size)
                        buf.get(bytes)
                        val copyInfo = MediaCodec.BufferInfo().apply {
                            set(0, aInfo.size, aInfo.presentationTimeUs, aInfo.flags)
                        }
                        if (outStarted) {
                            outMuxer.writeSampleData(dstAudioTrack, ByteBuffer.wrap(bytes), copyInfo)
                        } else {
                            pendingAudio.add(bytes to copyInfo)
                        }
                    }
                    aacEnc.releaseOutputBuffer(outIdx, false)
                    if ((aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
        }

        if (outStarted) {
            pendingAudio.forEach { (b, i) -> outMuxer.writeSampleData(dstAudioTrack, ByteBuffer.wrap(b), i) }
            // Copy video samples intact
            extractor.selectTrack(srcVideoTrack)
            val vBuf = ByteBuffer.allocateDirect(512 * 1024)
            val vInfo = MediaCodec.BufferInfo()
            while (true) {
                val sz = extractor.readSampleData(vBuf, 0)
                if (sz < 0) break
                vInfo.set(0, sz, extractor.sampleTime, extractor.sampleFlags)
                outMuxer.writeSampleData(dstVideoTrack, vBuf, vInfo)
                extractor.advance()
            }
        }

        runCatching { aacEnc.stop(); aacEnc.release() }
        runCatching { extractor.release() }
        if (outStarted) runCatching { outMuxer.stop() }
        runCatching { outMuxer.release() }
        return outStarted
    }

    private fun finalFadeLen(sampleRate: Int): Int = (sampleRate * 25) / 1000

    private fun stopInternalClean() {
        isRecording.set(false)
        runCatching { videoEncoder?.release() }
        runCatching { inputSurface?.release() }
        runCatching { rawMuxer?.release() }
        videoEncoder = null
        inputSurface = null
        rawMuxer = null
    }
}
