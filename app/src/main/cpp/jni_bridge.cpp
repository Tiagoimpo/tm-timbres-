#include <jni.h>
#include <algorithm>
#include <array>
#include <memory>
#include <mutex>
#include <string>
#include "TmTimbresEngine.h"

namespace {
std::mutex g_bridgeMutex;
std::unique_ptr<TmTimbresEngine> g_engine;
std::array<LayerParams, TmTimbresEngine::kMaxLayers> g_lastLayerParams{};

TmTimbresEngine& engine() {
    if (!g_engine) {
        g_engine = std::make_unique<TmTimbresEngine>();
        for (int i = 0; i < TmTimbresEngine::kMaxLayers; ++i) {
            g_lastLayerParams[i].layerIndex = i;
        }
    }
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
    const char* chars = env->GetStringUTFChars(jPath, nullptr);
    if (chars == nullptr) return JNI_FALSE;
    std::string path(chars);
    env->ReleaseStringUTFChars(jPath, chars);

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().loadLayerSoundFontFromPath(layerIndex, path) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetCount(
        JNIEnv*, jobject, jint layerIndex) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().getLayerPresetCount(layerIndex);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetName(
        JNIEnv* env, jobject, jint layerIndex, jint presetIndex) {
    if (env == nullptr) return nullptr;
    std::string name;
    {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        name = engine().getLayerPresetName(layerIndex, presetIndex);
    }
    return env->NewStringUTF(name.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOn(
        JNIEnv*, jobject, jint key, jfloat velocity) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOn(key, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOff(
        JNIEnv*, jobject, jint key) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOff(key);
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

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    const int clampedMin = std::clamp<int>(minKey, 0, 127);
    const int clampedMax = std::clamp<int>(maxKey, clampedMin, 127);

    LayerParams params = g_lastLayerParams[layerIndex];
    params.layerIndex = layerIndex;
    params.enabled = (enabled == JNI_TRUE);
    params.presetIndex = presetIndex;
    params.minKey = clampedMin;
    params.maxKey = clampedMax;
    params.octaveOffset = std::clamp<int>(octaveOffset, -3, 3);
    params.volume01 = std::clamp(volume01, 0.0f, 1.0f);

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

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    LayerParams params = g_lastLayerParams[layerIndex];
    params.layerIndex = layerIndex;
    params.pan = std::clamp(pan, -1.0f, 1.0f);
    params.brightness01 = std::clamp(brightness01, 0.0f, 1.0f);
    params.bass01 = std::clamp(bass01, 0.0f, 1.0f);
    params.mid01 = std::clamp(mid01, 0.0f, 1.0f);
    params.treble01 = std::clamp(treble01, 0.0f, 1.0f);
    params.reverb01 = std::clamp(reverb01, 0.0f, 1.0f);

    g_lastLayerParams[layerIndex] = params;
    eng.setLayerConfig(params);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetPitchBend(
        JNIEnv*, jobject, jint pitchWheel14Bit) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setPitchBend(pitchWheel14Bit);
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
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setMasterGain(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeAllNotesOff(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().allNotesOff();
}
