#include <jni.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <memory>
#include <mutex>
#include <string>
#include "TmTimbresEngine.h"

namespace {
struct BridgeLayerState {
    int layerIndex = 0;
    bool enabled = true;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int octaveOffset = 0;
    float volume01 = 0.85f;
    float pan = 0.0f;
    float brightness01 = 0.55f;
    float bass01 = 0.45f;
    float mid01 = 0.45f;
    float treble01 = 0.55f;
    float reverb01 = 0.0f;
};

std::mutex g_bridgeMutex;
std::once_flag g_engineInitOnce;
std::unique_ptr<TmTimbresEngine> g_engine;
std::array<BridgeLayerState, TmTimbresEngine::kMaxLayers> g_layerStates{};

inline float sanitizeFloat(float v, float fallback) noexcept {
    return std::isfinite(v) ? v : fallback;
}

TmTimbresEngine& engine() {
    std::call_once(g_engineInitOnce, []() {
        g_engine = std::make_unique<TmTimbresEngine>();
        for (int i = 0; i < TmTimbresEngine::kMaxLayers; ++i) {
            g_layerStates[i] = BridgeLayerState{};
            g_layerStates[i].layerIndex = i;
        }
    });
    return *g_engine;
}

jboolean startAudioImpl() {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().startAudio() ? JNI_TRUE : JNI_FALSE;
}

void stopAudioImpl() {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().stopAudio();
}

jboolean setAudioOutputConfigImpl(jint deviceId, jint bufferBursts) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().setAudioOutputConfig(deviceId, bufferBursts) ? JNI_TRUE : JNI_FALSE;
}

jfloat getEstimatedLatencyMsImpl() {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    return engine().getEstimatedLatencyMs();
}

jboolean loadLayerSoundFontImpl(JNIEnv* env, jint layerIndex, jstring jPath) {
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
    return engine().loadLayerSoundFont(layerIndex, path) ? JNI_TRUE : JNI_FALSE;
}

void setLayerConfigImpl(
        jint layerIndex,
        jboolean enabled,
        jint presetIndex,
        jint minKey,
        jint maxKey,
        jint octaveOffset,
        jfloat volume01) {
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

    const int clampedMin = std::clamp<int>(minKey, 0, 127);
    const int clampedMax = std::clamp<int>(maxKey, clampedMin, 127);
    const int clampedPreset = std::max<int>(-1, presetIndex);
    const int clampedOctave = std::clamp<int>(octaveOffset, -4, 4);
    const float clampedVol = std::clamp(sanitizeFloat(volume01, 0.85f), 0.0f, 1.0f);

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    BridgeLayerState& st = g_layerStates[layerIndex];
    st.layerIndex = layerIndex;
    st.enabled = (enabled == JNI_TRUE);
    st.presetIndex = clampedPreset;
    st.minKey = clampedMin;
    st.maxKey = clampedMax;
    st.octaveOffset = clampedOctave;
    st.volume01 = clampedVol;

    eng.setLayerConfig(
        layerIndex,
        st.enabled,
        st.presetIndex,
        st.minKey,
        st.maxKey,
        st.octaveOffset,
        st.volume01
    );
}

void setLayerToneFxImpl(
        jint layerIndex,
        jfloat pan,
        jfloat brightness01,
        jfloat bass01,
        jfloat mid01,
        jfloat treble01,
        jfloat reverb01) {
    if (layerIndex < 0 || layerIndex >= TmTimbresEngine::kMaxLayers) return;

    const float clampedPan = std::clamp(sanitizeFloat(pan, 0.0f), -1.0f, 1.0f);
    const float clampedBright = std::clamp(sanitizeFloat(brightness01, 0.55f), 0.0f, 1.0f);
    const float clampedBass = std::clamp(sanitizeFloat(bass01, 0.45f), 0.0f, 1.0f);
    const float clampedMid = std::clamp(sanitizeFloat(mid01, 0.45f), 0.0f, 1.0f);
    const float clampedTreble = std::clamp(sanitizeFloat(treble01, 0.55f), 0.0f, 1.0f);
    const float clampedReverb = std::clamp(sanitizeFloat(reverb01, 0.0f), 0.0f, 1.0f);

    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    TmTimbresEngine& eng = engine();

    BridgeLayerState& st = g_layerStates[layerIndex];
    st.layerIndex = layerIndex;
    st.pan = clampedPan;
    st.brightness01 = clampedBright;
    st.bass01 = clampedBass;
    st.mid01 = clampedMid;
    st.treble01 = clampedTreble;
    st.reverb01 = clampedReverb;

    eng.setLayerToneFx(
        layerIndex,
        st.pan,
        st.brightness01,
        st.bass01,
        st.mid01,
        st.treble01,
        st.reverb01
    );
}

void noteOnImpl(jint key, jfloat velocity) {
    const int safeKey = std::clamp<int>(key, 0, 127);
    const float safeVel = std::clamp(sanitizeFloat(velocity, 0.0f), 0.0f, 1.0f);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOn(safeKey, safeVel);
}

void noteOffImpl(jint key) {
    const int safeKey = std::clamp<int>(key, 0, 127);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().noteOff(safeKey);
}

void setPitchBendImpl(jint pitchWheel14Bit) {
    const int safeBend = std::clamp<int>(pitchWheel14Bit, 0, 16383);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setPitchBend(safeBend);
}

void setSustainImpl(jboolean down) {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setSustain(down == JNI_TRUE);
}

void setMasterGainImpl(jfloat gain) {
    const float safeGain = std::clamp(sanitizeFloat(gain, 0.85f), 0.0f, 1.0f);
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().setMasterGain(safeGain);
}

void allNotesOffImpl() {
    std::lock_guard<std::mutex> lock(g_bridgeMutex);
    engine().allNotesOff();
}
} // namespace

// --- MainActivity JNI exports ---

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStartAudio(JNIEnv*, jobject) {
    return startAudioImpl();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStopAudio(JNIEnv*, jobject) {
    stopAudioImpl();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetAudioOutputConfig(
        JNIEnv*, jobject, jint deviceId, jint bufferBursts) {
    return setAudioOutputConfigImpl(deviceId, bufferBursts);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    return getEstimatedLatencyMsImpl();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeLoadLayerSoundFont(
        JNIEnv* env, jobject, jint layerIndex, jstring jPath) {
    return loadLayerSoundFontImpl(env, layerIndex, jPath);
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
    noteOnImpl(key, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOff(
        JNIEnv*, jobject, jint key) {
    noteOffImpl(key);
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
    setLayerConfigImpl(layerIndex, enabled, presetIndex, minKey, maxKey, octaveOffset, volume01);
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
    setLayerToneFxImpl(layerIndex, pan, brightness01, bass01, mid01, treble01, reverb01);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetPitchBend(
        JNIEnv*, jobject, jint pitchWheel14Bit) {
    setPitchBendImpl(pitchWheel14Bit);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetSustain(
        JNIEnv*, jobject, jboolean down) {
    setSustainImpl(down);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetMasterGain(
        JNIEnv*, jobject, jfloat gain) {
    setMasterGainImpl(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeAllNotesOff(JNIEnv*, jobject) {
    allNotesOffImpl();
}

// --- AudioEngineBridge JNI exports ---

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStartAudio(JNIEnv*, jobject) {
    return startAudioImpl();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStopAudio(JNIEnv*, jobject) {
    stopAudioImpl();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetAudioOutputConfig(
        JNIEnv*, jobject, jint deviceId, jint bufferBursts) {
    return setAudioOutputConfigImpl(deviceId, bufferBursts);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    return getEstimatedLatencyMsImpl();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeLoadLayerSoundFont(
        JNIEnv* env, jobject, jint layerIndex, jstring jPath) {
    return loadLayerSoundFontImpl(env, layerIndex, jPath);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerConfig(
        JNIEnv*, jobject,
        jint layerIndex,
        jboolean enabled,
        jint presetIndex,
        jint minKey,
        jint maxKey,
        jint octaveOffset,
        jfloat volume01
) {
    setLayerConfigImpl(layerIndex, enabled, presetIndex, minKey, maxKey, octaveOffset, volume01);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerToneFx(
        JNIEnv*, jobject,
        jint layerIndex,
        jfloat pan,
        jfloat brightness01,
        jfloat bass01,
        jfloat mid01,
        jfloat treble01,
        jfloat reverb01
) {
    setLayerToneFxImpl(layerIndex, pan, brightness01, bass01, mid01, treble01, reverb01);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOn(
        JNIEnv*, jobject, jint key, jfloat velocity) {
    noteOnImpl(key, velocity);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOff(
        JNIEnv*, jobject, jint key) {
    noteOffImpl(key);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMasterGain(
        JNIEnv*, jobject, jfloat gain) {
    setMasterGainImpl(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetSustain(
        JNIEnv*, jobject, jboolean down) {
    setSustainImpl(down);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetPitchBend(
        JNIEnv*, jobject, jint pitchWheel14Bit) {
    setPitchBendImpl(pitchWheel14Bit);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeAllNotesOff(JNIEnv*, jobject) {
    allNotesOffImpl();
}
