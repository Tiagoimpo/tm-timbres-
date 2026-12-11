#define TSF_IMPLEMENTATION
#include "TmTimbresEngine.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace {
constexpr int kMaxMidiNotes = 128;
constexpr int kMaxLayersCount = TmTimbresEngine::kMaxLayers;
constexpr float kSmoothTransitionSeconds = 0.040f; // 40 ms de transição suave
} // namespace

TmTimbresEngine::TmTimbresEngine() {
    sustainDown_ = false;
    mixScratchBuffer_.reserve(4096);

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        layers_[ch].enabled = false;
        layers_[ch].presetIndex = 0;
        layers_[ch].minKey = 0;
        layers_[ch].maxKey = 127;
        layers_[ch].octaveOffset = 0;
        layers_[ch].volume01 = 1.0f;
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

TmTimbresEngine::~TmTimbresEngine() {
    stopAudio();

    if (audioThreadSf_) {
        tsf_close(audioThreadSf_);
        audioThreadSf_ = nullptr;
    }
    if (pendingDeleteSf_) {
        tsf_close(pendingDeleteSf_);
        pendingDeleteSf_ = nullptr;
    }

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        if (layers_[ch].sf) {
            tsf_close(layers_[ch].sf);
            layers_[ch].sf = nullptr;
        }
    }
    for (tsf* sf : pendingDeleteLayerSfs_) {
        if (sf) {
            tsf_close(sf);
        }
    }
    pendingDeleteLayerSfs_.clear();
}

bool TmTimbresEngine::startAudio() {
    if (stream_) {
        oboe::StreamState st = stream_->getState();
        if (st == oboe::StreamState::Started || st == oboe::StreamState::Open) {
            return true;
        }
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Game)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    if (targetDeviceId_ > 0) {
        builder.setDeviceId(targetDeviceId_);
    }

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK || !stream_) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(stream_);
    }
    if (result != oboe::Result::OK || !stream_) {
        stream_.reset();
        return false;
    }

    const int32_t burst = stream_->getFramesPerBurst();
    if (burst > 0) {
        const int32_t desired = burst * std::clamp(bufferBursts_, 1, 8);
        stream_->setBufferSizeInFrames(std::min(desired, stream_->getBufferCapacityInFrames()));
    }

    sampleRate_ = stream_->getSampleRate() > 0 ? stream_->getSampleRate() : 48000;
    if (audioThreadSf_) {
        tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
    }
    for (int i = 0; i < kMaxLayers; ++i) {
        if (layers_[i].sf) {
            tsf_set_output(layers_[i].sf, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
        }
    }

    result = stream_->requestStart();
    if (result != oboe::Result::OK) {
        stream_->close();
        stream_.reset();
        return false;
    }
    return true;
}

void TmTimbresEngine::stopAudio() {
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

bool TmTimbresEngine::setAudioOutputConfig(int32_t deviceId, int32_t bufferBursts) {
    targetDeviceId_ = deviceId;
    bufferBursts_ = std::clamp(bufferBursts, 1, 8);
    stopAudio();
    return startAudio();
}

float TmTimbresEngine::getEstimatedLatencyMs() const {
    if (!stream_ || sampleRate_ <= 0) return 0.0f;
    const int32_t buf = stream_->getBufferSizeInFrames();
    return (static_cast<float>(buf) * 1000.0f) / static_cast<float>(sampleRate_);
}

bool TmTimbresEngine::loadSoundFontFromPath(const std::string& path) {
    if (path.empty()) return false;
    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) return false;

    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    std::vector<std::string> names;
    const int count = tsf_get_presetcount(loaded);
    names.reserve(std::max(0, count));
    for (int i = 0; i < count; ++i) {
        const char* pName = tsf_get_presetname(loaded, i);
        names.emplace_back(pName ? pName : "");
    }
    cachedPresetNames_ = std::move(names);

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SwapSoundFont;
    cmd.newSf = loaded;
    if (!commandQueue_.push(cmd)) {
        tsf_close(loaded);
        return false;
    }
    return true;
}

bool TmTimbresEngine::loadLayerSoundFontFromPath(int layerIndex, const std::string& path) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers || path.empty()) return false;

    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) return false;

    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    std::vector<std::string> names;
    const int count = tsf_get_presetcount(loaded);
    names.reserve(std::max(0, count));
    for (int i = 0; i < count; ++i) {
        const char* pName = tsf_get_presetname(loaded, i);
        names.emplace_back(pName ? pName : "");
    }
    cachedLayerPresetNames_[layerIndex] = std::move(names);

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetLayerSoundFont;
    cmd.value = layerIndex;
    cmd.newSf = loaded;
    if (!commandQueue_.push(cmd)) {
        tsf_close(loaded);
        return false;
    }
    return true;
}

int TmTimbresEngine::getPresetCount() const {
    return static_cast<int>(cachedPresetNames_.size());
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return 0;
    return static_cast<int>(cachedLayerPresetNames_[layerIndex].size());
}

std::string TmTimbresEngine::getPresetName(int index) const {
    if (index < 0 || index >= static_cast<int>(cachedPresetNames_.size())) return "";
    return cachedPresetNames_[index];
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) return "";
    const auto& list = cachedLayerPresetNames_[layerIndex];
    if (presetIndex < 0 || presetIndex >= static_cast<int>(list.size())) return "";
    return list[presetIndex];
}

void TmTimbresEngine::noteOn(int key, float velocity) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::NoteOn;
    cmd.key = std::clamp(key, 0, 127);
    cmd.velocity = std::clamp(velocity, 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::noteOff(int key) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::NoteOff;
    cmd.key = std::clamp(key, 0, 127);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMainPreset(int presetIndex) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetPreset;
    cmd.value = std::max(0, presetIndex);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setLayerConfig(const LayerParams& params) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetLayerConfig;
    cmd.layer = params;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setPitchBend(int pitchWheel14Bit) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetPitchBend;
    cmd.value = std::clamp(pitchWheel14Bit, 0, 16383);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setSustain(bool down) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetSustain;
    cmd.value = down ? 1 : 0;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::setMasterGain(float gain) {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetMasterGain;
    cmd.velocity = std::clamp(gain, 0.0f, 1.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::triggerLayerSmoothTransitionOnAudioThread(int ch) {
    if (ch < 0 || ch >= kMaxLayersCount) return;
    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
    const int frames = std::max(64, static_cast<int>(std::round(sr * kSmoothTransitionSeconds)));
    layerCrossfadeTotal_[ch] = frames;
    layerCrossfadeRemaining_[ch] = frames;
}

void TmTimbresEngine::remapActiveNotesForOctaveChangeOnAudioThread(
    int ch,
    int oldOctaveOffset,
    const LayerConfig& newConfig
) {
    if (ch < 0 || ch >= kMaxLayersCount || !newConfig.sf) return;

    for (int k = 0; k < kMaxMidiNotes; ++k) {
        if (!activeLayerNotes_[ch][k]) continue;

        const int oldTransposed = std::clamp(k + oldOctaveOffset * 12, 0, 127);
        tsf_note_off(newConfig.sf, newConfig.presetIndex, oldTransposed);
        activeLayerNotes_[ch][k] = false;

        if (newConfig.enabled && k >= newConfig.minKey && k <= newConfig.maxKey) {
            const int newTransposed = std::clamp(k + newConfig.octaveOffset * 12, 0, 127);
            const float vel = std::clamp(lastLayerVelocity_[ch][k] * newConfig.volume01, 0.0f, 1.0f);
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
) {
    if (ch < 0 || ch >= kMaxLayersCount || !layers_[ch].sf) return;

    for (int k = 0; k < kMaxMidiNotes; ++k) {
        if (!activeLayerNotes_[ch][k]) continue;
        const bool outOfRange = !enabled || k < minKey || k > maxKey;
        if (outOfRange) {
            const int transposed = std::clamp(k + octaveOffset * 12, 0, 127);
            tsf_note_off(layers_[ch].sf, layers_[ch].presetIndex, transposed);
            activeLayerNotes_[ch][k] = false;
            sustainedLayerNotes_[ch][k] = false;
        }
    }
}

void TmTimbresEngine::applyLayerConfigOnAudioThread(const LayerParams& params) {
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
    cfg.volume01 = std::clamp(params.volume01, 0.0f, 1.0f);

    if (cfg.sf) {
        const int presetCount = tsf_get_presetcount(cfg.sf);
        if (presetCount > 0) {
            cfg.presetIndex = std::clamp(cfg.presetIndex, 0, presetCount - 1);
        } else {
            cfg.presetIndex = 0;
        }
        tsf_set_volume(cfg.sf, cfg.volume01);

        if (oldPreset != cfg.presetIndex) {
            // Não chama tsf_note_off_all para não cortar notas soando ou em sustain;
            // apenas libera notas já soltas do preset anterior com soltura natural e ativa crossfade.
            for (int k = 0; k < kMaxMidiNotes; ++k) {
                if (!activeLayerNotes_[ch][k] && !sustainedLayerNotes_[ch][k]) {
                    const int oldTransposed = std::clamp(k + oldOctave * 12, 0, 127);
                    tsf_note_off(cfg.sf, oldPreset, oldTransposed);
                }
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

void TmTimbresEngine::flushPendingSoundFontsOnAudioThread() {
    if (pendingDeleteSf_) {
        tsf_close(pendingDeleteSf_);
        pendingDeleteSf_ = nullptr;
    }
    for (tsf* sf : pendingDeleteLayerSfs_) {
        if (sf) {
            tsf_close(sf);
        }
    }
    pendingDeleteLayerSfs_.clear();
}

void TmTimbresEngine::processCommandsOnAudioThread() {
    AudioCommand cmd{};
    while (commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCommandType::NoteOn: {
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    const LayerConfig& cfg = layers_[ch];
                    if (!cfg.enabled || !cfg.sf) continue;
                    if (cmd.key < cfg.minKey || cmd.key > cfg.maxKey) continue;

                    const int transposed = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                    const float gain = std::clamp(cmd.velocity * cfg.volume01, 0.0f, 1.0f);
                    lastLayerVelocity_[ch][cmd.key] = cmd.velocity;
                    sustainedLayerNotes_[ch][cmd.key] = false;
                    activeLayerNotes_[ch][cmd.key] = true;
                    tsf_note_on(cfg.sf, cfg.presetIndex, transposed, gain);
                }
                if (audioThreadSf_) {
                    tsf_note_on(audioThreadSf_, 0, cmd.key, cmd.velocity);
                }
                break;
            }
            case AudioCommandType::NoteOff: {
                for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                    const LayerConfig& cfg = layers_[ch];
                    if (!cfg.sf) continue;
                    if (activeLayerNotes_[ch][cmd.key]) {
                        activeLayerNotes_[ch][cmd.key] = false;
                        if (sustainDown_) {
                            sustainedLayerNotes_[ch][cmd.key] = true;
                        } else {
                            const int transposed = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                            tsf_note_off(cfg.sf, cfg.presetIndex, transposed);
                        }
                    }
                }
                if (audioThreadSf_ && !sustainDown_) {
                    tsf_note_off(audioThreadSf_, 0, cmd.key);
                }
                break;
            }
            case AudioCommandType::SetPreset: {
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
                        pendingDeleteLayerSfs_.push_back(layers_[ch].sf);
                    }
                    layers_[ch].sf = cmd.newSf;
                    for (int k = 0; k < kMaxMidiNotes; ++k) {
                        activeLayerNotes_[ch][k] = false;
                        sustainedLayerNotes_[ch][k] = false;
                    }
                    if (layers_[ch].sf) {
                        const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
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
                sustainDown_ = down;
                if (!down) {
                    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
                        const LayerConfig& cfg = layers_[ch];
                        for (int k = 0; k < kMaxMidiNotes; ++k) {
                            if (sustainedLayerNotes_[ch][k]) {
                                sustainedLayerNotes_[ch][k] = false;
                                if (cfg.sf) {
                                    const int transposed = std::clamp(k + cfg.octaveOffset * 12, 0, 127);
                                    tsf_note_off(cfg.sf, cfg.presetIndex, transposed);
                                }
                            }
                        }
                    }
                    if (audioThreadSf_) {
                        tsf_note_off_all(audioThreadSf_);
                    }
                }
                break;
            }
            case AudioCommandType::SetMasterGain: {
                masterGain_ = std::clamp(cmd.velocity, 0.0f, 1.0f);
                break;
            }
            case AudioCommandType::AllNotesOff: {
                sustainDown_ = false;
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
                    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
                    tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sr, 0.0f);
                }
                break;
            }
        }
    }
    flushPendingSoundFontsOnAudioThread();
}

oboe::DataCallbackResult TmTimbresEngine::onAudioReady(
    oboe::AudioStream* /*audioStream*/,
    void* audioData,
    int32_t numFrames
) {
    processCommandsOnAudioThread();

    float* out = static_cast<float*>(audioData);
    if (!out || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    const size_t totalSamples = static_cast<size_t>(numFrames) * 2;
    std::memset(out, 0, totalSamples * sizeof(float));

    if (mixScratchBuffer_.size() < totalSamples) {
        mixScratchBuffer_.resize(totalSamples, 0.0f);
    }

    for (int ch = 0; ch < kMaxLayersCount; ++ch) {
        const LayerConfig& cfg = layers_[ch];
        if (!cfg.enabled || !cfg.sf || cfg.volume01 <= 0.0001f) continue;

        std::fill(mixScratchBuffer_.begin(), mixScratchBuffer_.begin() + totalSamples, 0.0f);
        tsf_render_float(cfg.sf, mixScratchBuffer_.data(), numFrames, 0);

        if (layerCrossfadeRemaining_[ch] > 0 && layerCrossfadeTotal_[ch] > 0) {
            const int total = layerCrossfadeTotal_[ch];
            int rem = layerCrossfadeRemaining_[ch];
            for (int f = 0; f < numFrames; ++f) {
                float env = 1.0f;
                if (rem > 0) {
                    const float progress = 1.0f - (static_cast<float>(rem) / static_cast<float>(total));
                    env = std::clamp(progress, 0.0f, 1.0f);
                    --rem;
                }
                const size_t idx = static_cast<size_t>(f) * 2;
                out[idx] += mixScratchBuffer_[idx] * env;
                out[idx + 1] += mixScratchBuffer_[idx + 1] * env;
            }
            layerCrossfadeRemaining_[ch] = rem;
        } else {
            for (size_t i = 0; i < totalSamples; ++i) {
                out[i] += mixScratchBuffer_[i];
            }
        }
    }

    if (audioThreadSf_) {
        std::fill(mixScratchBuffer_.begin(), mixScratchBuffer_.begin() + totalSamples, 0.0f);
        tsf_render_float(audioThreadSf_, mixScratchBuffer_.data(), numFrames, 0);
        for (size_t i = 0; i < totalSamples; ++i) {
            out[i] += mixScratchBuffer_[i];
        }
    }

    const float gain = masterGain_;
    for (size_t i = 0; i < totalSamples; ++i) {
        const float sample = std::clamp(out[i] * gain, -1.0f, 1.0f);
        out[i] = sample;
    }

    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result error) {
    if (error == oboe::Result::ErrorDisconnected) {
        stream_.reset();
        startAudio();
    }
}
