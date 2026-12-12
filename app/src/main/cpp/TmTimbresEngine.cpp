#include "TmTimbresEngine.h"

#define TSF_IMPLEMENTATION
#include "tsf.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kTwoPi = 6.28318530717958647692f;
} // namespace

TmTimbresEngine::TmTimbresEngine() {
    for (int i = 0; i < kMaxLayers; ++i) {
        layers_[i] = LayerRuntime{};
        layers_[i].enabled = (i == 0);
    }
    mixScratchBuffer_.resize(4096 * 2, 0.0f);
}

TmTimbresEngine::~TmTimbresEngine() {
    stopAudio();
    std::lock_guard<std::mutex> lock(streamMutex_);
    for (auto& layer : layers_) {
        if (layer.soundFont != nullptr) {
            tsf_close(layer.soundFont);
            layer.soundFont = nullptr;
        }
    }
    drainRetiredSoundFonts();
}

float TmTimbresEngine::sanitizeFinite(float value, float fallback) {
    return std::isfinite(value) ? value : fallback;
}

float TmTimbresEngine::flushDenormal(float value) {
    return (std::fabs(value) < 1.0e-20f) ? 0.0f : value;
}

int TmTimbresEngine::clampLayerIndex(int index) {
    return std::clamp(index, 0, kMaxLayers - 1);
}

int TmTimbresEngine::clampMidiKey(int key) {
    return std::clamp(key, 0, 127);
}

int TmTimbresEngine::clampOctave(int octave) {
    return std::clamp(octave, -4, 4);
}

int TmTimbresEngine::clampPitchBend(int bend14Bit) {
    return std::clamp(bend14Bit, 0, 16383);
}

int TmTimbresEngine::clampBursts(int bursts) {
    return std::clamp(bursts, 2, 8);
}

bool TmTimbresEngine::startAudio() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (audioStream_) {
        oboe::StreamState state = audioStream_->getState();
        if (state == oboe::StreamState::Started || state == oboe::StreamState::Open) {
            return true;
        }
        audioStream_->close();
        audioStream_.reset();
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
        ->setCallback(this);

    const int devId = targetDeviceId_.load(std::memory_order_acquire);
    if (devId > 0) {
        builder.setDeviceId(devId);
    }

    oboe::Result result = builder.openStream(audioStream_);
    if (result != oboe::Result::OK && builder.getSharingMode() == oboe::SharingMode::Exclusive) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(audioStream_);
    }

    if (result != oboe::Result::OK || !audioStream_) {
        audioStream_.reset();
        return false;
    }

    const int sr = audioStream_->getSampleRate();
    if (sr > 0) {
        sampleRate_.store(sr, std::memory_order_release);
        for (auto& layer : layers_) {
            if (layer.soundFont != nullptr) {
                tsf_set_output(layer.soundFont, TSF_STEREO_INTERLEAVED, sr, 0.0f);
            }
        }
    }

    const int framesPerBurst = audioStream_->getFramesPerBurst();
    const int bursts = clampBursts(bufferBursts_.load(std::memory_order_acquire));
    if (framesPerBurst > 0) {
        audioStream_->setBufferSizeInFrames(framesPerBurst * bursts);
    }

    result = audioStream_->requestStart();
    if (result != oboe::Result::OK) {
        audioStream_->close();
        audioStream_.reset();
        return false;
    }

    const double latMs = audioStream_->calculateLatencyMillis();
    if (std::isfinite(latMs) && latMs >= 0.0) {
        estimatedLatencyMs_.store(static_cast<float>(latMs), std::memory_order_release);
    }

    streamNeedsRestart_.store(false, std::memory_order_release);
    return true;
}

void TmTimbresEngine::stopAudio() {
    std::shared_ptr<oboe::AudioStream> streamCopy;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        streamCopy = audioStream_;
        audioStream_.reset();
    }

    if (streamCopy) {
        streamCopy->requestStop();
        streamCopy->close();
    }
    drainRetiredSoundFonts();
}

bool TmTimbresEngine::setAudioOutputConfig(int deviceId, int bufferBursts) {
    targetDeviceId_.store(std::max(0, deviceId), std::memory_order_release);
    bufferBursts_.store(clampBursts(bufferBursts), std::memory_order_release);

    std::shared_ptr<oboe::AudioStream> streamCopy;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        streamCopy = audioStream_;
    }

    if (!streamCopy) {
        return startAudio();
    }

    const int framesPerBurst = streamCopy->getFramesPerBurst();
    if (framesPerBurst > 0) {
        streamCopy->setBufferSizeInFrames(framesPerBurst * clampBursts(bufferBursts));
    }

    if (streamCopy->getDeviceId() != std::max(0, deviceId)) {
        stopAudio();
        return startAudio();
    }

    const double latMs = streamCopy->calculateLatencyMillis();
    if (std::isfinite(latMs) && latMs >= 0.0) {
        estimatedLatencyMs_.store(static_cast<float>(latMs), std::memory_order_release);
    }
    return true;
}

float TmTimbresEngine::getEstimatedLatencyMs() {
    std::shared_ptr<oboe::AudioStream> streamCopy;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        streamCopy = audioStream_;
    }
    if (streamCopy) {
        const double latMs = streamCopy->calculateLatencyMillis();
        if (std::isfinite(latMs) && latMs >= 0.0) {
            const float fLat = static_cast<float>(latMs);
            estimatedLatencyMs_.store(fLat, std::memory_order_release);
            return fLat;
        }
    }
    return estimatedLatencyMs_.load(std::memory_order_acquire);
}

bool TmTimbresEngine::loadLayerSoundFont(int layerIndex, const std::string& path) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers || path.empty()) {
        return false;
    }

    tsf* newSf = tsf_load_filename(path.c_str());
    if (newSf == nullptr) {
        return false;
    }

    const int sr = sampleRate_.load(std::memory_order_acquire);
    tsf_set_output(newSf, TSF_STEREO_INTERLEAVED, sr > 0 ? sr : 48000, 0.0f);
    refreshPresetCache(layerIndex, newSf);

    AudioCommand cmd;
    cmd.type = CommandType::LoadSoundFont;
    cmd.layerIndex = layerIndex;
    std::snprintf(cmd.sfPath, sizeof(cmd.sfPath), "%s", path.c_str());

    // Passa o ponteiro via comando lock-free para troca segura na thread de áudio
    // e descarte posterior fora do callback.
    tsf* oldPtr = nullptr;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        oldPtr = layers_[layerIndex].soundFont;
        layers_[layerIndex].soundFont = newSf;
        layers_[layerIndex].sfPath = path;
    }
    if (oldPtr != nullptr && oldPtr != newSf) {
        retireSoundFont(oldPtr);
    }

    AudioCommand notifyCmd;
    notifyCmd.type = CommandType::SetLayerConfig;
    notifyCmd.layerIndex = layerIndex;
    notifyCmd.enabled = layers_[layerIndex].enabled;
    notifyCmd.presetIndex = layers_[layerIndex].presetIndex;
    notifyCmd.minKey = layers_[layerIndex].minKey;
    notifyCmd.maxKey = layers_[layerIndex].maxKey;
    notifyCmd.octaveOffset = layers_[layerIndex].octaveOffset;
    notifyCmd.volume01 = layers_[layerIndex].volume01;
    commandQueue_.push(notifyCmd);

    return true;
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return 0;
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    return static_cast<int>(cachedLayerPresetNames_[layerIndex].size());
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers || presetIndex < 0) return {};
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    const auto& names = cachedLayerPresetNames_[layerIndex];
    if (static_cast<size_t>(presetIndex) >= names.size()) return {};
    return names[static_cast<size_t>(presetIndex)];
}

void TmTimbresEngine::refreshPresetCache(int layerIndex, tsf* sf) {
    std::vector<std::string> names;
    if (sf != nullptr) {
        const int count = tsf_get_presetcount(sf);
        if (count > 0) {
            names.reserve(static_cast<size_t>(count));
            for (int i = 0; i < count; ++i) {
                const char* rawName = tsf_get_presetname(sf, i);
                if (rawName != nullptr && rawName[0] != '\0') {
                    names.emplace_back(rawName);
                } else {
                    names.emplace_back("Preset " + std::to_string(i + 1));
                }
            }
        }
    }
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    cachedLayerPresetNames_[layerIndex] = std::move(names);
}

void TmTimbresEngine::retireSoundFont(tsf* sf) {
    if (sf == nullptr) return;
    std::lock_guard<std::mutex> lock(retiredSfMutex_);
    retiredSoundFonts_.push_back(sf);
}

void TmTimbresEngine::drainRetiredSoundFonts() {
    std::vector<tsf*> toClose;
    {
        std::lock_guard<std::mutex> lock(retiredSfMutex_);
        toClose.swap(retiredSoundFonts_);
    }
    for (tsf* sf : toClose) {
        if (sf != nullptr) {
            tsf_close(sf);
        }
    }
}

void TmTimbresEngine::noteOn(int key, float velocity) {
    AudioCommand cmd;
    cmd.type = CommandType::NoteOn;
    cmd.key = clampMidiKey(key);
    cmd.velocity = std::clamp(sanitizeFinite(velocity, 0.8f), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::noteOff(int key) {
    AudioCommand cmd;
    cmd.type = CommandType::NoteOff;
    cmd.key = clampMidiKey(key);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() {
    AudioCommand cmd;
    cmd.type = CommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setSustain(bool down) {
    sustainDown_.store(down, std::memory_order_release);
    AudioCommand cmd;
    cmd.type = CommandType::SetSustain;
    cmd.sustainDown = down;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setPitchBend(int pitchWheel14Bit) {
    const int clamped = clampPitchBend(pitchWheel14Bit);
    const float norm = (static_cast<float>(clamped) - 8192.0f) / 8192.0f;
    pitchBendNorm_.store(std::clamp(norm, -1.0f, 1.0f), std::memory_order_release);

    AudioCommand cmd;
    cmd.type = CommandType::SetPitchBend;
    cmd.pitchBend14Bit = clamped;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMasterGain(float gain) {
    const float safeGain = std::clamp(sanitizeFinite(gain, 0.85f), 0.0f, 1.0f);
    masterGain_.store(safeGain, std::memory_order_release);

    AudioCommand cmd;
    cmd.type = CommandType::SetMasterGain;
    cmd.masterGain = safeGain;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setLayerConfig(
    int layerIndex,
    bool enabled,
    int presetIndex,
    int minKey,
    int maxKey,
    int octaveOffset,
    float volume01
) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return;

    const int safeMin = clampMidiKey(minKey);
    const int safeMax = std::clamp(clampMidiKey(maxKey), safeMin, 127);

    AudioCommand cmd;
    cmd.type = CommandType::SetLayerConfig;
    cmd.layerIndex = layerIndex;
    cmd.enabled = enabled;
    cmd.presetIndex = std::max(-1, presetIndex);
    cmd.minKey = safeMin;
    cmd.maxKey = safeMax;
    cmd.octaveOffset = clampOctave(octaveOffset);
    cmd.volume01 = std::clamp(sanitizeFinite(volume01, 0.8f), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setLayerToneFx(
    int layerIndex,
    float pan,
    float brightness01,
    float bass01,
    float mid01,
    float treble01,
    float reverb01
) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return;

    AudioCommand cmd;
    cmd.type = CommandType::SetLayerToneFx;
    cmd.layerIndex = layerIndex;
    cmd.pan = std::clamp(sanitizeFinite(pan, 0.0f), -1.0f, 1.0f);
    cmd.brightness01 = std::clamp(sanitizeFinite(brightness01, 0.5f), 0.0f, 1.0f);
    cmd.bass01 = std::clamp(sanitizeFinite(bass01, 0.5f), 0.0f, 1.0f);
    cmd.mid01 = std::clamp(sanitizeFinite(mid01, 0.5f), 0.0f, 1.0f);
    cmd.treble01 = std::clamp(sanitizeFinite(treble01, 0.5f), 0.0f, 1.0f);
    cmd.reverb01 = std::clamp(sanitizeFinite(reverb01, 0.2f), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::drainCommandsOnAudioThread() {
    AudioCommand cmd;
    while (commandQueue_.pop(cmd)) {
        applyCommandOnAudioThread(cmd);
    }
}

void TmTimbresEngine::applyCommandOnAudioThread(const AudioCommand& cmd) {
    switch (cmd.type) {
        case CommandType::NoteOn: {
            for (int i = 0; i < kMaxLayers; ++i) {
                LayerRuntime& layer = layers_[i];
                if (!layer.enabled || layer.soundFont == nullptr || layer.volume01 <= 0.0001f) {
                    continue;
                }
                const int note = std::clamp(cmd.key + (layer.octaveOffset * 12), 0, 127);
                if (note >= layer.minKey && note <= layer.maxKey) {
                    const int preset = std::max(0, layer.presetIndex);
                    tsf_note_on(layer.soundFont, preset, note, cmd.velocity * layer.volume01);
                }
            }
            break;
        }
        case CommandType::NoteOff: {
            for (int i = 0; i < kMaxLayers; ++i) {
                LayerRuntime& layer = layers_[i];
                if (layer.soundFont == nullptr) continue;
                const int note = std::clamp(cmd.key + (layer.octaveOffset * 12), 0, 127);
                if (sustainDown_.load(std::memory_order_acquire)) {
                    tsf_note_off(layer.soundFont, std::max(0, layer.presetIndex), note);
                } else {
                    tsf_note_off(layer.soundFont, std::max(0, layer.presetIndex), note);
                }
            }
            break;
        }
        case CommandType::AllNotesOff: {
            for (int i = 0; i < kMaxLayers; ++i) {
                if (layers_[i].soundFont != nullptr) {
                    tsf_note_off_all(layers_[i].soundFont);
                }
            }
            break;
        }
        case CommandType::SetSustain: {
            if (!cmd.sustainDown) {
                for (int i = 0; i < kMaxLayers; ++i) {
                    if (layers_[i].soundFont != nullptr) {
                        tsf_note_off_all(layers_[i].soundFont);
                    }
                }
            }
            break;
        }
        case CommandType::SetPitchBend: {
            const float semitones = pitchBendNorm_.load(std::memory_order_acquire) * 2.0f;
            for (int i = 0; i < kMaxLayers; ++i) {
                if (layers_[i].soundFont != nullptr) {
                    tsf_channel_set_pitchwheel(layers_[i].soundFont, 0, cmd.pitchBend14Bit);
                    (void)semitones;
                }
            }
            break;
        }
        case CommandType::SetMasterGain: {
            break;
        }
        case CommandType::SetLayerConfig: {
            const int idx = clampLayerIndex(cmd.layerIndex);
            LayerRuntime& layer = layers_[idx];
            const bool wasEnabled = layer.enabled;
            layer.enabled = cmd.enabled;
            layer.presetIndex = cmd.presetIndex;
            layer.minKey = cmd.minKey;
            layer.maxKey = cmd.maxKey;
            layer.octaveOffset = cmd.octaveOffset;
            layer.volume01 = cmd.volume01;
            if (wasEnabled && !layer.enabled && layer.soundFont != nullptr) {
                tsf_note_off_all(layer.soundFont);
            }
            break;
        }
        case CommandType::SetLayerToneFx: {
            const int idx = clampLayerIndex(cmd.layerIndex);
            LayerRuntime& layer = layers_[idx];
            layer.pan = cmd.pan;
            layer.brightness01 = cmd.brightness01;
            layer.bass01 = cmd.bass01;
            layer.mid01 = cmd.mid01;
            layer.treble01 = cmd.treble01;
            layer.reverb01 = cmd.reverb01;
            break;
        }
        case CommandType::LoadSoundFont: {
            break;
        }
    }
}

oboe::DataCallbackResult TmTimbresEngine::onAudioReady(
    oboe::AudioStream* audioStream,
    void* audioData,
    int32_t numFrames
) {
    (void)audioStream;
    if (audioData == nullptr || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    drainCommandsOnAudioThread();

    auto* out = static_cast<float*>(audioData);
    const size_t frames = static_cast<size_t>(numFrames);
    const size_t samples = frames * 2;
    std::fill_n(out, samples, 0.0f);

    if (mixScratchBuffer_.size() < samples) {
        mixScratchBuffer_.resize(samples, 0.0f);
    }

    const float masterGain = masterGain_.load(std::memory_order_acquire);

    for (int lIdx = 0; lIdx < kMaxLayers; ++lIdx) {
        LayerRuntime& layer = layers_[lIdx];
        if (!layer.enabled || layer.soundFont == nullptr || layer.volume01 <= 0.0001f) {
            continue;
        }

        std::fill_n(mixScratchBuffer_.data(), samples, 0.0f);
        tsf_render_float(layer.soundFont, mixScratchBuffer_.data(), static_cast<int>(numFrames), 0);

        const float angle = (layer.pan + 1.0f) * 0.25f * kPi;
        const float panL = std::cos(angle);
        const float panR = std::sin(angle);
        const float lpAlpha = std::clamp(0.08f + (layer.brightness01 * 0.85f), 0.05f, 0.99f);
        const float bassBoost = 0.7f + (layer.bass01 * 0.8f);
        const float trebleBoost = 0.7f + (layer.treble01 * 0.8f);
        const float revSend = layer.reverb01 * 0.25f;

        for (size_t f = 0; f < frames; ++f) {
            const size_t i = f * 2;
            const float inL = flushDenormal(mixScratchBuffer_[i]);
            const float inR = flushDenormal(mixScratchBuffer_[i + 1]);

            layer.lowStateL = flushDenormal(layer.lowStateL + lpAlpha * (inL - layer.lowStateL));
            layer.lowStateR = flushDenormal(layer.lowStateR + lpAlpha * (inR - layer.lowStateR));

            const float highL = inL - layer.lowStateL;
            const float highR = inR - layer.lowStateR;

            const float eqL = (layer.lowStateL * bassBoost) + (highL * trebleBoost);
            const float eqR = (layer.lowStateR * bassBoost) + (highR * trebleBoost);

            const size_t revReadIdx = (reverbIdx_ + 1) % kReverbDelaySize;
            const float wetL = reverbBufL_[revReadIdx];
            const float wetR = reverbBufR_[revReadIdx];

            reverbBufL_[reverbIdx_] = flushDenormal((eqL * revSend) + (wetR * 0.42f));
            reverbBufR_[reverbIdx_] = flushDenormal((eqR * revSend) + (wetL * 0.42f));
            reverbIdx_ = (reverbIdx_ + 1) % kReverbDelaySize;

            out[i] += ((eqL * panL) + (wetL * revSend)) * masterGain;
            out[i + 1] += ((eqR * panR) + (wetR * revSend)) * masterGain;
        }
    }

    for (size_t s = 0; s < samples; ++s) {
        out[s] = std::clamp(out[s], -1.0f, 1.0f);
    }

    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(
    oboe::AudioStream* audioStream,
    oboe::Result error
) {
    (void)audioStream;
    (void)error;
    streamNeedsRestart_.store(true, std::memory_order_release);
}
