#include <jni.h>
#include <android/log.h>
#include <array>
#include <memory>
#include <mutex>
#include <string>
#include <algorithm>
#include "TmTimbresEngine.h"

#define LOG_TAG "TmTimbresBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct BridgeLayerState {
    bool enabled = true;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int octaveOffset = 0;
    float volume01 = 0.85f;
    float pan = 0.0f;
    float brightness01 = 0.5f;
    float bass01 = 0.5f;
    float mid01 = 0.5f;
    float treble01 = 0.5f;
    float reverb01 = 0.15f;
};

std::mutex g_bridgeMutex;
std::unique_ptr<tmtimbres::TmTimbresEngine> g_engine;
std::array<BridgeLayerState, tmtimbres::TmTimbresEngine::kMaxLayers> g_layerStates{};

std::string jstringToStdString(JNIEnv* env, jstring jstr) {
    if (env == nullptr || jstr == nullptr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (chars == nullptr) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

tmtimbres::TmTimbresEngine& engine() {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    if (!g_engine) {
        g_engine = std::make_unique<tmtimbres::TmTimbresEngine>();
    }
    return *g_engine;
}

void pushLayerToEngineLocked(tmtimbres::TmTimbresEngine& eng, int layerIndex) {
    if (layerIndex < 0 || layerIndex >= tmtimbres::TmTimbresEngine::kMaxLayers) return;
    const BridgeLayerState& st = g_layerStates[layerIndex];

    int transposeSemitones = st.octaveOffset * 12;
    int lowNote = std::clamp(st.minKey, 0, 127);
    int highNote = std::clamp(st.maxKey, 0, 127);
    if (lowNote > highNote) {
        std::swap(lowNote, highNote);
    }

    eng.setLayerConfig(
        layerIndex,
        st.enabled,
        st.presetIndex,
        st.volume01,
        st.pan,
        lowNote,
        highNote,
        transposeSemitones
    );

    eng.setLayerToneFx(
        layerIndex,
        st.brightness01,
        st.bass01,
        st.mid01,
        st.treble01,
        st.reverb01
    );
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStartAudio(JNIEnv*, jobject) {
    tmtimbres::TmTimbresEngine& eng = engine();
    bool ok = eng.startAudio();
    if (ok) {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        for (int i = 0; i < tmtimbres::TmTimbresEngine::kMaxLayers; ++i) {
            pushLayerToEngineLocked(eng, i);
        }
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStopAudio(JNIEnv*, jobject) {
    engine().stopAudio();
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetAudioOutputConfig(
    JNIEnv*, jobject, jint deviceId, jint bufferBursts
) {
    tmtimbres::TmTimbresEngine& eng = engine();
    bool ok = eng.setAudioOutputConfig(
        static_cast<int>(deviceId),
        static_cast<int>(bufferBursts)
    );
    if (ok) {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        for (int i = 0; i < tmtimbres::TmTimbresEngine::kMaxLayers; ++i) {
            pushLayerToEngineLocked(eng, i);
        }
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    return engine().getEstimatedLatencyMs();
}

JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetSampleRate(JNIEnv*, jobject) {
    return engine().getSampleRate();
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeLoadLayerSoundFont(
    JNIEnv* env, jobject, jint layerIndex, jstring pathJstr
) {
    int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= tmtimbres::TmTimbresEngine::kMaxLayers) return JNI_FALSE;
    std::string path = jstringToStdString(env, pathJstr);
    if (path.empty()) return JNI_FALSE;

    tmtimbres::TmTimbresEngine& eng = engine();
    bool ok = eng.loadLayerSoundFont(idx, path.c_str());
    if (ok) {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        pushLayerToEngineLocked(eng, idx);
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerConfig(
    JNIEnv*,
    jobject,
    jint layerIndex,
    jboolean enabled,
    jint presetIndex,
    jint minKey,
    jint maxKey,
    jint octaveOffset,
    jfloat volume01
) {
    int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= tmtimbres::TmTimbresEngine::kMaxLayers) return;

    tmtimbres::TmTimbresEngine& eng = engine();
    {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        BridgeLayerState& st = g_layerStates[idx];
        st.enabled = (enabled == JNI_TRUE);
        st.presetIndex = std::max(0, static_cast<int>(presetIndex));
        st.minKey = std::clamp(static_cast<int>(minKey), 0, 127);
        st.maxKey = std::clamp(static_cast<int>(maxKey), 0, 127);
        st.octaveOffset = std::clamp(static_cast<int>(octaveOffset), -4, 4);
        st.volume01 = std::clamp(static_cast<float>(volume01), 0.0f, 1.25f);
        pushLayerToEngineLocked(eng, idx);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerToneFx(
    JNIEnv*,
    jobject,
    jint layerIndex,
    jfloat pan,
    jfloat brightness01,
    jfloat bass01,
    jfloat mid01,
    jfloat treble01,
    jfloat reverb01
) {
    int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= tmtimbres::TmTimbresEngine::kMaxLayers) return;

    tmtimbres::TmTimbresEngine& eng = engine();
    {
        std::lock_guard<std::mutex> lock(g_bridgeMutex);
        BridgeLayerState& st = g_layerStates[idx];
        st.pan = std::clamp(static_cast<float>(pan), -1.0f, 1.0f);
        st.brightness01 = std::clamp(static_cast<float>(brightness01), 0.0f, 1.0f);
        st.bass01 = std::clamp(static_cast<float>(bass01), 0.0f, 1.0f);
        st.mid01 = std::clamp(static_cast<float>(mid01), 0.0f, 1.0f);
        st.treble01 = std::clamp(static_cast<float>(treble01), 0.0f, 1.0f);
        st.reverb01 = std::clamp(static_cast<float>(reverb01), 0.0f, 1.0f);
        pushLayerToEngineLocked(eng, idx);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOn(
    JNIEnv*, jobject, jint note, jfloat velocity
) {
    float safeVel = std::clamp(static_cast<float>(velocity), 0.05f, 1.0f);
    engine().noteOn(static_cast<int>(note), safeVel);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOff(
    JNIEnv*, jobject, jint note
) {
    engine().noteOff(static_cast<int>(note));
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetPitchBend(
    JNIEnv*, jobject, jfloat bend
) {
    float safeBend = std::clamp(static_cast<float>(bend), -1.0f, 1.0f);
    engine().setPitchBend(safeBend);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetSustain(
    JNIEnv*, jobject, jboolean enabled
) {
    engine().setSustain(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMuted(
    JNIEnv*, jobject, jboolean muted
) {
    engine().setMuted(muted == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMasterGain(
    JNIEnv*, jobject, jfloat gain
) {
    float safeGain = std::clamp(static_cast<float>(gain), 0.0f, 1.2f);
    engine().setMasterGain(safeGain);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeAllNotesOff(JNIEnv*, jobject) {
    engine().allNotesOff();
}

JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetLayerPresetCount(
    JNIEnv*, jobject, jint layerIndex
) {
    return engine().getLayerPresetCount(static_cast<int>(layerIndex));
}

JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetLayerPresetName(
    JNIEnv* env, jobject, jint layerIndex, jint presetIndex
) {
    std::string name = engine().getLayerPresetName(
        static_cast<int>(layerIndex),
        static_cast<int>(presetIndex)
    );
    return env->NewStringUTF(name.c_str());
}

} // extern "C"
