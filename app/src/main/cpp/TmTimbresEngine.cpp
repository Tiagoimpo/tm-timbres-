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

namespace tmtimbres {

namespace {

constexpr float kPi = 3.14159265358979323846f;

int clampMidiNote(int note) {
    return std::clamp(note, 0, 127);
}

int computeEffectiveNote(const LayerRuntime& layer, int rawNote) {
    return clampMidiNote(rawNote + layer.transposeSemitones);
}

bool isNoteInRange(const LayerRuntime& layer, int rawNote) {
    int low = clampMidiNote(layer.minKey);
    int high = clampMidiNote(layer.maxKey);
    if (low > high) {
        std::swap(low, high);
    }
    return rawNote >= low && rawNote <= high;
}

} // namespace

TmTimbresEngine::TmTimbresEngine()
    : mixBuffer(kMaxCallbackFrames * 2, 0.0f),
      layerBuffer(kMaxCallbackFrames * 2, 0.0f) {}

TmTimbresEngine::~TmTimbresEngine() {
    releaseAll();
}

void TmTimbresEngine::configureSoundFontLocked(LayerRuntime& layer, int sr, int activeLayerCount) const {
    if (!layer.soundFont) return;
    int safeSr = sr > 0 ? sr : 48000;
    tsf_set_output(layer.soundFont, TSF_STEREO_INTERLEAVED, safeSr, -9.0f);
    int divisor = std::max(1, activeLayerCount);
    int perLayerVoices = std::clamp(kMaxTotalVoices / divisor, 32, kMaxTotalVoices);
    tsf_set_max_voices(layer.soundFont, perLayerVoices);

    // Prepare the channel before the audio callback starts using this SF2.
    tsf_channel_set_presetindex(layer.soundFont, 0, layer.presetIndex);
    tsf_channel_set_pitchrange(layer.soundFont, 0, 2.0f);
    const float bend = std::clamp(pitchBend.load(), -1.0f, 1.0f);
    const int wheel = std::clamp(
        static_cast<int>(std::lround((bend + 1.0f) * 0.5f * 16383.0f)),
        0, 16383
    );
    tsf_channel_set_pitchwheel(layer.soundFont, 0, wheel);
    tsf_channel_set_sustain(layer.soundFont, 0, sustain.load() ? 1 : 0);
}

void TmTimbresEngine::reconfigureAllSoundFontsLocked(int sr) {
    int activeCount = 0;
    for (const auto& l : layers) {
        if (l.soundFont && l.enabled && l.gain > 0.0005f) {
            ++activeCount;
        }
    }
    for (auto& layer : layers) {
        configureSoundFontLocked(layer, sr, activeCount);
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
        estimatedLatencyMs.store(static_cast<float>(latencyRes.value()));
    } else {
        int bufFrames = stream->getBufferSizeInFrames();
        if (bufFrames > 0 && sr > 0) {
            estimatedLatencyMs.store(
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

void TmTimbresEngine::releaseAllSoundFontsLocked() {
    for (auto& layer : layers) {
        if (layer.soundFont) {
            tsf_channel_note_off_all(layer.soundFont, 0);
            tsf_close(layer.soundFont);
            layer.soundFont = nullptr;
        }
    }
}

bool TmTimbresEngine::configureStream(int requestedDeviceId, int multiplier, int mode) {
    std::lock_guard<std::mutex> lock(stateMutex);
    closeStreamLocked();

    sustain.store(false);
    muted.store(false);

    deviceId.store(requestedDeviceId);
    bufferMultiplier.store(std::clamp(multiplier, 1, 8));
    qualityMode.store(std::clamp(mode, 0, 2));

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output);
    builder.setChannelCount(oboe::ChannelCount::Stereo);
    builder.setFormat(oboe::AudioFormat::Float);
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
        stream.reset();
        return false;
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
        closeStreamLocked();
        return false;
    }

    LOGI("Stream iniciado: sr=%d, burst=%d, buf=%d, lat=%.1fms",
         actualSr,
         stream->getFramesPerBurst(),
         stream->getBufferSizeInFrames(),
         estimatedLatencyMs.load());
    return true;
}

bool TmTimbresEngine::startAudio() {
    return configureStream(deviceId.load(), bufferMultiplier.load(), qualityMode.load());
}

void TmTimbresEngine::stopAudio() {
    std::lock_guard<std::mutex> lock(stateMutex);
    closeStreamLocked();
}

bool TmTimbresEngine::setAudioOutputConfig(int newDeviceId, int bufferBursts) {
    return configureStream(newDeviceId, bufferBursts, qualityMode.load());
}

void TmTimbresEngine::releaseAll() {
    std::lock_guard<std::mutex> lock(stateMutex);
    closeStreamLocked();
    releaseAllSoundFontsLocked();
}

bool TmTimbresEngine::loadLayerSoundFont(int layerIndex, const char* path) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers || path == nullptr || path[0] == '\0') {
        return false;
    }

    tsf* loaded = tsf_load_filename(path);
    if (loaded == nullptr) {
        LOGE("Falha ao carregar SF2 no slot %d: %s", layerIndex, path);
        return false;
    }

    std::lock_guard<std::mutex> lock(stateMutex);
    LayerRuntime& layer = layers[layerIndex];
    if (layer.soundFont != nullptr) {
        tsf_note_off_all(layer.soundFont);
        tsf_close(layer.soundFont);
        layer.soundFont = nullptr;
    }

    layer.soundFont = loaded;
    int presetCount = tsf_get_presetcount(layer.soundFont);
    if (presetCount > 0) {
        layer.presetIndex = std::clamp(layer.presetIndex, 0, presetCount - 1);
    } else {
        layer.presetIndex = 0;
    }

    reconfigureAllSoundFontsLocked(sampleRate.load());
    return true;
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) const {
    std::lock_guard<std::mutex> lock(stateMutex);
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return 0;
    const LayerRuntime& layer = layers[layerIndex];
    if (!layer.soundFont) return 0;
    return tsf_get_presetcount(layer.soundFont);
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) const {
    std::lock_guard<std::mutex> lock(stateMutex);
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return "";
    const LayerRuntime& layer = layers[layerIndex];
    if (!layer.soundFont) return "";
    int count = tsf_get_presetcount(layer.soundFont);
    if (presetIndex < 0 || presetIndex >= count) return "";
    const char* name = tsf_get_presetname(layer.soundFont, presetIndex);
    return name ? std::string(name) : "";
}

void TmTimbresEngine::setLayerConfig(
    int layerIndex,
    bool enabled,
    int presetIndex,
    float gain,
    float pan,
    int lowNote,
    int highNote,
    int transpose
) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return;

    std::lock_guard<std::mutex> lock(stateMutex);
    LayerRuntime& layer = layers[layerIndex];
    layer.enabled = enabled;
    layer.gain = std::clamp(gain, 0.0f, 1.25f);
    layer.pan = std::clamp(pan, -1.0f, 1.0f);
    layer.minKey = clampMidiNote(lowNote);
    layer.maxKey = clampMidiNote(highNote);
    if (layer.minKey > layer.maxKey) {
        std::swap(layer.minKey, layer.maxKey);
    }
    layer.transposeSemitones = std::clamp(transpose, -48, 48);

    int safePreset = std::max(0, presetIndex);
    if (layer.soundFont) {
        int count = tsf_get_presetcount(layer.soundFont);
        if (count > 0) {
            safePreset = std::clamp(safePreset, 0, count - 1);
        }
        if (safePreset != layer.presetIndex) {
            tsf_channel_note_off_all(layer.soundFont, 0);
        }
    }
    layer.presetIndex = safePreset;
    if (layer.soundFont) {
        tsf_channel_set_presetindex(layer.soundFont, 0, layer.presetIndex);
    }

    if (!layer.enabled && layer.soundFont) {
        tsf_channel_note_off_all(layer.soundFont, 0);
    }
    reconfigureAllSoundFontsLocked(sampleRate.load());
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
    LayerRuntime& layer = layers[layerIndex];
    layer.brightness = std::clamp(brightness, 0.0f, 1.0f);
    layer.bass = std::clamp(bass, 0.0f, 1.0f);
    layer.mid = std::clamp(mid, 0.0f, 1.0f);
    layer.treble = std::clamp(treble, 0.0f, 1.0f);
    layer.reverb = std::clamp(reverb, 0.0f, 1.0f);
}

void TmTimbresEngine::noteOn(int note, float velocity) {
    if (muted.load(std::memory_order_relaxed)) return;
    MidiEvent event{MidiEventType::NoteOn, clampMidiNote(note),
                    std::clamp(velocity, 0.05f, 1.0f)};
    if (!midiEvents.push(event)) {
        droppedMidiEvents.fetch_add(1, std::memory_order_relaxed);
    }
}

void TmTimbresEngine::noteOff(int note) {
    MidiEvent event{MidiEventType::NoteOff, clampMidiNote(note), 0.0f};
    if (!midiEvents.push(event)) {
        // A lost Note Off can leave a voice hanging. Panic is consumed by the
        // audio callback and safely releases every layer on the synth thread.
        midiPanic.store(true, std::memory_order_release);
        droppedMidiEvents.fetch_add(1, std::memory_order_relaxed);
    }
}

void TmTimbresEngine::allNotesOff() {
    MidiEvent event{MidiEventType::AllNotesOff, 0, 0.0f};
    if (!midiEvents.push(event)) {
        midiPanic.store(true, std::memory_order_release);
    }
}

void TmTimbresEngine::setPitchBend(float bend) {
    const float safeBend = std::clamp(bend, -1.0f, 1.0f);
    pitchBend.store(safeBend, std::memory_order_relaxed);
    MidiEvent event{MidiEventType::PitchBend, 0, safeBend};
    if (!midiEvents.push(event)) {
        // Latest-value fallback prevents a dropped wheel event from leaving
        // the instrument permanently bent.
        pitchBendPending.store(true, std::memory_order_release);
    }
}

void TmTimbresEngine::setSustain(bool enabled) {
    sustain.store(enabled, std::memory_order_relaxed);
    MidiEvent event{MidiEventType::Sustain, 0, enabled ? 1.0f : 0.0f};
    if (!midiEvents.push(event)) {
        sustainPending.store(true, std::memory_order_release);
    }
}

void TmTimbresEngine::processPendingMidiEventsLocked() {
    MidiEvent event;
    while (midiEvents.pop(event)) {
        switch (event.type) {
            case MidiEventType::NoteOn:
                if (!muted.load(std::memory_order_relaxed)) {
                    for (LayerRuntime& layer : layers) {
                        if (!layer.soundFont || !layer.enabled || layer.gain <= 0.0005f) continue;
                        if (!isNoteInRange(layer, event.note)) continue;
                        tsf_channel_note_on(layer.soundFont, 0,
                            computeEffectiveNote(layer, event.note), event.value);
                    }
                }
                break;
            case MidiEventType::NoteOff:
                for (LayerRuntime& layer : layers) {
                    if (!layer.soundFont) continue;
                    int effectiveNote = computeEffectiveNote(layer, event.note);
                    tsf_channel_note_off(layer.soundFont, 0, effectiveNote);
                    if (effectiveNote != event.note) {
                        tsf_channel_note_off(layer.soundFont, 0, event.note);
                    }
                }
                break;
            case MidiEventType::AllNotesOff:
                for (LayerRuntime& layer : layers) {
                    if (layer.soundFont) tsf_channel_note_off_all(layer.soundFont, 0);
                }
                break;
            case MidiEventType::PitchBend: {
                int wheel = std::clamp(static_cast<int>(std::lround(
                    (event.value + 1.0f) * 0.5f * 16383.0f)), 0, 16383);
                for (LayerRuntime& layer : layers) {
                    if (layer.soundFont) tsf_channel_set_pitchwheel(layer.soundFont, 0, wheel);
                }
                break;
            }
            case MidiEventType::Sustain:
                for (LayerRuntime& layer : layers) {
                    if (layer.soundFont) {
                        tsf_channel_set_sustain(layer.soundFont, 0, event.value >= 0.5f ? 1 : 0);
                    }
                }
                break;
        }
    }

    // Apply panic after draining queued events so no older pending Note On
    // can retrigger a voice immediately after the emergency release.
    if (midiPanic.exchange(false, std::memory_order_acq_rel)) {
        for (LayerRuntime& layer : layers) {
            if (layer.soundFont) tsf_channel_note_off_all(layer.soundFont, 0);
        }
    }

    if (pitchBendPending.exchange(false, std::memory_order_acq_rel)) {
        float bend = pitchBend.load(std::memory_order_relaxed);
        int wheel = std::clamp(static_cast<int>(std::lround(
            (bend + 1.0f) * 0.5f * 16383.0f)), 0, 16383);
        for (LayerRuntime& layer : layers) {
            if (layer.soundFont) tsf_channel_set_pitchwheel(layer.soundFont, 0, wheel);
        }
    }
    if (sustainPending.exchange(false, std::memory_order_acq_rel)) {
        bool enabled = sustain.load(std::memory_order_relaxed);
        for (LayerRuntime& layer : layers) {
            if (layer.soundFont) tsf_channel_set_sustain(layer.soundFont, 0, enabled ? 1 : 0);
        }
    }
}

void TmTimbresEngine::setMuted(bool newMuted) {
    muted.store(newMuted);
    if (newMuted) {
        allNotesOff();
    }
}

void TmTimbresEngine::setMasterGain(float gain) {
    masterGain.store(std::clamp(gain, 0.0f, 1.2f));
}

float TmTimbresEngine::getEstimatedLatencyMs() const {
    return estimatedLatencyMs.load();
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

    // Never wait for control-thread work inside the real-time audio callback.
    // If a configuration/load operation owns the state lock, this block stays silent
    // instead of blocking the audio thread and risking an underrun or stop deadlock.
    std::unique_lock<std::mutex> lock(stateMutex, std::try_to_lock);
    if (!lock.owns_lock()) {
        return oboe::DataCallbackResult::Continue;
    }

    // Buffers are allocated once in the constructor. Do not allocate or resize here.
    if (totalSamples > static_cast<int>(mixBuffer.size()) ||
        totalSamples > static_cast<int>(layerBuffer.size())) {
        return oboe::DataCallbackResult::Continue;
    }

    // Consume MIDI on the audio thread only: TinySoundFont state is never
    // mutated concurrently by the USB receiver or UI thread.
    processPendingMidiEventsLocked();
    std::fill(mixBuffer.begin(), mixBuffer.begin() + totalSamples, 0.0f);

    const float master = std::clamp(masterGain.load(), 0.0f, 1.2f);
    // Pitch bend is stored for the synth integration path; conversion is kept
    // out of the callback until the SF2 engine applies per-channel bend safely.

    float reverbSendWeighted = 0.0f;
    float reverbWeight = 0.0f;
    int renderedLayerCount = 0;

    for (int i = 0; i < kMaxLayers; ++i) {
        LayerRuntime& layer = layers[i];
        if (!layer.soundFont || !layer.enabled) continue;

        float effectiveGain = std::clamp(layer.gain, 0.0f, 1.25f);
        if (effectiveGain <= 0.0005f) continue;
        ++renderedLayerCount;
        reverbSendWeighted += std::clamp(layer.reverb, 0.0f, 1.0f) * effectiveGain;
        reverbWeight += effectiveGain;

        std::fill(layerBuffer.begin(), layerBuffer.begin() + totalSamples, 0.0f);
        tsf_render_float(layer.soundFont, layerBuffer.data(), numFrames, 0);

        float panNorm = std::clamp(layer.pan, -1.0f, 1.0f);
        float angle = (panNorm + 1.0f) * 0.25f * kPi;
        float leftGain = std::cos(angle) * effectiveGain * master;
        float rightGain = std::sin(angle) * effectiveGain * master;

        float eqScale = 0.85f + 0.30f * std::clamp(layer.brightness, 0.0f, 1.0f);
        float toneScale = 0.90f
                          + 0.08f * std::clamp(layer.treble, 0.0f, 1.0f)
                          + 0.05f * std::clamp(layer.bass, 0.0f, 1.0f)
                          + 0.02f * std::clamp(layer.mid, 0.0f, 1.0f);
        float gainMult = eqScale * toneScale;

        for (int f = 0; f < numFrames; ++f) {
            float lSample = layerBuffer[f * 2] * leftGain * gainMult;
            float rSample = layerBuffer[f * 2 + 1] * rightGain * gainMult;
            mixBuffer[f * 2] += lSample;
            mixBuffer[f * 2 + 1] += rSample;
        }
    }

    // Four parallel feedback-comb lines create a compact room-style reverb.
    // All delay memory is preallocated; this path performs no allocation or locking.
    const float reverbAmount = reverbWeight > 0.0005f
        ? std::clamp(reverbSendWeighted / reverbWeight, 0.0f, 1.0f)
        : 0.0f;
    const float reverbWet = reverbAmount * 0.42f;
    const int sr = std::max(sampleRate.load(std::memory_order_relaxed), 8000);
    const int reverbDelayLengths[4] = {
        std::clamp(static_cast<int>(sr * 0.0297f), 1, static_cast<int>(kReverbBufferSize)),
        std::clamp(static_cast<int>(sr * 0.0371f), 1, static_cast<int>(kReverbBufferSize)),
        std::clamp(static_cast<int>(sr * 0.0411f), 1, static_cast<int>(kReverbBufferSize)),
        std::clamp(static_cast<int>(sr * 0.0437f), 1, static_cast<int>(kReverbBufferSize))
    };
    const float reverbFeedback[4] = {0.73f, 0.71f, 0.69f, 0.67f};

    for (int frame = 0; frame < numFrames; ++frame) {
        const float dryLeft = mixBuffer[frame * 2];
        const float dryRight = mixBuffer[frame * 2 + 1];
        float wetLeft = 0.0f;
        float wetRight = 0.0f;

        for (int comb = 0; comb < 4; ++comb) {
            const int delayLength = reverbDelayLengths[comb];
            const int leftSlot = comb * 2;
            const int rightSlot = leftSlot + 1;

            std::size_t leftIndex = reverbWriteIndices[leftSlot];
            if (leftIndex >= static_cast<std::size_t>(delayLength)) leftIndex = 0;
            const float leftDelayed = reverbDelayBuffers[leftSlot][leftIndex];
            const float leftDamped = leftDelayed * 0.72f + reverbDampState[leftSlot] * 0.28f;
            reverbDampState[leftSlot] = leftDamped;
            reverbDelayBuffers[leftSlot][leftIndex] = dryLeft * 0.18f + leftDamped * reverbFeedback[comb];
            reverbWriteIndices[leftSlot] = (leftIndex + 1) % static_cast<std::size_t>(delayLength);
            wetLeft += leftDelayed;

            std::size_t rightIndex = reverbWriteIndices[rightSlot];
            if (rightIndex >= static_cast<std::size_t>(delayLength)) rightIndex = 0;
            const float rightDelayed = reverbDelayBuffers[rightSlot][rightIndex];
            const float rightDamped = rightDelayed * 0.72f + reverbDampState[rightSlot] * 0.28f;
            reverbDampState[rightSlot] = rightDamped;
            reverbDelayBuffers[rightSlot][rightIndex] = dryRight * 0.18f + rightDamped * reverbFeedback[comb];
            reverbWriteIndices[rightSlot] = (rightIndex + 1) % static_cast<std::size_t>(delayLength);
            wetRight += rightDelayed;
        }

        mixBuffer[frame * 2] = dryLeft * (1.0f - reverbWet) + (wetLeft * 0.25f) * reverbWet;
        mixBuffer[frame * 2 + 1] = dryRight * (1.0f - reverbWet) + (wetRight * 0.25f) * reverbWet;
    }

    const float layerHeadroom = renderedLayerCount > 1
        ? 1.0f / std::sqrt(static_cast<float>(renderedLayerCount))
        : 1.0f;

    // Smooth soft-knee peak control avoids abrupt clipping on summed layers.
    constexpr float limiterKnee = 0.78f;
    constexpr float limiterRange = 0.22f;
    for (int s = 0; s < totalSamples; ++s) {
        const float x = mixBuffer[s] * layerHeadroom;
        const float magnitude = std::fabs(x);
        if (magnitude <= limiterKnee) {
            out[s] = x;
        } else {
            const float compressed = limiterKnee + limiterRange *
                std::tanh((magnitude - limiterKnee) / limiterRange);
            out[s] = std::copysign(std::min(compressed, 0.999f), x);
        }
    }

    return oboe::DataCallbackResult::Continue;
}

bool TmTimbresEngine::onError(oboe::AudioStream* audioStream, oboe::Result error) {
    LOGE("Erro no stream Oboe: %s", oboe::convertToText(error));
    if (error == oboe::Result::ErrorDisconnected) {
        int dev = deviceId.load();
        int mult = bufferMultiplier.load();
        int mode = qualityMode.load();
        configureStream(dev, mult, mode);
        return false;
    }
    (void)audioStream;
    return false;
}

} // namespace tmtimbres
