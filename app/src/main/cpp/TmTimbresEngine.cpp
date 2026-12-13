#include "TmTimbresEngine.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstring>

#if defined(__clang__) || defined(__GNUC__)
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wnull-pointer-subtraction"
#endif

#ifndef TSF_IMPLEMENTATION
#define TSF_IMPLEMENTATION
#endif
#include "tsf.h"

#if defined(__clang__) || defined(__GNUC__)
#pragma GCC diagnostic pop
#endif

#define LOG_TAG "TmTimbresEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr float kPi = 3.14159265358979323846f;

} // namespace

TmTimbresEngine::TmTimbresEngine() = default;

TmTimbresEngine::~TmTimbresEngine() {
    releaseAll();
}

void TmTimbresEngine::configureSoundFontLocked(LayerRuntime& layer, int sr) {
    if (!layer.soundFont) return;
    tsf_set_output(layer.soundFont, TSF_STEREO_INTERLEAVED, sr, -4.5f);
    int perLayerVoices = std::max(8, kEngineMaxVoicesTotal / kMaxLayers);
    tsf_set_max_voices(layer.soundFont, perLayerVoices);
}

void TmTimbresEngine::reconfigureAllSoundFontsLocked(int sr) {
    for (auto& layer : layers) {
        configureSoundFontLocked(layer, sr);
    }
}

void TmTimbresEngine::updateBufferSizeLocked() {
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

void TmTimbresEngine::updateLatencyEstimateLocked() {
    if (!stream) return;
    int sr = stream->getSampleRate();
    if (sr <= 0) sr = sampleRate.load();
    auto latencyRes = stream->calculateLatencyMillis();
    if (latencyRes) {
        currentLatencyMs.store(static_cast<float>(latencyRes.value()));
    } else {
        int bufFrames = stream->getBufferSizeInFrames();
        if (bufFrames > 0 && sr > 0) {
            currentLatencyMs.store(
                (static_cast<float>(bufFrames) * 1000.0f) / static_cast<float>(sr)
            );
        }
    }
}

void TmTimbresEngine::closeStreamLocked() {
    if (stream) {
        stream->stop();
        stream->close();
        stream.reset();
    }
}

void TmTimbresEngine::openStream(int requestedDeviceId, int multiplier, int mode) {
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

void TmTimbresEngine::closeStream() {
    std::lock_guard<std::mutex> lock(stateMutex);
    closeStreamLocked();
}

void TmTimbresEngine::releaseAll() {
    closeStream();
    std::lock_guard<std::mutex> lock(stateMutex);
    for (auto& layer : layers) {
        if (layer.soundFont) {
            tsf_close(layer.soundFont);
            layer.soundFont = nullptr;
        }
    }
}

bool TmTimbresEngine::startAudio() {
    openStream(deviceId.load(), bufferMultiplier.load(), qualityMode.load());
    std::lock_guard<std::mutex> lock(stateMutex);
    return stream != nullptr;
}

void TmTimbresEngine::stopAudio() {
    closeStream();
}

bool TmTimbresEngine::setAudioOutputConfig(int newDeviceId, int bufferBursts) {
    openStream(newDeviceId, bufferBursts, qualityMode.load());
    std::lock_guard<std::mutex> lock(stateMutex);
    return stream != nullptr;
}

float TmTimbresEngine::getEstimatedLatencyMs() const {
    return currentLatencyMs.load();
}

bool TmTimbresEngine::loadLayerSoundFont(int layerIndex, const char* path) {
    return loadSoundFont(layerIndex, path, 0);
}

bool TmTimbresEngine::loadSoundFont(int slotIndex, const char* path, int presetIndex) {
    if (slotIndex < 0 || slotIndex >= kMaxLayers || path == nullptr || path[0] == '\0') {
        return false;
    }

    tsf* loaded = tsf_load_filename(path);
    if (loaded == nullptr) {
        LOGE("Falha ao carregar SF2 no slot %d: %s", slotIndex, path);
        return false;
    }

    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[slotIndex];
    if (layer.soundFont != nullptr) {
        tsf_note_off_all(layer.soundFont);
        tsf_close(layer.soundFont);
        layer.soundFont = nullptr;
    }
    layer.soundFont = loaded;
    layer.presetIndex = std::max(0, presetIndex);
    tsf_bank_preset(layer.soundFont, 0, layer.presetIndex);
    configureSoundFontLocked(layer, sampleRate.load());
    return true;
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) const {
    std::lock_guard<std::mutex> lock(stateMutex);
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return 0;
    const auto& layer = layers[layerIndex];
    if (!layer.soundFont) return 0;
    return tsf_get_presetcount(layer.soundFont);
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) const {
    std::lock_guard<std::mutex> lock(stateMutex);
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return "";
    const auto& layer = layers[layerIndex];
    if (!layer.soundFont) return "";
    int count = tsf_get_presetcount(layer.soundFont);
    if (presetIndex < 0 || presetIndex >= count) return "";
    const char* name = tsf_get_presetname(layer.soundFont, presetIndex);
    return name ? std::string(name) : "";
}

void TmTimbresEngine::setLayerPreset(int slotIndex, int presetIndex) {
    if (slotIndex < 0 || slotIndex >= kMaxLayers) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[slotIndex];
    layer.presetIndex = std::max(0, presetIndex);
    if (layer.soundFont) {
        tsf_note_off_all(layer.soundFont);
        tsf_bank_preset(layer.soundFont, 0, layer.presetIndex);
    }
}

void TmTimbresEngine::setLayerEnabled(int slotIndex, bool enabled) {
    if (slotIndex < 0 || slotIndex >= kMaxLayers) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[slotIndex];
    layer.enabled = enabled;
    if (!layer.enabled && layer.soundFont) {
        tsf_note_off_all(layer.soundFont);
    }
}

void TmTimbresEngine::setLayerConfig(
    int layerIndex,
    bool enabled,
    int presetIndex,
    float gain,
    float pan,
    int /*lowNote*/,
    int /*highNote*/,
    int /*transpose*/
) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[layerIndex];
    layer.enabled = enabled;
    layer.volume = std::clamp(gain, 0.0f, 1.25f);
    layer.pan = std::clamp(pan, -1.0f, 1.0f);
    int newPreset = std::max(0, presetIndex);
    if (newPreset != layer.presetIndex) {
        layer.presetIndex = newPreset;
        if (layer.soundFont) {
            tsf_note_off_all(layer.soundFont);
            tsf_bank_preset(layer.soundFont, 0, layer.presetIndex);
        }
    }
    if (!layer.enabled && layer.soundFont) {
        tsf_note_off_all(layer.soundFont);
    }
}

void TmTimbresEngine::setLayerToneFx(
    int layerIndex,
    float brightness,
    float bass,
    float mid,
    float treble,
    float reverb
) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[layerIndex];
    layer.brightness = std::clamp(brightness, 0.0f, 1.0f);
    layer.bass = std::clamp(bass, 0.0f, 1.0f);
    layer.mid = std::clamp(mid, 0.0f, 1.0f);
    layer.treble = std::clamp(treble, 0.0f, 1.0f);
    layer.reverb = std::clamp(reverb, 0.0f, 1.0f);
}

void TmTimbresEngine::setLayerParams(
    int slotIndex,
    float volume,
    float pan,
    float brightness,
    float bass,
    float mid,
    float treble,
    float reverb
) {
    if (slotIndex < 0 || slotIndex >= kMaxLayers) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    auto& layer = layers[slotIndex];
    layer.volume = std::clamp(volume, 0.0f, 1.25f);
    layer.pan = std::clamp(pan, -1.0f, 1.0f);
    layer.brightness = std::clamp(brightness, 0.0f, 1.0f);
    layer.bass = std::clamp(bass, 0.0f, 1.0f);
    layer.mid = std::clamp(mid, 0.0f, 1.0f);
    layer.treble = std::clamp(treble, 0.0f, 1.0f);
    layer.reverb = std::clamp(reverb, 0.0f, 1.0f);
}

void TmTimbresEngine::noteOn(int note, float velocity) {
    if (muted.load()) return;
    float vel = std::clamp(velocity, 0.05f, 1.0f);
    std::lock_guard<std::mutex> lock(stateMutex);
    for (auto& layer : layers) {
        if (layer.soundFont && layer.enabled && layer.volume > 0.001f) {
            tsf_note_on(layer.soundFont, layer.presetIndex, note, vel);
        }
    }
}

void TmTimbresEngine::noteOff(int note) {
    if (sustain.load()) return;
    std::lock_guard<std::mutex> lock(stateMutex);
    for (auto& layer : layers) {
        if (layer.soundFont) {
            tsf_note_off(layer.soundFont, layer.presetIndex, note);
        }
    }
}

void TmTimbresEngine::allNotesOff() {
    std::lock_guard<std::mutex> lock(stateMutex);
    for (auto& layer : layers) {
        if (layer.soundFont) {
            tsf_note_off_all(layer.soundFont);
        }
    }
}

void TmTimbresEngine::setPitchBend(float bend) {
    pitchBend.store(std::clamp(bend, -1.0f, 1.0f));
}

void TmTimbresEngine::setSustain(bool enabled) {
    sustain.store(enabled);
    if (!enabled) {
        allNotesOff();
    }
}

void TmTimbresEngine::setMuted(bool newMuted) {
    muted.store(newMuted);
    if (newMuted) {
        allNotesOff();
    }
}

void TmTimbresEngine::setMasterGain(float gain) {
    masterVolume.store(std::clamp(gain, 0.0f, 1.2f));
}

void TmTimbresEngine::setMasterVolume(float volume) {
    setMasterGain(volume);
}

float TmTimbresEngine::getLatencyMs() const {
    return currentLatencyMs.load();
}

int TmTimbresEngine::getSampleRate() const {
    return sampleRate.load();
}

oboe::DataCallbackResult TmTimbresEngine::onAudioReady(
    oboe::AudioStream* audioStream,
    void* audioData,
    int32_t numFrames
) {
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

    for (int i = 0; i < kMaxLayers; ++i) {
        LayerRuntime& layer = layers[i];
        if (!layer.soundFont || !layer.enabled) continue;

        float effectiveGain = std::clamp(layer.volume, 0.0f, 1.25f);
        if (effectiveGain <= 0.0005f) continue;

        std::fill(layerBuffer.begin(), layerBuffer.begin() + totalSamples, 0.0f);
        tsf_render_float(layer.soundFont, layerBuffer.data(), numFrames, 0);

        float panNorm = std::clamp(layer.pan, -1.0f, 1.0f);
        float angle = (panNorm + 1.0f) * 0.25f * kPi;
        float leftPan = std::cos(angle) * effectiveGain * masterGain;
        float rightPan = std::sin(angle) * effectiveGain * masterGain;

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

bool TmTimbresEngine::onError(oboe::AudioStream* audioStream, oboe::Result error) {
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
