#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <algorithm>
#include "whisper.h"

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static std::string escape_json(const std::string& input) {
    std::string out;
    out.reserve(input.size() + 16);
    for (unsigned char c : input) {
        switch (c) {
            case '\"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out += static_cast<char>(c);
                }
        }
    }
    return out;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_whisper_WhisperNative_initContext(
    JNIEnv* env,
    jobject /* thiz */,
    jstring modelPath
) {
    const char* path = env->GetStringUTFChars(modelPath, nullptr);
    LOGI("Loading Whisper model from: %s", path);
    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    whisper_context* ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(modelPath, path);
    if (!ctx) {
        LOGE("Failed to initialize Whisper context");
        return 0;
    }
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_whisper_WhisperNative_freeContext(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong contextPtr
) {
    auto* ctx = reinterpret_cast<whisper_context*>(contextPtr);
    if (ctx) {
        whisper_free(ctx);
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_whisper_WhisperNative_transcribeChunkJson(
    JNIEnv* env,
    jobject /* thiz */,
    jlong contextPtr,
    jfloatArray audioSamples,
    jstring language,
    jint numThreads,
    jlong offsetMs
) {
    auto* ctx = reinterpret_cast<whisper_context*>(contextPtr);
    if (!ctx) {
        return env->NewStringUTF("[]");
    }

    jsize nSamples = env->GetArrayLength(audioSamples);
    std::vector<float> pcm(nSamples);
    env->GetFloatArrayRegion(audioSamples, 0, nSamples, pcm.data());

    const char* langCStr = env->GetStringUTFChars(language, nullptr);
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = langCStr;
    params.translate = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.token_timestamps = true;
    params.n_threads = std::max(1, static_cast<int>(numThreads));
    params.single_segment = false;

    int res = whisper_full(ctx, params, pcm.data(), nSamples);
    env->ReleaseStringUTFChars(language, langCStr);

    if (res != 0) {
        LOGE("whisper_full failed with code %d", res);
        return env->NewStringUTF("[]");
    }

    const int nSegments = whisper_full_n_segments(ctx);
    std::string json = "[";
    for (int i = 0; i < nSegments; ++i) {
        int64_t t0 = whisper_full_get_segment_t0(ctx, i) * 10 + offsetMs;
        int64_t t1 = whisper_full_get_segment_t1(ctx, i) * 10 + offsetMs;
        const char* text = whisper_full_get_segment_text(ctx, i);
        if (i > 0) json += ",";
        json += "{\"startMs\":" + std::to_string(t0) +
                ",\"endMs\":" + std::to_string(t1) +
                ",\"text\":\"" + escape_json(text ? text : "") +
                "\",\"words\":[";
        int nTokens = whisper_full_n_tokens(ctx, i);
        bool firstWord = true;
        for (int t = 0; t < nTokens; ++t) {
            whisper_token_data td = whisper_full_get_token_data(ctx, i, t);
            const char* tokText = whisper_full_get_token_text(ctx, i, t);
            if (!tokText || tokText[0] == '\0' || tokText[0] == '[') continue;
            if (!firstWord) json += ",";
            firstWord = false;
            json += "{\"text\":\"" + escape_json(tokText) +
                    "\",\"startMs\":" + std::to_string(td.t0 * 10 + offsetMs) +
                    ",\"endMs\":" + std::to_string(td.t1 * 10 + offsetMs) + "}";
        }
        json += "]}";
    }
    json += "]";
    return env->NewStringUTF(json.c_str());
}
