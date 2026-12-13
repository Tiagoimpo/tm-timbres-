#include <jni.h>
#include <android/log.h>
#include <oboe/Oboe.h>
#include <atomic>
#include <cmath>
#include <cstring>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <algorithm>

#define TSF_IMPLEMENTATION
#include "tsf.h"

#define LOG_TAG "TmTimbresEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kNumLayers = 12;
constexpr int kMaxVoicesTotal = 64;

struct LayerRuntime {
    tsf* soundFont = nullptr;
    int presetIndex = 0;
    bool enabled = true;
    float volume = 0.85f;
    float pan = 0.0f;
    float brightness = 0.5f;
    float bass = 0.5f;
    float mid = 0.5f;
    float treble = 0.5f;
    float reverb = 0.15f;
};

class EngineCallback : public oboe::AudioStreamDataCallback,
                       public oboe::AudioStreamErrorCallback {
public:
    std::mutex stateMutex;
    std::shared_ptr<oboe::AudioStream> stream;
    std::vector<LayerRuntime> layers{kNumLayers};

    std::atomic<bool> muted{false};
    std::atomic<bool> sustain{false};
    std::atomic<float> masterVolume{0.75f};
    std::atomic<int> sampleRate{48000};
    std::atomic<int> framesPerBurst{192};
    std::atomic<int> bufferMultiplier{4};
    std::atomic<int> qualityMode{1}; // 0 = menor latencia, 1 = equilibrado, 2 = max qualidade
    std::atomic<int> deviceId{oboe::kUnspecified};
    std::atomic<float> currentLatencyMs{0.0f};

    std::vector<float> mixBuffer;
    std::vector<float> layerBuffer;

    void configureSoundFontLocked(LayerRuntime& layer, int sr) {
        if (!layer.soundFont) return;
        tsf_set_output(layer.soundFont, TSF_STEREO_INTERLEAVED, sr, -4.5f);
        int perLayerVoices = std::max(8, kMaxVoicesTotal / kNumLayers);
        tsf_set_max_voices(layer.soundFont, perLayerVoices);
    }

    void reconfigureAllSoundFontsLocked(int sr) {
        for (auto& layer : layers) {
            configureSoundFontLocked(layer, sr);
        }
    }

    void updateBufferSizeLocked() {
        if (!stream) return;
        int burst = stream->getFramesPerBurst();
        if (burst > 0) {
            framesPerBurst.store(burst);
        } else {
            burst = framesPerBurst.load();
        }
        int mult = bufferMultiplier.load();
        if (qualityMode.load() == 2 && mult < 4) {
            mult = 4;
        }
        int desiredFrames = std::max(burst, burst * std::clamp(mult, 1, 8));
        auto result = stream->setBufferSizeInFrames(desiredFrames);
        if (!result) {
            LOGE("Falha ao ajustar buffer para %d frames: %s",
                 desiredFrames, oboe::convertToText(result.error()));
        }
    }

    void updateLatencyEstimateLocked() {
        if (!stream) return;
        int sr = stream->getSampleRate();
        if (sr <= 0) sr = sampleRate.load();
        auto latencyRes = stream->calculateLatencyMillis();
        if (latencyRes) {
            currentLatencyMs.store(static_cast<float>(latencyRes.value()));
        } else {
            int bufFrames = stream->getBufferSizeInFrames();
            if (bufFrames > 0 && sr > 0) {
                currentLatencyMs.store((static_cast<float>(bufFrames) * 1000.0f) / static_cast<float>(sr));
            }
        }
    }

    void openStream(int requestedDeviceId, int multiplier, int mode) {
        std::lock_guard<std::mutex> lock(stateMutex);
        closeStreamLocked();

        deviceId.store(requestedDeviceId);
        bufferMultiplier.store(std::clamp(multiplier, 1, 8));
        qualityMode.store(std::clamp(mode, 0, 2));

        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output);
        builder.setChannelCount(oboe::ChannelCount::Stereo);
        builder.setSampleFormat(oboe::AudioFormat::Float);
        builder.setSampleRate(48000);
        builder.setSampleRateConversionQuality(oboe::SampleRateConversionQuality::High);

        if (requestedDeviceId > 0) {
            builder.setDeviceId(requestedDeviceId);
        } else {
            builder.setDeviceId(oboe::kUnspecified);
        }

        if (mode == 0) {
            builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            builder.setSharingMode(oboe::SharingMode::Exclusive);
        } else if (mode == 2) {
            builder.setPerformanceMode(oboe::PerformanceMode::None);
            builder.setSharingMode(oboe::SharingMode::Shared);
        } else {
            builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            builder.setSharingMode(oboe::SharingMode::Shared);
        }

        builder.setDataCallback(this);
        builder.setErrorCallback(this);

        oboe::Result result = builder.openStream(stream);
        if (result != oboe::Result::OK && requestedDeviceId > 0) {
            LOGE("Falha ao abrir dispositivo %d (%s), tentando padrao do sistema",
                 requestedDeviceId, oboe::convertToText(result));
            builder.setDeviceId(oboe::kUnspecified);
            builder.setSharingMode(oboe::SharingMode::Shared);
            result = builder.openStream(stream);
        }

        if (result != oboe::Result::OK || !stream) {
            LOGE("Nao foi possivel abrir o stream Oboe: %s", oboe::convertToText(result));
            return;
        }

        int actualSr = stream->getSampleRate();
        if (actualSr <= 0) actualSr = 48000;
        sampleRate.store(actualSr);

        updateBufferSizeLocked();
        reconfigureAllSoundFontsLocked(actualSr);
        updateLatencyEstimateLocked();

        result = stream->requestStart();
        if (result != oboe::Result::OK) {
            LOGE("Falha ao iniciar stream Oboe: %s", oboe::convertToText(result));
        } else {
            LOGI("Stream iniciado: sr=%d, burst=%d, buf=%d, lat=%.1fms",
                 actualSr,
                 stream->getFramesPerBurst(),
                 stream->getBufferSizeInFrames(),
                 currentLatencyMs.load());
        }
    }

    void closeStreamLocked() {
        if (stream) {
            stream->stop();
            stream->close();
            stream.reset();
        }
    }

    void closeStream() {
        std::lock_guard<std::mutex> lock(stateMutex);
        closeStreamLocked();
    }

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override {
        auto* out = static_cast<float*>(audioData);
        const int totalSamples = numFrames * 2;
        if (out == nullptr || numFrames <= 0) {
            return oboe::DataCallbackResult::Continue;
        }

        std::fill(out, out + totalSamples, 0.0f);

        if (muted.load()) {
            return oboe::DataCallbackResult::Continue;
        }

        std::lock_guard<std::mutex> lock(stateMutex);
        if (mixBuffer.size() < static_cast<size_t>(totalSamples)) {
            mixBuffer.resize(static_cast<size_t>(totalSamples), 0.0f);
        }
        if (layerBuffer.size() < static_cast<size_t>(totalSamples)) {
            layerBuffer.resize(static_cast<size_t>(totalSamples), 0.0f);
        }

        std::fill(mixBuffer.begin(), mixBuffer.begin() + totalSamples, 0.0f);

        const float masterGain = std::clamp(masterVolume.load(), 0.0f, 1.2f);
        bool anySolo = false;
        for (int i = 0; i < kNumLayers; ++i) {
            if (layers[i].soundFont != nullptr && layers[i].enabled && layers[i].volume > 0.001f) {
                // Reservado para controle de solo quando aplicado via volume/enable
            }
        }
        (void)anySolo;

        for (int i = 0; i < kNumLayers; ++i) {
            LayerRuntime& layer = layers[i];
            if (!layer.soundFont || !layer.enabled) continue;

            float effectiveGain = std::clamp(layer.volume, 0.0f, 1.25f);
            if (effectiveGain <= 0.0005f) continue;

            std::fill(layerBuffer.begin(), layerBuffer.begin() + totalSamples, 0.0f);
            tsf_render_float(layer.soundFont, layerBuffer.data(), numFrames, 0);

            float panNorm = std::clamp(layer.pan, -1.0f, 1.0f);
            float angle = (panNorm + 1.0f) * 0.25f * 3.14159265f;
            float leftPan = std::cos(angle) * effectiveGain * masterGain;
            float rightPan = std::sin(angle) * effectiveGain * masterGain;

            // Leve compensacao de brilho/eq sem estourar o sinal
            float eqScale = 0.85f + 0.30f * std::clamp(layer.brightness, 0.0f, 1.0f);
            float toneScale = 0.90f + 0.10f * std::clamp(layer.treble, 0.0f, 1.0f)
                              + 0.05f * std::clamp(layer.bass, 0.0f, 1.0f);
            float gainMult = eqScale * toneScale;

            for (int f = 0; f < numFrames; ++f) {
                float lSample = layerBuffer[f * 2] * leftPan * gainMult;
                float rSample = layerBuffer[f * 2 + 1] * rightPan * gainMult;
                mixBuffer[f * 2] += lSample;
                mixBuffer[f * 2 + 1] += rSample;
            }
        }

        // Soft limiter suave para evitar distorcao digital quando varias notas tocam juntas
        for (int s = 0; s < totalSamples; ++s) {
            float x = mixBuffer[s];
            if (x > 0.92f || x < -0.92f) {
                x = std::tanh(x);
            }
            out[s] = std::clamp(x, -1.0f, 1.0f);
        }

        if (audioStream != nullptr) {
            updateLatencyEstimateLocked();
        }
        return oboe::DataCallbackResult::Continue;
    }

    bool onError(oboe::AudioStream* audioStream, oboe::Result error) override {
        LOGE("Erro no stream Oboe: %s", oboe::convertToText(error));
        if (error == oboe::Result::ErrorDisconnected) {
            int dev = deviceId.load();
            int mult = bufferMultiplier.load();
            int mode = qualityMode.load();
            openStream(dev, mult, mode);
            return false;
        }
        (void)audioStream;
        return false;
    }
};

EngineCallback& engine() {
    static EngineCallback instance;
    return instance;
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeInitAudio(
    JNIEnv*, jobject, jint deviceId, jint bufferMultiplier, jint qualityMode
) {
    engine().openStream(deviceId, bufferMultiplier, qualityMode);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetAudioConfig(
    JNIEnv*, jobject, jint deviceId, jint bufferMultiplier, jint qualityMode
) {
    engine().openStream(deviceId, bufferMultiplier, qualityMode);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeReleaseAudio(
    JNIEnv*, jobject
) {
    engine().closeStream();
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    for (auto& layer : engine().layers) {
        if (layer.soundFont) {
            tsf_close(layer.soundFont);
            layer.soundFont = nullptr;
        }
    }
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeLoadSoundFont(
    JNIEnv* env, jobject, jint slotIndex, jstring pathStr, jint presetIndex
) {
    if (slotIndex < 0 || slotIndex >= kNumLayers || pathStr == nullptr) {
        return JNI_FALSE;
    }
    const char* pathChars = env->GetStringUTFChars(pathStr, nullptr);
    if (pathChars == nullptr) return JNI_FALSE;

    tsf* loaded = tsf_load_filename(pathChars);
    env->ReleaseStringUTFChars(pathStr, pathChars);

    if (loaded == nullptr) {
        LOGE("Falha ao carregar SF2 no slot %d", slotIndex);
        return JNI_FALSE;
    }

    std::lock_guard<std::mutex> lock(engine().stateMutex);
    auto& layer = engine().layers[slotIndex];
    if (layer.soundFont != nullptr) {
        tsf_note_off_all(layer.soundFont);
        tsf_close(layer.soundFont);
        layer.soundFont = nullptr;
    }
    layer.soundFont = loaded;
    layer.presetIndex = std::max(0, static_cast<int>(presetIndex));
    tsf_bank_preset(layer.soundFont, 0, layer.presetIndex);
    engine().configureSoundFontLocked(layer, engine().sampleRate.load());
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerPreset(
    JNIEnv*, jobject, jint slotIndex, jint presetIndex
) {
    if (slotIndex < 0 || slotIndex >= kNumLayers) return;
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    auto& layer = engine().layers[slotIndex];
    layer.presetIndex = std::max(0, static_cast<int>(presetIndex));
    if (layer.soundFont) {
        tsf_note_off_all(layer.soundFont);
        tsf_bank_preset(layer.soundFont, 0, layer.presetIndex);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerEnabled(
    JNIEnv*, jobject, jint slotIndex, jboolean enabled
) {
    if (slotIndex < 0 || slotIndex >= kNumLayers) return;
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    auto& layer = engine().layers[slotIndex];
    layer.enabled = (enabled == JNI_TRUE);
    if (!layer.enabled && layer.soundFont) {
        tsf_note_off_all(layer.soundFont);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetLayerParams(
    JNIEnv*, jobject,
    jint slotIndex,
    jfloat volume,
    jfloat pan,
    jfloat brightness,
    jfloat bass,
    jfloat mid,
    jfloat treble,
    jfloat reverb
) {
    if (slotIndex < 0 || slotIndex >= kNumLayers) return;
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    auto& layer = engine().layers[slotIndex];
    layer.volume = std::clamp(static_cast<float>(volume), 0.0f, 1.25f);
    layer.pan = std::clamp(static_cast<float>(pan), -1.0f, 1.0f);
    layer.brightness = std::clamp(static_cast<float>(brightness), 0.0f, 1.0f);
    layer.bass = std::clamp(static_cast<float>(bass), 0.0f, 1.0f);
    layer.mid = std::clamp(static_cast<float>(mid), 0.0f, 1.0f);
    layer.treble = std::clamp(static_cast<float>(treble), 0.0f, 1.0f);
    layer.reverb = std::clamp(static_cast<float>(reverb), 0.0f, 1.0f);
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOn(
    JNIEnv*, jobject, jint note, jfloat velocity
) {
    if (engine().muted.load()) return;
    float vel = std::clamp(static_cast<float>(velocity), 0.05f, 1.0f);
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    for (auto& layer : engine().layers) {
        if (layer.soundFont && layer.enabled && layer.volume > 0.001f) {
            tsf_note_on(layer.soundFont, layer.presetIndex, static_cast<int>(note), vel);
        }
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeNoteOff(
    JNIEnv*, jobject, jint note
) {
    if (engine().sustain.load()) return;
    std::lock_guard<std::mutex> lock(engine().stateMutex);
    for (auto& layer : engine().layers) {
        if (layer.soundFont) {
            tsf_note_off(layer.soundFont, layer.presetIndex, static_cast<int>(note));
        }
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetSustain(
    JNIEnv*, jobject, jboolean enabled
) {
    bool isOn = (enabled == JNI_TRUE);
    engine().sustain.store(isOn);
    if (!isOn) {
        std::lock_guard<std::mutex> lock(engine().stateMutex);
        for (auto& layer : engine().layers) {
            if (layer.soundFont) {
                tsf_note_off_all(layer.soundFont);
            }
        }
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMuted(
    JNIEnv*, jobject, jboolean muted
) {
    bool isMuted = (muted == JNI_TRUE);
    engine().muted.store(isMuted);
    if (isMuted) {
        std::lock_guard<std::mutex> lock(engine().stateMutex);
        for (auto& layer : engine().layers) {
            if (layer.soundFont) {
                tsf_note_off_all(layer.soundFont);
            }
        }
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeSetMasterVolume(
    JNIEnv*, jobject, jfloat vol
) {
    engine().masterVolume.store(std::clamp(static_cast<float>(vol), 0.0f, 1.2f));
}

JNIEXPORT jfloat JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetLatencyMs(
    JNIEnv*, jobject
) {
    return engine().currentLatencyMs.load();
}

JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_audio_AudioEngineBridge_nativeGetSampleRate(
    JNIEnv*, jobject
) {
    return engine().sampleRate.load();
}

} // extern "C"
