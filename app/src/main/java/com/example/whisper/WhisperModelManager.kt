package com.example.whisper

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.audio.AudioAnalyzer
import com.example.model.SubtitleCue
import com.example.model.SubtitleWord
import com.example.model.WhisperModelOption
import com.example.subtitle.SrtParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class WhisperModelManager(private val context: Context) {

    private val modelDir: File by lazy {
        File(context.filesDir, "whisper_models").apply { mkdirs() }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getModelFile(option: WhisperModelOption): File = File(modelDir, option.fileName)

    fun isModelCached(option: WhisperModelOption): Boolean {
        val file = getModelFile(option)
        return file.exists() && file.length() > 10L * 1024L * 1024L
    }

    fun deleteCachedModel(option: WhisperModelOption) {
        val file = getModelFile(option)
        if (file.exists()) file.delete()
        val part = File(modelDir, "${option.fileName}.part")
        if (part.exists()) part.delete()
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    suspend fun downloadModel(
        option: WhisperModelOption,
        onProgress: (downloadedMb: Float, totalMb: Float, percent: Int, msgBn: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = getModelFile(option)
            if (isModelCached(option)) {
                val mb = target.length() / (1024f * 1024f)
                onProgress(mb, mb, 100, "মডেল আগেই ক্যাশে সেভ আছে!")
                return@runCatching target
            }

            val partFile = File(modelDir, "${option.fileName}.part")
            val existingBytes = if (partFile.exists()) partFile.length() else 0L

            val reqBuilder = Request.Builder().url(option.downloadUrl)
            if (existingBytes > 0L) {
                reqBuilder.addHeader("Range", "bytes=$existingBytes-")
            }

            val response = client.newCall(reqBuilder.build()).execute()
            if (!response.isSuccessful && response.code != 206) {
                response.close()
                throw IllegalStateException("ডাউনলোড ব্যর্থ হয়েছে (কোড ${response.code})")
            }

            val body = response.body ?: throw IllegalStateException("খালি রেসপন্স")
            val isResumed = response.code == 206
            val totalBytes = if (isResumed) {
                existingBytes + body.contentLength().coerceAtLeast(1L)
            } else {
                body.contentLength().coerceAtLeast(option.approxSizeMb * 1024L * 1024L)
            }

            var downloaded = if (isResumed) existingBytes else 0L
            val totalMb = totalBytes / (1024f * 1024f)

            FileOutputStream(partFile, isResumed).use { fos ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    var lastReport = 0L
                    while (input.read(buffer).also { read = it } != -1) {
                        fos.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 180L) {
                            lastReport = now
                            val dlMb = downloaded / (1024f * 1024f)
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            onProgress(dlMb, totalMb, pct, "ডাউনলোড হচ্ছে: %.1f / %.0f MB (%d%%)".format(dlMb, totalMb, pct))
                        }
                    }
                }
            }
            response.close()

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            onProgress(totalMb, totalMb, 100, "ডাউনলোড সম্পন্ন! স্থায়ীভাবে ক্যাশে সেভ হয়েছে।")
            target
        }
    }

    /**
     * Chunked 16kHz mono audio transcription using whisper.cpp JNI when native library is loaded.
     * Processes 25-second chunks with 1-second overlap so large models fit comfortably in mobile RAM.
     */
    suspend fun transcribeBengali(
        audioPath: String,
        option: WhisperModelOption,
        onProgress: (percent: Int, msgBn: String) -> Unit
    ): Result<List<SubtitleCue>> = withContext(Dispatchers.IO) {
        runCatching {
            val modelFile = getModelFile(option)
            if (!isModelCached(option)) {
                throw IllegalStateException("প্রথমে বড় Whisper মডেল ডাউনলোড করুন।")
            }

            onProgress(5, "অডিও ডিকোড হচ্ছে (১৬ kHz মনো)...")
            val pcm16 = AudioAnalyzer.decodeToMonoPcm16(audioPath, targetSampleRate = 16000)
            if (pcm16.isEmpty()) {
                throw IllegalStateException("অডিও পড়া যায়নি।")
            }

            if (!WhisperNative.isLibraryLoaded) {
                throw IllegalStateException(
                    "whisper.cpp NDK লাইব্রেরি (libwhisper_jni.so) বিল্ডে যুক্ত হয়নি। " +
                        "app/src/main/cpp/whisper.cpp যোগ করে NDK বিল্ড চালু করুন, অথবা এখন SRT আপলোড / VAD মোড ব্যবহার করুন।"
                )
            }

            onProgress(12, "${option.id} মডেল লোড হচ্ছে...")
            val ctxPtr = WhisperNative.initContext(modelFile.absolutePath)
            if (ctxPtr == 0L) {
                throw IllegalStateException("মডেল লোড করা যায়নি। মেমোরি বা ফাইল যাচাই করুন।")
            }

            try {
                val sampleRate = 16000
                val chunkSamples = sampleRate * 25
                val strideSamples = sampleRate * 24 // 1-second overlap
                val totalChunks = ((pcm16.size - 1) / strideSamples) + 1
                val numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
                val cues = mutableListOf<SubtitleCue>()
                var cueId = 1L

                for (chunkIdx in 0 until totalChunks) {
                    val start = chunkIdx * strideSamples
                    val end = minOf(pcm16.size, start + chunkSamples)
                    val floats = FloatArray(end - start) { pcm16[start + it] / 32768f }
                    val offsetMs = (start * 1000L) / sampleRate

                    val pct = 15 + ((chunkIdx * 80) / totalChunks)
                    onProgress(pct, "ট্রান্সক্রাইব হচ্ছে: অংশ ${chunkIdx + 1}/$totalChunks ($pct%)")

                    val json = WhisperNative.transcribeChunkJson(ctxPtr, floats, "bn", numThreads, offsetMs)
                    val arr = JSONArray(json)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val text = obj.optString("text").trim()
                        if (text.isBlank()) continue
                        val sMs = obj.optLong("startMs")
                        val eMs = maxOf(sMs + 400L, obj.optLong("endMs"))
                        val wArr = obj.optJSONArray("words")
                        val words = if (wArr != null && wArr.length() > 0) {
                            List(wArr.length()) { j ->
                                val wo = wArr.getJSONObject(j)
                                SubtitleWord(
                                    text = wo.optString("text").trim(),
                                    startMs = wo.optLong("startMs"),
                                    endMs = maxOf(wo.optLong("startMs") + 40L, wo.optLong("endMs"))
                                )
                            }.filter { it.text.isNotBlank() }
                        } else {
                            SrtParser.buildWordTimings(text, sMs, eMs)
                        }
                        cues.add(SubtitleCue(cueId++, sMs, eMs, text, words))
                    }
                }
                onProgress(100, "অটো সাবটাইটেল তৈরি সম্পন্ন! (${cues.size} লাইন)")
                cues
            } finally {
                WhisperNative.freeContext(ctxPtr)
            }
        }
    }
}
