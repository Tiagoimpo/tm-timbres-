#define TSF_IMPLEMENTATION
#include "TmTimbresEngine.h"

#include <algorithm>
#include <cmath>
#include <cstdio>

namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kHalfPi = 1.57079632679489661923f;
} // namespace

TmTimbresEngine::TmTimbresEngine() {
    mixScratchBuffer_.reserve(2048);
}

TmTimbresEngine::~TmTimbresEngine() {
    stopAudio();
    for (auto& layer : layers_) {
        if (layer.soundFont != nullptr) {
            tsf_close(layer.soundFont);
            layer.soundFont = nullptr;
        }
    }
    drainRetiredSoundFonts();
}

float TmTimbresEngine::sanitizeFinite(float value, float fallback) {
    if (!std::isfinite(value)) {
        return fallback;
    }
    return value;
}

float TmTimbresEngine::flushDenormal(float value) {
    const float clean = sanitizeFinite(value, 0.0f);
    return (std::fabs(clean) < 1.0e-12f) ? 0.0f : clean;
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

void TmTimbresEngine::retireSoundFont(tsf* sf) {
    if (sf == nullptr) {
        return;
    }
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

void TmTimbresEngine::refreshPresetCache(int layerIndex, tsf* sf) {
    const int safeIdx = clampLayerIndex(layerIndex);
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
                    names.push_back("Timbre " + std::to_string(i + 1));
                }
            }
        }
    }
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    cachedLayerPresetNames_[static_cast<size_t>(safeIdx)] = std::move(names);
}

bool TmTimbresEngine::startAudio() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (audioStream_ != nullptr) {
        return true;
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output);
    builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
    builder.setSharingMode(oboe::SharingMode::Exclusive);
    builder.setFormat(oboe::AudioFormat::Float);
    builder.setChannelCount(oboe::ChannelCount::Stereo);
    builder.setCallback(this);

    const int devId = targetDeviceId_.load(std::memory_order_acquire);
    if (devId > 0) {
        builder.setDeviceId(devId);
    }

    std::shared_ptr<oboe::AudioStream> openedStream;
    oboe::Result result = builder.openStream(openedStream);
    if (result != oboe::Result::OK || openedStream == nullptr) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(openedStream);
        if (result != oboe::Result::OK || openedStream == nullptr) {
            return false;
        }
    }

    const int sr = openedStream->getSampleRate();
    if (sr > 0) {
        sampleRate_.store(sr, std::memory_order_release);
    }

    const int framesPerBurst = openedStream->getFramesPerBurst();
    const int bursts = clampBursts(bufferBursts_.load(std::memory_order_acquire));
    if (framesPerBurst > 0) {
        openedStream->setBufferSizeInFrames(framesPerBurst * bursts);
    }

    result = openedStream->requestStart();
    if (result != oboe::Result::OK) {
        openedStream->close();
        return false;
    }

    audioStream_ = std::move(openedStream);
    streamNeedsRestart_.store(false, std::memory_order_release);

    double latency = 0.0;
    if (audioStream_->calculateLatencyMillis(&latency) == oboe::Result::OK && std::isfinite(latency)) {
        estimatedLatencyMs_.store(std::max(0.0f, static_cast<float>(latency)), std::memory_order_release);
    }
    return true;
}

void TmTimbresEngine::stopAudio() {
    std::shared_ptr<oboe::AudioStream> streamToClose;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        streamToClose = std::move(audioStream_);
        audioStream_.reset();
    }
    if (streamToClose != nullptr) {
        streamToClose->requestStop();
        streamToClose->close();
    }
    estimatedLatencyMs_.store(0.0f, std::memory_order_release);
    drainRetiredSoundFonts();
}

bool TmTimbresEngine::setAudioOutputConfig(int deviceId, int bursts) {
    targetDeviceId_.store(std::max(0, deviceId), std::memory_order_release);
    bufferBursts_.store(clampBursts(bursts), std::memory_order_release);
    stopAudio();
    return startAudio();
}

float TmTimbresEngine::getEstimatedLatencyMs() {
    std::shared_ptr<oboe::AudioStream> streamCopy;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        streamCopy = audioStream_;
    }
    if (streamCopy != nullptr) {
        double latency = 0.0;
        if (streamCopy->calculateLatencyMillis(&latency) == oboe::Result::OK && std::isfinite(latency)) {
            const float safeLatency = std::max(0.0f, static_cast<float>(latency));
            estimatedLatencyMs_.store(safeLatency, std::memory_order_release);
            return safeLatency;
        }
    }
    return sanitizeFinite(estimatedLatencyMs_.load(std::memory_order_acquire), 0.0f);
}

bool TmTimbresEngine::loadLayerSoundFont(int layerIndex, const std::string& path) {
    const int safeIdx = clampLayerIndex(layerIndex);
    if (path.empty()) {
        return false;
    }

    tsf* loaded = tsf_load_filename(path.c_str());
    if (loaded == nullptr) {
        return false;
    }

    const int sr = std::max(8000, sampleRate_.load(std::memory_order_acquire));
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);
    refreshPresetCache(safeIdx, loaded);

    tsf* previous = nullptr;
    {
        std::lock_guard<std::mutex> lock(presetCacheMutex_);
        auto& layer = layers_[static_cast<size_t>(safeIdx)];
        previous = layer.soundFont;
        layer.soundFont = loaded;
        layer.sfPath = path;
    }

    if (previous != nullptr && previous != loaded) {
        retireSoundFont(previous);
    }

    AudioCommand cmd{};
    cmd.type = CommandType::LoadSoundFont;
    cmd.layerIndex = safeIdx;
    std::snprintf(cmd.sfPath, sizeof(cmd.sfPath), "%s", path.c_str());
    commandQueue_.push(cmd);

    return true;
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) {
    const int safeIdx = clampLayerIndex(layerIndex);
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    return static_cast<int>(cachedLayerPresetNames_[static_cast<size_t>(safeIdx)].size());
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) {
    const int safeIdx = clampLayerIndex(layerIndex);
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    const auto& list = cachedLayerPresetNames_[static_cast<size_t>(safeIdx)];
    if (presetIndex < 0 || presetIndex >= static_cast<int>(list.size())) {
        return "";
    }
    return list[static_cast<size_t>(presetIndex)];
}

void TmTimbresEngine::noteOn(int key, float velocity) {
    AudioCommand cmd{};
    cmd.type = CommandType::NoteOn;
    cmd.key = clampMidiKey(key);
    cmd.velocity = std::clamp(sanitizeFinite(velocity, 0.8f), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::noteOff(int key) {
    AudioCommand cmd{};
    cmd.type = CommandType::NoteOff;
    cmd.key = clampMidiKey(key);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() {
    sustainDown_.store(false, std::memory_order_release);
    AudioCommand cmd{};
    cmd.type = CommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setSustain(bool down) {
    sustainDown_.store(down, std::memory_order_release);
    AudioCommand cmd{};
    cmd.type = CommandType::SetSustain;
    cmd.sustainDown = down;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setPitchBend(int pitchWheel14Bit) {
    const int clamped = clampPitchBend(pitchWheel14Bit);
    const float norm = (static_cast<float>(clamped) - 8192.0f) / 8192.0f;
    pitchBendNorm_.store(std::clamp(norm, -1.0f, 1.0f), std::memory_order_release);

    AudioCommand cmd{};
    cmd.type = CommandType::SetPitchBend;
    cmd.pitchBend14Bit = clamped;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMasterGain(float gain) {
    const float safeGain = std::clamp(sanitizeFinite(gain, 0.85f), 0.0f, 1.0f);
    masterGain_.store(safeGain, std::memory_order_release);

    AudioCommand cmd{};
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
    AudioCommand cmd{};
    cmd.type = CommandType::SetLayerConfig;
    cmd.layerIndex = clampLayerIndex(layerIndex);
    cmd.enabled = enabled;
    cmd.presetIndex = std::max(0, presetIndex);
    cmd.minKey = clampMidiKey(minKey);
    cmd.maxKey = clampMidiKey(maxKey);
    if (cmd.minKey > cmd.maxKey) {
        std::swap(cmd.minKey, cmd.maxKey);
    }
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
    AudioCommand cmd{};
    cmd.type = CommandType::SetLayerToneFx;
    cmd.layerIndex = clampLayerIndex(layerIndex);
    cmd.pan = std::clamp(sanitizeFinite(pan, 0.0f), -1.0f, 1.0f);
    cmd.brightness01 = std::clamp(sanitizeFinite(brightness01, 0.5f), 0.0f, 1.0f);
    cmd.bass01 = std::clamp(sanitizeFinite(bass01, 0.5f), 0.0f, 1.0f);
    cmd.mid01 = std::clamp(sanitizeFinite(mid01, 0.5f), 0.0f, 1.0f);
    cmd.treble01 = std::clamp(sanitizeFinite(treble01, 0.5f), 0.0f, 1.0f);
    cmd.reverb01 = std::clamp(sanitizeFinite(reverb01, 0.2f), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::drainCommandsOnAudioThread() {
    AudioCommand cmd{};
    while (commandQueue_.pop(cmd)) {
        applyCommandOnAudioThread(cmd);
    }
}

void TmTimbresEngine::applyCommandOnAudioThread(const AudioCommand& cmd) {
    const int idx = clampLayerIndex(cmd.layerIndex);
    auto& layer = layers_[static_cast<size_t>(idx)];

    switch (cmd.type) {
        case CommandType::NoteOn: {
            const float vel = std::clamp(sanitizeFinite(cmd.velocity, 0.8f), 0.0f, 1.0f);
            for (auto& l : layers_) {
                if (!l.enabled || l.soundFont == nullptr) continue;
                if (cmd.key < l.minKey || cmd.key > l.maxKey) continue;
                const int shiftedKey = clampMidiKey(cmd.key + (l.octaveOffset * 12));
                const int presetCount = std::max(1, tsf_get_presetcount(l.soundFont));
                const int pIdx = std::clamp(l.presetIndex, 0, presetCount - 1);
                tsf_note_on(l.soundFont, pIdx, shiftedKey, vel * l.volume01);
            }
            break;
        }
        case CommandType::NoteOff: {
            for (auto& l : layers_) {
                if (l.soundFont == nullptr) continue;
                const int shiftedKey = clampMidiKey(cmd.key + (l.octaveOffset * 12));
                tsf_note_off(l.soundFont, shiftedKey);
            }
            break;
        }
        case CommandType::AllNotesOff: {
            for (auto& l : layers_) {
                if (l.soundFont != nullptr) {
                    tsf_note_off_all(l.soundFont);
                }
                l.lowStateL = 0.0f;
                l.lowStateR = 0.0f;
            }
            reverbBufL_.fill(0.0f);
            reverbBufR_.fill(0.0f);
            break;
        }
        case CommandType::SetSustain: {
            if (!cmd.sustainDown) {
                for (auto& l : layers_) {
                    if (l.soundFont != nullptr) {
                        tsf_note_off_all(l.soundFont);
                    }
                }
            }
            break;
        }
        case CommandType::SetPitchBend: {
            const int clamped = clampPitchBend(cmd.pitchBend14Bit);
            for (auto& l : layers_) {
                if (l.soundFont != nullptr) {
                    tsf_set_pitchwheel(l.soundFont, clamped);
                }
            }
            break;
        }
        case CommandType::SetMasterGain: {
            masterGain_.store(std::clamp(sanitizeFinite(cmd.masterGain, 0.85f), 0.0f, 1.0f), std::memory_order_release);
            break;
        }
        case CommandType::SetLayerConfig: {
            layer.enabled = cmd.enabled;
            layer.presetIndex = std::max(0, cmd.presetIndex);
            layer.minKey = clampMidiKey(cmd.minKey);
            layer.maxKey = clampMidiKey(cmd.maxKey);
            if (layer.minKey > layer.maxKey) {
                std::swap(layer.minKey, layer.maxKey);
            }
            layer.octaveOffset = clampOctave(cmd.octaveOffset);
            layer.volume01 = std::clamp(sanitizeFinite(cmd.volume01, 0.8f), 0.0f, 1.0f);
            if (!layer.enabled && layer.soundFont != nullptr) {
                tsf_note_off_all(layer.soundFont);
            }
            break;
        }
        case CommandType::SetLayerToneFx: {
            layer.pan = std::clamp(sanitizeFinite(cmd.pan, 0.0f), -1.0f, 1.0f);
            layer.brightness01 = std::clamp(sanitizeFinite(cmd.brightness01, 0.5f), 0.0f, 1.0f);
            layer.bass01 = std::clamp(sanitizeFinite(cmd.bass01, 0.5f), 0.0f, 1.0f);
            layer.mid01 = std::clamp(sanitizeFinite(cmd.mid01, 0.5f), 0.0f, 1.0f);
            layer.treble01 = std::clamp(sanitizeFinite(cmd.treble01, 0.5f), 0.0f, 1.0f);
            layer.reverb01 = std::clamp(sanitizeFinite(cmd.reverb01, 0.2f), 0.0f, 1.0f);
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
    auto* out = static_cast<float*>(audioData);
    if (out == nullptr || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    if (audioStream != nullptr) {
        const int sr = audioStream->getSampleRate();
        if (sr > 0) {
            sampleRate_.store(sr, std::memory_order_release);
        }
    }

    drainCommandsOnAudioThread();

    const size_t totalSamples = static_cast<size_t>(numFrames) * 2;
    if (mixScratchBuffer_.size() < totalSamples) {
        mixScratchBuffer_.resize(totalSamples, 0.0f);
    }

    const float srFloat = static_cast<float>(std::max(8000, sampleRate_.load(std::memory_order_acquire)));
    const float gain = std::clamp(sanitizeFinite(masterGain_.load(std::memory_order_acquire), 0.85f), 0.0f, 1.0f);

    std::fill_n(out, totalSamples, 0.0f);

    for (auto& layer : layers_) {
        if (!layer.enabled || layer.soundFont == nullptr || layer.volume01 <= 0.0001f) {
            continue;
        }

        std::fill_n(mixScratchBuffer_.data(), totalSamples, 0.0f);
        tsf_render_float(layer.soundFont, mixScratchBuffer_.data(), numFrames, 0);

        const float angle = ((layer.pan + 1.0f) * 0.5f) * kHalfPi;
        const float panL = std::cos(angle);
        const float panR = std::sin(angle);

        const float cutoffHz = 300.0f + (layer.brightness01 * 12000.0f);
        const float alpha = std::clamp(1.0f - std::exp(-2.0f * kPi * cutoffHz / srFloat), 0.001f, 0.999f);
        const float trebleBoost = 0.6f + (layer.treble01 * 0.8f);
        const float midBoost = 0.7f + (layer.mid01 * 0.6f);
        const float bassBoost = 0.7f + (layer.bass01 * 0.6f);
        const float reverbSend = std::clamp(layer.reverb01, 0.0f, 1.0f) * 0.35f;

        for (int i = 0; i < numFrames; ++i) {
            const size_t base = static_cast<size_t>(i) * 2;
            const float rawL = sanitizeFinite(mixScratchBuffer_[base], 0.0f);
            const float rawR = sanitizeFinite(mixScratchBuffer_[base + 1], 0.0f);

            layer.lowStateL = flushDenormal(layer.lowStateL + alpha * (rawL - layer.lowStateL));
            layer.lowStateR = flushDenormal(layer.lowStateR + alpha * (rawR - layer.lowStateR));

            const float highL = rawL - layer.lowStateL;
            const float highR = rawR - layer.lowStateR;

            const float shapedL = (layer.lowStateL * bassBoost * midBoost) + (highL * trebleBoost);
            const float shapedR = (layer.lowStateR * bassBoost * midBoost) + (highR * trebleBoost);

            const float delayedL = flushDenormal(reverbBufL_[reverbIdx_]);
            const float delayedR = flushDenormal(reverbBufR_[reverbIdx_]);

            reverbBufL_[reverbIdx_] = flushDenormal(shapedL + (delayedL * 0.45f));
            reverbBufR_[reverbIdx_] = flushDenormal(shapedR + (delayedR * 0.45f));
            reverbIdx_ = (reverbIdx_ + 1) % kReverbDelaySize;

            const float finalL = (shapedL + (delayedL * reverbSend)) * panL * gain;
            const float finalR = (shapedR + (delayedR * reverbSend)) * panR * gain;

            out[base] = std::clamp(sanitizeFinite(out[base] + finalL, 0.0f), -1.0f, 1.0f);
            out[base + 1] = std::clamp(sanitizeFinite(out[base + 1] + finalR, 0.0f), -1.0f, 1.0f);
        }
    }

    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) {
    (void)audioStream;
    (void)error;
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        audioStream_.reset();
    }
    streamNeedsRestart_.store(true, std::memory_order_release);
    estimatedLatencyMs_.store(0.0f, std::memory_order_release);
}
