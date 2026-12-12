#include <jni.h>
#include <algorithm>
#include <array>
#include <memory>
#include <string>
#include "TmTimbresEngine.h"

namespace {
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
    return engine().startAudio() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStopAudio(JNIEnv*, jobject) {
    engine().stopAudio();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetAudioOutputConfig(
        JNIEnv*, jobject, jint deviceId, jint bufferBursts) {
    return engine().setAudioOutputConfig(deviceId, bufferBursts) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    return engine().getEstimatedLatencyMs();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeLoadLayerSoundFont(
        JNIEnv* env, jobject, jint layerIndex, jstring jPath) {
    if (jPath == nullptr) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(jPath, nullptr);
    std::string path(chars ? chars : "");
    env->ReleaseStringUTFChars(jPath, chars);
    return engine().loadLayerSoundFontFromPath(layerIndex, path) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetCount(
        JNIEnv*, jobject, jint layerIndex) {
    return engine().getLayerPresetCount(layerIndex);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetLayerPresetName(
        JNIEnv* env, jobject, jint layerIndex, jint presetIndex) {
    std::string name = engine().getLayerPresetName(layerIndex, presetIndex);
    return env->NewStringUTF(name.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOn(
        JNIEnv*, jobject, jint key, jfloat velocity) {
    engine().noteOn(key, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOff(
        JNIEnv*, jobject, jint key) {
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
    TmTimbresEngine& eng = engine();
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

    LayerParams params = g_lastLayerParams[layerIndex];
    params.layerIndex = layerIndex;
    params.enabled = (enabled == JNI_TRUE);
    params.presetIndex = presetIndex;
    params.minKey = minKey;
    params.maxKey = maxKey;
    params.octaveOffset = octaveOffset;
    params.volume01 = volume01;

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
    TmTimbresEngine& eng = engine();
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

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
    engine().setPitchBend(pitchWheel14Bit);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetSustain(
        JNIEnv*, jobject, jboolean down) {
    engine().setSustain(down == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetMasterGain(
        JNIEnv*, jobject, jfloat gain) {
    engine().setMasterGain(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeAllNotesOff(JNIEnv*, jobject) {
    engine().allNotesOff();
}
