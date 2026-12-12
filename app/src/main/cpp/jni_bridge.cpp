#include <jni.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <memory>
#include <mutex>
#include <string>
#include "TmTimbresEngine.h"

namespace {
std::mutex g_bridgeMutex;
std::once_flag g_engineInitOnce;
std::unique_ptr<TmTimbresEngine> g_engine;
std::array<LayerParams, TmTimbresEngine::kMaxLayers> g_lastLayerParams{};

inline float sanitizeFloat(float v, float fallback) noexcept {
    return std::isfinite(v) ? v : fallback;
}

TmTimbresEngine& engine() {
    std::call_once(g_engineInitOnce, []() {
        g_engine = std::make_unique<TmTimbresEngine>();
        for (int i = 0; i < TmTimbresEngine::kMaxLayers; ++i) {
            g_lastLayerParams[i].layerIndex = i;
        }
    });
    return *g_engine;
}
} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStartAudio(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().startAudio() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStopAudio(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().stopAudio();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetAudioOutputConfig(
        JNIEnv*, jobject, jint deviceId, jint bufferBursts) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().setAudioOutputConfig(deviceId, bufferBursts) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().getEstimatedLatencyMs();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeLoadLayerSoundFont(
        JNIEnv* env, jobject, jint layerIndex, jstring jPath) {
    if (env == nullptr || jPath == nullptr) return JNI_FALSE;
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return JNI_FALSE;

    const char* chars = env->GetStringUTFChars(jPath, nullptr);
    if (chars == nullptr) {
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
        return JNI_FALSE;
    }
    std::string path(chars);
    env->ReleaseStringUTFChars(jPath, chars);
    if (path.empty()) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().loadLayerSoundFontFromPath(layerIndex, path) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetCount(
        JNIEnv*, jobject, jint layerIndex) {
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return 0;
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().getLayerPresetCount(layerIndex);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetName(
        JNIEnv* env, jobject, jint layerIndex, jint presetIndex) {
    if (env == nullptr) return nullptr;
    std::string name;
    if (layerIndex >= 0 && layerIndex < TmTimbresEngine::kMaxLayers && presetIndex >= 0) {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        name = engine().getLayerPresetName(layerIndex, presetIndex);
    }
    jstring result = env->NewStringUTF(name.c_str());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOn(
        JNIEnv*, jobject, jint key, jfloat velocity) {
    const int safeKey = std::clamp<int>(key, 0, 127);
    const float safeVel = std::clamp(sanitizeFloat(velocity, 0.0f), 0.0f, 1.0f);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOn(safeKey, safeVel);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOff(
        JNIEnv*, jobject, jint key) {
    const int safeKey = std::clamp<int>(key, 0, 127);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOff(safeKey);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetLayerConfig(
        JNIEnv*, jobject,
        jint layerIndex,
        jboolean enabled,
        jint presetIndex,
        jint minKey,
        jint maxKey,
        jint octaveOffset,
        jfloat volume01
) {
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

    const int clampedMin = std::clamp<int>(minKey, 0, 127);
    const int clampedMax = std::clamp<int>(maxKey, clampedMin, 127);
    const int clampedPreset = std::max<int>(0, presetIndex);
    const int clampedOctave = std::clamp<int>(octaveOffset, -4, 4);
    const float clampedVol = std::clamp(sanitizeFloat(volume01, 1.0f), 0.0f, 1.0f);

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    LayerParams params = g_lastLayerParams[layerIndex];
    params.layerIndex = layerIndex;
    params.enabled = (enabled == JNI_TRUE);
    params.presetIndex = clampedPreset;
    params.minKey = clampedMin;
    params.maxKey = clampedMax;
    params.octaveOffset = clampedOctave;
    params.volume01 = clampedVol;

    g_lastLayerParams[layerIndex] = params;
    eng.setLayerConfig(params);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetLayerToneFx(
        JNIEnv*, jobject,
        jint layerIndex,
        jfloat pan,
        jfloat brightness01,
        jfloat bass01,
        jfloat mid01,
        jfloat treble01,
        jfloat reverb01
) {
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

    const float clampedPan = std::clamp(sanitizeFloat(pan, 0.0f), -1.0f, 1.0f);
    const float clampedBright = std::clamp(sanitizeFloat(brightness01, 0.55f), 0.0f, 1.0f);
    const float clampedBass = std::clamp(sanitizeFloat(bass01, 0.45f), 0.0f, 1.0f);
    const float clampedMid = std::clamp(sanitizeFloat(mid01, 0.45f), 0.0f, 1.0f);
    const float clampedTreble = std::clamp(sanitizeFloat(treble01, 0.55f), 0.0f, 1.0f);
    const float clampedReverb = std::clamp(sanitizeFloat(reverb01, 0.0f), 0.0f, 1.0f);

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    LayerParams params = g_lastLayerParams[layerIndex];
    params.layerIndex = layerIndex;
    params.pan = clampedPan;
    params.brightness01 = clampedBright;
    params.bass01 = clampedBass;
    params.mid01 = clampedMid;
    params.treble01 = clampedTreble;
    params.reverb01 = clampedReverb;

    g_lastLayerParams[layerIndex] = params;
    eng.setLayerConfig(params);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetPitchBend(
        JNIEnv*, jobject, jint pitchWheel14Bit) {
    const int safeBend = std::clamp<int>(pitchWheel14Bit, 0, 16383);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setPitchBend(safeBend);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetSustain(
        JNIEnv*, jobject, jboolean down) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setSustain(down == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetMasterGain(
        JNIEnv*, jobject, jfloat gain) {
    const float safeGain = std::clamp(sanitizeFloat(gain, 1.0f), 0.0f, 1.0f);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setMasterGain(safeGain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeAllNotesOff(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().allNotesOff();
}
