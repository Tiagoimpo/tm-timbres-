#include <jni.h>
#include <array>
#include <mutex>
#include <string>
#include "TmTimbresEngine.h"

namespace {

struct LayerParams {
    bool enabled = false;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int octaveOffset = 0;
    float volume01 = 0.85f;
    float pan = 0.0f;
    float brightness01 = 0.55f;
    float bass01 = 0.5f;
    float mid01 = 0.5f;
    float treble01 = 0.5f;
    float reverb01 = 0.25f;
};

std::mutex g_engineMutex;
std::unique_ptr<TmTimbresEngine> g_engine;
std::array<LayerParams, TmTimbresEngine::kMaxLayers> g_lastLayerParams{};

TmTimbresEngine& engine() {
    std::lock_guard<std::mutex> lock(g_engineMutex);
    if (!g_engine) {
        g_engine = std::make_unique<TmTimbresEngine>();
    }
    return *g_engine;
}

std::string jstringToStdString(JNIEnv* env, jstring jstr) {
    if (env == nullptr || jstr == nullptr) return {};
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (chars == nullptr) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStartAudio(JNIEnv*, jobject) {
    return engine().startAudio() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeStopAudio(JNIEnv*, jobject) {
    engine().stopAudio();
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetAudioOutputConfig(
    JNIEnv*,
    jobject,
    jint deviceId,
    jint bufferBursts
) {
    return engine().setAudioOutputConfig(static_cast<int>(deviceId), static_cast<int>(bufferBursts))
        ? JNI_TRUE
        : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetEstimatedLatencyMs(JNIEnv*, jobject) {
    return static_cast<jfloat>(engine().getEstimatedLatencyMs());
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeLoadLayerSoundFont(
    JNIEnv* env,
    jobject,
    jint layerIndex,
    jstring sfPath
) {
    const int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= TmTimbresEngine::kMaxLayers) return JNI_FALSE;
    const std::string path = jstringToStdString(env, sfPath);
    if (path.empty()) return JNI_FALSE;
    return engine().loadLayerSoundFont(idx, path) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetLayerPresetCount(
    JNIEnv*,
    jobject,
    jint layerIndex
) {
    const int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= TmTimbresEngine::kMaxLayers) return 0;
    return static_cast<jint>(engine().getLayerPresetCount(idx));
}

JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetLayerPresetName(
    JNIEnv* env,
    jobject,
    jint layerIndex,
    jint presetIndex
) {
    const int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= TmTimbresEngine::kMaxLayers) {
        return env->NewStringUTF("");
    }
    const std::string name = engine().getLayerPresetName(idx, static_cast<int>(presetIndex));
    return env->NewStringUTF(name.c_str());
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOn(
    JNIEnv*,
    jobject,
    jint key,
    jfloat velocity
) {
    engine().noteOn(static_cast<int>(key), static_cast<float>(velocity));
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOff(
    JNIEnv*,
    jobject,
    jint key
) {
    engine().noteOff(static_cast<int>(key));
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeAllNotesOff(JNIEnv*, jobject) {
    engine().allNotesOff();
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetSustain(
    JNIEnv*,
    jobject,
    jboolean down
) {
    engine().setSustain(down == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetPitchBend(
    JNIEnv*,
    jobject,
    jint pitchWheel14Bit
) {
    engine().setPitchBend(static_cast<int>(pitchWheel14Bit));
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMasterGain(
    JNIEnv*,
    jobject,
    jfloat gain
) {
    engine().setMasterGain(static_cast<float>(gain));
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
    const int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= TmTimbresEngine::kMaxLayers) return;

    LayerParams& p = g_lastLayerParams[idx];
    p.enabled = (enabled == JNI_TRUE);
    p.presetIndex = static_cast<int>(presetIndex);
    p.minKey = static_cast<int>(minKey);
    p.maxKey = static_cast<int>(maxKey);
    p.octaveOffset = static_cast<int>(octaveOffset);
    p.volume01 = static_cast<float>(volume01);

    engine().setLayerConfig(
        idx,
        p.enabled,
        p.presetIndex,
        p.minKey,
        p.maxKey,
        p.octaveOffset,
        p.volume01
    );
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
    const int idx = static_cast<int>(layerIndex);
    if (idx < 0 || idx >= TmTimbresEngine::kMaxLayers) return;

    LayerParams& p = g_lastLayerParams[idx];
    p.pan = static_cast<float>(pan);
    p.brightness01 = static_cast<float>(brightness01);
    p.bass01 = static_cast<float>(bass01);
    p.mid01 = static_cast<float>(mid01);
    p.treble01 = static_cast<float>(treble01);
    p.reverb01 = static_cast<float>(reverb01);

    engine().setLayerToneFx(
        idx,
        p.pan,
        p.brightness01,
        p.bass01,
        p.mid01,
        p.treble01,
        p.reverb01
    );
}

} // extern "C"
