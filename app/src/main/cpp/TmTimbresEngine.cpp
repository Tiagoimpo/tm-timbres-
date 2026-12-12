#define TSF_IMPLEMENTATION
#include "TmTimbresEngine.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace {
constexpr int kMaxMidiNotes = 128;
constexpr int kMaxLayersCount = TmTimbresEngine::kMaxLayers;
constexpr float kSmoothTransitionSeconds = 0.030f;
constexpr float kPi = 3.14159265358979323846f;

inline float sanitizeSample(float v) noexcept {
    return std::isfinite(v) ? v : 0.0f;
}
} // namespace

TmTimbresEngine::TmTimbresEngine() {
    sustainDown_.store(false, std::memory_order_release);
    masterGain_.store(1.0f, std::memory_order_release);
    mixScratchBuffer_.assign(kInitialScratchSamples, 0.0f);
    reverbBufL_.assign(static_cast<size_t>(kReverbDelayL), 0.0f);
    reverbBufR_.assign(static_cast<size_t>(kReverbDelayR), 0.0f);

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        pendingDeleteLayerSf_[ch] = nullptr;
        layers_[ch].enabled = false;
        layers_[ch].presetIndex = 0;
        layers_[ch].minKey = 0;
        layers_[ch].maxKey = 127;
        layers_[ch].octaveOffset = 0;
        layers_[ch].volume01 = 1.0f;
        layers_[ch].pan = 0.0f;
        layers_[ch].brightness01 = 0.55f;
        layers_[ch].bass01 = 0.45f;
        layers_[ch].mid01 = 0.45f;
        layers_[ch].treble01 = 0.55f;
        layers_[ch].reverb01 = 0.0f;
        layers_[ch].lowStateL = 0.0f;
        layers_[ch].lowStateR = 0.0f;
        layers_[ch].highStateL = 0.0f;
        layers_[ch].highStateR = 0.0f;
        layers_[ch].sf = nullptr;
        layerCrossfadeRemaining_[ch] = 0;
        layerCrossfadeTotal_[ch] = 0;

        for (int n = 0; n < kMaxMidiNotes; ++n) {
            activeLayerNotes_[ch][n] = false;
            sustainedLayerNotes_[ch][n] = false;
            lastLayerVelocity_[ch][n] = 0.0f;
        }
    }
}

void TmTimbresEngine::releaseAllSoundFonts() noexcept {
    flushPendingSoundFontsOnAudioThread();

    if (audioThreadSf_) {
        tsf_close(audioThreadSf_);
        audioThreadSf_ = nullptr;
    }

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        if (layers_[ch].sf) {
            tsf_close(layers_[ch].sf);
            layers_[ch].sf = nullptr;
        }
    }
}

TmTimbresEngine::~TmTimbresEngine() {
    stopAudio();
    releaseAllSoundFonts();
}

bool TmTimbresEngine::startAudio() {
    auto currentStream = stream_.load(std::memory_order_acquire);
    if (currentStream) {
        oboe::StreamState st = currentStream->getState();
        if (st == oboe::StreamState::Started || st == oboe::StreamState::Open) {
            return true;
        }
        stopAudio();
    }

    std::shared_ptr<oboe::AudioStream> newStream;
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Game)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    const int32_t devId = targetDeviceId_.load(std::memory_order_acquire);
    if (devId > 0) {
        builder.setDeviceId(devId);
    }

    oboe::Result result = builder.openStream(newStream);
    if (result != oboe::Result::OK || !newStream) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(newStream);
    }
    if (result != oboe::Result::OK || !newStream) {
        return false;
    }

    const int32_t burst = newStream->getFramesPerBurst();
    if (burst > 0) {
        const int32_t bursts = bufferBursts_.load(std::memory_order_acquire);
        const int32_t safeBursts = std::clamp(bursts, 2, 8);
        const int32_t desired = burst * safeBursts;
        newStream->setBufferSizeInFrames(std::min(desired, newStream->getBufferCapacityInFrames()));
    }

    const int32_t sr = newStream->getSampleRate() > 0 ? newStream->getSampleRate() : 48000;
    sampleRate_.store(sr, std::memory_order_release);

    if (audioThreadSf_) {
        tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sr, 0.0f);
    }
    for (int i = 0; i < kMaxLayers; ++i) {
        if (layers_[i].sf) {
            tsf_set_output(layers_[i].sf, TSF_STEREO_INTERLEAVED, sr, 0.0f);
        }
    }

    result = newStream->requestStart();
    if (result != oboe::Result::OK) {
        newStream->close();
        return false;
    }

    stream_.store(newStream, std::memory_order_release);
    return true;
}

void TmTimbresEngine::stopAudio() {
    auto s = stream_.exchange(nullptr, std::memory_order_acq_rel);
    if (s) {
        s->stop();
        s->close();
    }
}

bool TmTimbresEngine::setAudioOutputConfig(int32_t deviceId, int32_t bufferBursts) {
    targetDeviceId_.store(deviceId, std::memory_order_release);
    bufferBursts_.store(std::clamp(bufferBursts, 2, 8), std::memory_order_release);
    stopAudio();
    return startAudio();
}

float TmTimbresEngine::getEstimatedLatencyMs() const noexcept {
    const int32_t sr = sampleRate_.load(std::memory_order_acquire);
    auto s = stream_.load(std::memory_order_acquire);
    if (!s || sr <= 0) return 0.0f;
    const int32_t buf = s->getBufferSizeInFrames();
    return (static_cast<float>(buf) * 1000.0f) / static_cast<float>(sr);
}

bool TmTimbresEngine::loadSoundFontFromPath(const std::string& path) {
    if (path.empty()) return false;
    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) return false;

    const int sr = sampleRate_.load(std::memory_order_acquire) > 0
        ? sampleRate_.load(std::memory_order_acquire)
        : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    std::vector<std::string> names;
    const int count = tsf_get_presetcount(loaded);
    names.reserve(std::max(0, count));
    for (int i = 0; i < count; ++i) {
        const char* pName = tsf_get_presetname(loaded, i);
        names.emplace_back(pName ? pName : "");
    }

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SwapSoundFont;
    cmd.newSf = loaded;
    if (!commandQueue_.push(cmd)) {
        tsf_close(loaded);
        return false;
    }

    {
        std::lock_guard<std::mutex> lock(presetCacheMutex_);
        cachedPresetNames_ = std::move(names);
    }
    return true;
}

bool TmTimbresEngine::loadLayerSoundFontFromPath(int layerIndex, const std::string& path) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers || path.empty()) return false;

    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) return false;

    const int sr = sampleRate_.load(std::memory_order_acquire) > 0
        ? sampleRate_.load(std::memory_order_acquire)
        : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    std::vector<std::string> names;
    const int count = tsf_get_presetcount(loaded);
    names.reserve(std::max(0, count));
    for (int i = 0; i < count; ++i) {
        const char* pName = tsf_get_presetname(loaded, i);
        names.emplace_back(pName ? pName : "");
    }

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetLayerSoundFont;
    cmd.value = layerIndex;
    cmd.newSf = loaded;
    if (!commandQueue_.push(cmd)) {
        tsf_close(loaded);
        return false;
    }

    {
        std::lock_guard<std::mutex> lock(presetCacheMutex_);
        cachedLayerPresetNames_[layerIndex] = std::move(names);
    }
    return true;
}

int TmTimbresEngine::getPresetCount() const {
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    return static_cast<int>(cachedPresetNames_.size());
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return 0;
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    return static_cast<int>(cachedLayerPresetNames_[layerIndex].size());
}

std::string TmTimbresEngine::getPresetName(int index) const {
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    if (index < 0 || index >= static_cast<int>(cachedPresetNames_.size())) return "";
    return cachedPresetNames_[index];
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return "";
    std::lock_guard<std::mutex> lock(presetCacheMutex_);
    const auto& list = cachedLayerPresetNames_[layerIndex];
    if (presetIndex < 0 || presetIndex >= static_cast<int>(list.size())) return "";
    return list[presetIndex];
}

void TmTimbresEngine::noteOn(int key, float velocity) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::NoteOn;
    cmd.key = std::clamp(key, 0, 127);
    cmd.velocity = std::clamp(sanitizeSample(velocity), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::noteOff(int key) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::NoteOff;
    cmd.key = std::clamp(key, 0, 127);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMainPreset(int presetIndex) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetPreset;
    cmd.value = std::max(0, presetIndex);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setLayerConfig(const LayerParams& params) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetLayerConfig;
    cmd.layer = params;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setPitchBend(int pitchWheel14Bit) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetPitchBend;
    cmd.value = std::clamp(pitchWheel14Bit, 0, 16383);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setSustain(bool down) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetSustain;
    cmd.value = down ? 1 : 0;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMasterGain(float gain) noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetMasterGain;
    cmd.velocity = std::clamp(sanitizeSample(gain), 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() noexcept {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::triggerLayerSmoothTransitionOnAudioThread(int ch) noexcept {
    if (ch < 0 || ch >= kMaxLayersCount) return;
    const int sr = sampleRate_.load(std::memory_order_acquire) > 0
        ? sampleRate_.load(std::memory_order_acquire)
        : 48000;
    const int frames = std::max(64, static_cast<int>(std::round(sr * kSmoothTransitionSeconds)));
    layerCrossfadeTotal_[ch] = frames;
    layerCrossfadeRemaining_[ch] = frames;
}

void TmTimbresEngine::remapActiveNotesForOctaveChangeOnAudioThread(
    int ch,
    int oldOctaveOffset,
    const LayerConfig& newConfig
) noexcept {
    if (ch < 0 || ch >= kMaxLayersCount || !newConfig.sf) return;

    for (int k = 0; k < kMaxMidiNotes; ++k) {
        if (!activeLayerNotes_[ch][k] && !sustainedLayerNotes_[ch][k]) continue;

        const int oldTransposed = std::clamp(k + oldOctaveOffset * 12, 0, 127);
        tsf_note_off(newConfig.sf, newConfig.presetIndex, oldTransposed);
        activeLayerNotes_[ch][k] = false;
        sustainedLayerNotes_[ch][k] = false;

        if (newConfig.enabled && k >= newConfig.minKey && k <= newConfig.maxKey) {
            const int newTransposed = std::clamp(k + newConfig.octaveOffset * 12, 0, 127);
            const float vel = std::clamp(sanitizeSample(lastLayerVelocity_[ch][k]), 0.0f, 1.0f);
            if (vel > 0.001f) {
                tsf_note_on(newConfig.sf, newConfig.presetIndex, newTransposed, vel);
                activeLayerNotes_[ch][k] = true;
            }
        }
    }
}

void TmTimbresEngine::stopNotesOutsideRangeOnAudioThread(
    int ch,
    int minKey,
    int maxKey,
    int octaveOffset,
    bool enabled
) noexcept {
    if (ch < 0 || ch >= kMaxLayersCount || !layers_[ch].sf) return;

    for (int k = 0; k < kMaxMidiNotes; ++k) {
        if (!activeLayerNotes_[ch][k] && !sustainedLayerNotes_[ch][k]) continue;
        const bool outOfRange = !enabled || k < minKey || k > maxKey;
        if (outOfRange) {
            const int transposed = std::clamp(k + octaveOffset * 12, 0, 127);
            tsf_note_off(layers_[ch].sf, layers_[ch].presetIndex, transposed);
            activeLayerNotes_[ch][k] = false;
            sustainedLayerNotes_[ch][k] = false;
        }
    }
}

void TmTimbresEngine::applyLayerConfigOnAudioThread(const LayerParams& params) noexcept {
    const int ch = params.layerIndex;
    if (ch < 0 || ch >= kMaxLayersCount) return;

    LayerConfig& cfg = layers_[ch];
    const int oldOctave = cfg.octaveOffset;
    const int oldPreset = cfg.presetIndex;
    const bool wasEnabled = cfg.enabled;

    cfg.enabled = params.enabled;
    cfg.presetIndex = std::max(0, params.presetIndex);
    cfg.minKey = std::clamp(params.minKey, 0, 127);
    cfg.maxKey = std::clamp(params.maxKey, cfg.minKey, 127);
    cfg.octaveOffset = std::clamp(params.octaveOffset, -4, 4);
    cfg.volume01 = std::clamp(sanitizeSample(params.volume01), 0.0f, 1.0f);
    cfg.pan = std::clamp(sanitizeSample(params.pan), -1.0f, 1.0f);
    cfg.brightness01 = std::clamp(sanitizeSample(params.brightness01), 0.0f, 1.0f);
    cfg.bass01 = std::clamp(sanitizeSample(params.bass01), 0.0f, 1.0f);
    cfg.mid01 = std::clamp(sanitizeSample(params.mid01), 0.0f, 1.0f);
    cfg.treble01 = std::clamp(sanitizeSample(params.treble01), 0.0f, 1.0f);
    cfg.reverb01 = std::clamp(sanitizeSample(params.reverb01), 0.0f, 1.0f);

    if (cfg.sf) {
        const int presetCount = tsf_get_presetcount(cfg.sf);
        if (presetCount > 0) {
            cfg.presetIndex = std::clamp(cfg.presetIndex, 0, presetCount - 1);
        } else {
            cfg.presetIndex = 0;
        }
        tsf_set_volume(cfg.sf, cfg.volume01);

        if (oldPreset != cfg.presetIndex) {
            tsf_note_off_all(cfg.sf);
            for (int k = 0; k < kMaxMidiNotes; ++k) {
                activeLayerNotes_[ch][k] = false;
                sustainedLayerNotes_[ch][k] = false;
            }
            triggerLayerSmoothTransitionOnAudioThread(ch);
        } else if (!wasEnabled && cfg.enabled) {
            triggerLayerSmoothTransitionOnAudioThread(ch);
        }
    }

    if (oldOctave != cfg.octaveOffset) {
        remapActiveNotesForOctaveChangeOnAudioThread(ch, oldOctave, cfg);
    }
    stopNotesOutsideRangeOnAudioThread(ch, cfg.minKey, cfg.maxKey, cfg.octaveOffset, cfg.enabled);
}

void TmTimbresEngine::flushPendingSoundFontsOnAudioThread() noexcept {
    if (pendingDeleteSf_) {
        tsf_close(pendingDeleteSf_);
        pendingDeleteSf_ = nullptr;
    }
    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        if (pendingDeleteLayerSf_[ch]) {
            tsf_close(pendingDeleteLayerSf_[ch]);
            pendingDeleteLayerSf_[ch] = nullptr;
        }
    }
}

void TmTimbresEngine::processCommandsOnAudioThread() noexcept {
    AudioCommand cmd{};
    while (commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCommandType::NoteOn: {
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    const LayerConfig& cfg = layers_[ch];
                    if (!cfg.enabled || !cfg.sf) continue;
                    if (cmd.key < cfg.minKey || cmd.key > cfg.maxKey) continue;

                    const int transposed = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                    if (activeLayerNotes_[ch][cmd.key] || sustainedLayerNotes_[ch][cmd.key]) {
                        tsf_note_off(cfg.sf, cfg.presetIndex, transposed);
                        sustainedLayerNotes_[ch][cmd.key] = false;
                    }
                    const float vel = std::clamp(sanitizeSample(cmd.velocity), 0.0f, 1.0f);
                    lastLayerVelocity_[ch][cmd.key] = vel;
                    activeLayerNotes_[ch][cmd.key] = true;
                    tsf_note_on(cfg.sf, cfg.presetIndex, transposed, vel);
                }
                if (audioThreadSf_) {
                    tsf_note_on(audioThreadSf_, 0, cmd.key, sanitizeSample(cmd.velocity));
                }
                break;
            }
            case AudioCommandType::NoteOff: {
                const bool sustDown = sustainDown_.load(std::memory_order_acquire);
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    const LayerConfig& cfg = layers_[ch];
                    if (!cfg.sf) continue;
                    if (activeLayerNotes_[ch][cmd.key]) {
                        activeLayerNotes_[ch][cmd.key] = false;
                        if (sustDown) {
                            sustainedLayerNotes_[ch][cmd.key] = true;
                        } else {
                            const int transposed = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                            tsf_note_off(cfg.sf, cfg.presetIndex, transposed);
                        }
                    }
                }
                if (audioThreadSf_ && !sustDown) {
                    tsf_note_off(audioThreadSf_, 0, cmd.key);
                }
                break;
            }
            case AudioCommandType::SetPreset: {
                if (audioThreadSf_) {
                    const int pCount = tsf_get_presetcount(audioThreadSf_);
                    if (pCount > 0) {
                        tsf_note_off_all(audioThreadSf_);
                    }
                }
                break;
            }
            case AudioCommandType::SetLayerConfig: {
                applyLayerConfigOnAudioThread(cmd.layer);
                break;
            }
            case AudioCommandType::SetLayerSoundFont: {
                const int ch = cmd.value;
                if (ch >= 0 && ch < kMaxLayersCount) {
                    if (layers_[ch].sf) {
                        tsf_note_off_all(layers_[ch].sf);
                        if (pendingDeleteLayerSf_[ch]) {
                            tsf_close(pendingDeleteLayerSf_[ch]);
                        }
                        pendingDeleteLayerSf_[ch] = layers_[ch].sf;
                    }
                    layers_[ch].sf = cmd.newSf;
                    for (int k = 0; k < kMaxMidiNotes; ++k) {
                        activeLayerNotes_[ch][k] = false;
                        sustainedLayerNotes_[ch][k] = false;
                    }
                    if (layers_[ch].sf) {
                        const int sr = sampleRate_.load(std::memory_order_acquire) > 0
                            ? sampleRate_.load(std::memory_order_acquire)
                            : 48000;
                        tsf_set_output(layers_[ch].sf, TSF_STEREO_INTERLEAVED, sr, 0.0f);
                        tsf_set_volume(layers_[ch].sf, layers_[ch].volume01);
                        const int pCount = tsf_get_presetcount(layers_[ch].sf);
                        if (pCount > 0) {
                            layers_[ch].presetIndex = std::clamp(layers_[ch].presetIndex, 0, pCount - 1);
                        } else {
                            layers_[ch].presetIndex = 0;
                        }
                        triggerLayerSmoothTransitionOnAudioThread(ch);
                    }
                } else if (cmd.newSf) {
                    tsf_close(cmd.newSf);
                }
                break;
            }
            case AudioCommandType::SetPitchBend: {
                const float norm = (static_cast<float>(cmd.value) - 8192.0f) / 8192.0f;
                const int semitones = static_cast<int>(std::round(norm * 2.0f));
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    if (layers_[ch].sf) {
                        tsf_channel_set_pitchwheel(layers_[ch].sf, ch, static_cast<int>(cmd.value));
                        tsf_channel_set_pitchrange(layers_[ch].sf, ch, static_cast<float>(std::max(1, std::abs(semitones) * 2)));
                    }
                }
                if (audioThreadSf_) {
                    tsf_channel_set_pitchwheel(audioThreadSf_, 0, static_cast<int>(cmd.value));
                }
                break;
            }
            case AudioCommandType::SetSustain: {
                const bool down = (cmd.value != 0);
                sustainDown_.store(down, std::memory_order_release);
                if (!down) {
                    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                        const LayerConfig& cfg = layers_[ch];
                        bool releasedAny = false;
                        for (int k = 0; k < kMaxMidiNotes; ++k) {
                            if (sustainedLayerNotes_[ch][k]) {
                                sustainedLayerNotes_[ch][k] = false;
                                releasedAny = true;
                                if (cfg.sf) {
                                    const int transposed = std::clamp(k + cfg.octaveOffset * 12, 0, 127);
                                    tsf_note_off(cfg.sf, cfg.presetIndex, transposed);
                                }
                            }
                        }
                        if (releasedAny) {
                            triggerLayerSmoothTransitionOnAudioThread(ch);
                        }
                    }
                    if (audioThreadSf_) {
                        tsf_note_off_all(audioThreadSf_);
                    }
                }
                break;
            }
            case AudioCommandType::SetMasterGain: {
                masterGain_.store(std::clamp(sanitizeSample(cmd.velocity), 0.0f, 1.0f), std::memory_order_release);
                break;
            }
            case AudioCommandType::AllNotesOff: {
                sustainDown_.store(false, std::memory_order_release);
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    if (layers_[ch].sf) {
                        tsf_note_off_all(layers_[ch].sf);
                    }
                    for (int k = 0; k < kMaxMidiNotes; ++k) {
                        activeLayerNotes_[ch][k] = false;
                        sustainedLayerNotes_[ch][k] = false;
                    }
                }
                if (audioThreadSf_) {
                    tsf_note_off_all(audioThreadSf_);
                }
                break;
            }
            case AudioCommandType::SwapSoundFont: {
                if (audioThreadSf_) {
                    tsf_note_off_all(audioThreadSf_);
                    if (pendingDeleteSf_) {
                        tsf_close(pendingDeleteSf_);
                    }
                    pendingDeleteSf_ = audioThreadSf_;
                }
                audioThreadSf_ = cmd.newSf;
                if (audioThreadSf_) {
                    const int sr = sampleRate_.load(std::memory_order_acquire) > 0
                        ? sampleRate_.load(std::memory_order_acquire)
                        : 48000;
                    tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sr, 0.0f);
                }
                break;
            }
        }
    }
}

oboe::DataCallbackResult TmTimbresEngine::onAudioReady(
    oboe::AudioStream* /*audioStream*/,
    void* audioData,
    int32_t numFrames
) {
    processCommandsOnAudioThread();
    flushPendingSoundFontsOnAudioThread();

    float* out = static_cast<float*>(audioData);
    if (!out || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    const size_t totalSamples = static_cast<size_t>(numFrames) * 2;
    if (totalSamples > mixScratchBuffer_.size()) {
        std::memset(out, 0, totalSamples * sizeof(float));
        return oboe::DataCallbackResult::Continue;
    }

    std::memset(out, 0, totalSamples * sizeof(float));

    const int32_t srInt = sampleRate_.load(std::memory_order_acquire) > 0
        ? sampleRate_.load(std::memory_order_acquire)
        : 48000;
    if (srInt != cachedFilterSr_) {
        cachedFilterSr_ = srInt;
        const float srFloat = static_cast<float>(srInt);
        cachedLowAlpha_ = std::clamp(1.0f - std::exp(-2.0f * kPi * 220.0f / srFloat), 0.001f, 0.5f);
        cachedHighAlpha_ = std::clamp(1.0f - std::exp(-2.0f * kPi * 3600.0f / srFloat), 0.01f, 0.95f);
    }

    const float lowAlpha = cachedLowAlpha_;
    const float highAlpha = cachedHighAlpha_;

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        LayerConfig& cfg = layers_[ch];
        if (!cfg.enabled || !cfg.sf || cfg.volume01 <= 0.0001f) continue;

        std::memset(mixScratchBuffer_.data(), 0, totalSamples * sizeof(float));
        tsf_render_float(cfg.sf, mixScratchBuffer_.data(), numFrames, 0);

        const float panAngle = (cfg.pan + 1.0f) * 0.25f * kPi;
        const float panGainL = std::cos(panAngle);
        const float panGainR = std::sin(panAngle);

        const float bassGain = 0.50f + cfg.bass01 * 1.10f;
        const float midGain = 0.65f + cfg.mid01 * 0.75f;
        const float brightCombined = std::clamp((cfg.treble01 * 0.65f) + (cfg.brightness01 * 0.55f), 0.0f, 1.3f);
        const float highGain = 0.55f + brightCombined * 1.10f;
        const float revSend = cfg.reverb01 * 0.36f;
        const bool useReverb = revSend > 0.001f;

        int rem = layerCrossfadeRemaining_[ch];
        const int total = layerCrossfadeTotal_[ch];

        for (int f = 0; f < numFrames; ++f) {
            float env = 1.0f;
            if (rem > 0 && total > 0) {
                const float progress = 1.0f - (static_cast<float>(rem) / static_cast<float>(total));
                env = std::clamp(progress, 0.0f, 1.0f);
                --rem;
            }

            const size_t idx = static_cast<size_t>(f) * 2;
            const float inL = sanitizeSample(mixScratchBuffer_[idx]) * env;
            const float inR = sanitizeSample(mixScratchBuffer_[idx + 1]) * env;

            cfg.lowStateL += lowAlpha * (inL - cfg.lowStateL);
            cfg.lowStateR += lowAlpha * (inR - cfg.lowStateR);

            const float highTmpL = inL - cfg.lowStateL;
            const float highTmpR = inR - cfg.lowStateR;
            cfg.highStateL += highAlpha * (highTmpL - cfg.highStateL);
            cfg.highStateR += highAlpha * (highTmpR - cfg.highStateR);

            const float lowBandL = cfg.lowStateL;
            const float lowBandR = cfg.lowStateR;
            const float midBandL = cfg.highStateL;
            const float midBandR = cfg.highStateR;
            const float highBandL = highTmpL - cfg.highStateL;
            const float highBandR = highTmpR - cfg.highStateR;

            const float procL = (lowBandL * bassGain) + (midBandL * midGain) + (highBandL * highGain);
            const float procR = (lowBandR * bassGain) + (midBandR * midGain) + (highBandR * highGain);

            const float chL = procL * panGainL;
            const float chR = procR * panGainR;

            out[idx] += chL;
            out[idx + 1] += chR;

            if (useReverb) {
                const float delayedL = reverbBufL_[static_cast<size_t>(reverbIdxL_)];
                const float delayedR = reverbBufR_[static_cast<size_t>(reverbIdxR_)];

                reverbBufL_[static_cast<size_t>(reverbIdxL_)] = (chL * 0.55f) + (delayedR * 0.42f);
                reverbBufR_[static_cast<size_t>(reverbIdxR_)] = (chR * 0.55f) + (delayedL * 0.42f);

                reverbIdxL_ = (reverbIdxL_ + 1) % kReverbDelayL;
                reverbIdxR_ = (reverbIdxR_ + 1) % kReverbDelayR;

                out[idx] += delayedL * revSend;
                out[idx + 1] += delayedR * revSend;
            }
        }
        cfg.lowStateL = sanitizeSample(cfg.lowStateL);
        cfg.lowStateR = sanitizeSample(cfg.lowStateR);
        cfg.highStateL = sanitizeSample(cfg.highStateL);
        cfg.highStateR = sanitizeSample(cfg.highStateR);
        layerCrossfadeRemaining_[ch] = rem;
    }

    if (audioThreadSf_) {
        std::memset(mixScratchBuffer_.data(), 0, totalSamples * sizeof(float));
        tsf_render_float(audioThreadSf_, mixScratchBuffer_.data(), numFrames, 0);
        for (size_t i = 0; i < totalSamples; ++i) {
            out[i] += sanitizeSample(mixScratchBuffer_[i]);
        }
    }

    const float gain = sanitizeSample(masterGain_.load(std::memory_order_acquire));
    for (size_t i = 0; i < totalSamples; ++i) {
        const float clean = sanitizeSample(out[i] * gain);
        out[i] = std::clamp(clean, -1.0f, 1.0f);
    }

    for (size_t i = 0; i < static_cast<size_t>(kReverbDelayL); ++i) {
        reverbBufL_[i] = sanitizeSample(reverbBufL_[i]);
    }
    for (size_t i = 0; i < static_cast<size_t>(kReverbDelayR); ++i) {
        reverbBufR_[i] = sanitizeSample(reverbBufR_[i]);
    }

    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result error) {
    if (error == oboe::Result::ErrorDisconnected) {
        stream_.store(nullptr, std::memory_order_release);
    }
}
