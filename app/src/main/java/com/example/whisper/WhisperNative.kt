package com.example.whisper

/**
 * JNI bridge for whisper.cpp native library (app/src/main/cpp/whisper_jni.cpp).
 * Automatically activates when whisper.cpp is compiled into libwhisper_jni.so via NDK.
 */
object WhisperNative {
    val isLibraryLoaded: Boolean = runCatching {
        System.loadLibrary("whisper_jni")
        true
    }.getOrDefault(false)

    external fun initContext(modelPath: String): Long
    external fun freeContext(contextPtr: Long)
    external fun transcribeChunkJson(
        contextPtr: Long,
        audioSamples: FloatArray,
        language: String,
        numThreads: Int,
        offsetMs: Long
    ): String
}
