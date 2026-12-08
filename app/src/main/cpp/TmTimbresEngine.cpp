#define TSF_IMPLEMENTATION
#include "TmTimbresEngine.h"
#include <algorithm>
#include <cmath>
#include <cstring>

namespace {

struct BiquadStage {
    float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f;
    float a1 = 0.0f, a2 = 0.0f;
    float z1 = 0.0f, z2 = 0.0f;

    void configureLowShelf(float freq, float gainDb, float sr) {
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * static_cast<float>(M_PI) * freq / sr;
        const float cosw = std::cos(w0);
        const float sinw = std::sin(w0);
        const float alpha = sinw * 0.5f * std::sqrt((A + 1.0f / A) * (1.0f / 0.7f - 1.0f) + 2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
        const float a0 = (A + 1.0f) + (A - 1.0f) * cosw + twoSqrtAAlpha;

        b0 = (A * ((A + 1.0f) - (A - 1.0f) * cosw + twoSqrtAAlpha)) / a0;
        b1 = (2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosw)) / a0;
        b2 = (A * ((A + 1.0f) - (A - 1.0f) * cosw - twoSqrtAAlpha)) / a0;
        a1 = (-2.0f * ((A - 1.0f) + (A + 1.0f) * cosw)) / a0;
        a2 = ((A + 1.0f) + (A - 1.0f) * cosw - twoSqrtAAlpha) / a0;
    }

    void configurePeaking(float freq, float gainDb, float q, float sr) {
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * static_cast<float>(M_PI) * freq / sr;
        const float cosw = std::cos(w0);
        const float sinw = std::sin(w0);
        const float alpha = sinw / (2.0f * q);
        const float a0 = 1.0f + alpha / A;

        b0 = (1.0f + alpha * A) / a0;
        b1 = (-2.0f * cosw) / a0;
        b2 = (1.0f - alpha * A) / a0;
        a1 = (-2.0f * cosw) / a0;
        a2 = (1.0f - alpha / A) / a0;
    }

    void configureHighShelf(float freq, float gainDb, float sr) {
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * static_cast<float>(M_PI) * freq / sr;
        const float cosw = std::cos(w0);
        const float sinw = std::sin(w0);
        const float alpha = sinw * 0.5f * std::sqrt((A + 1.0f / A) * (1.0f / 0.7f - 1.0f) + 2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
        const float a0 = (A + 1.0f) - (A - 1.0f) * cosw + twoSqrtAAlpha;

        b0 = (A * ((A + 1.0f) + (A - 1.0f) * cosw + twoSqrtAAlpha)) / a0;
        b1 = (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosw)) / a0;
        b2 = (A * ((A + 1.0f) + (A - 1.0f) * cosw - twoSqrtAAlpha)) / a0;
        a1 = (2.0f * ((A - 1.0f) - (A + 1.0f) * cosw)) / a0;
        a2 = ((A + 1.0f) - (A - 1.0f) * cosw - twoSqrtAAlpha) / a0;
    }

    inline float process(float x) {
        const float y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;
        return y;
    }
};

struct StageMasterDsp {
    static constexpr int kDelayL = 1760;
    static constexpr int kDelayR = 2240;

    int configuredSr = 0;
    BiquadStage lowPunchL, lowPunchR;
    BiquadStage midCleanL, midCleanR;
    BiquadStage airPresenceL, airPresenceR;

    std::vector<float> revBufL;
    std::vector<float> revBufR;
    int revIdxL = 0;
    int revIdxR = 0;
    float revLpL = 0.0f;
    float revLpR = 0.0f;
    float envFollower = 0.0f;

    StageMasterDsp() : revBufL(kDelayL, 0.0f), revBufR(kDelayR, 0.0f) {}

    void ensureSampleRate(int sr) {
        const int validSr = sr > 0 ? sr : 48000;
        if (configuredSr == validSr) return;
        configuredSr = validSr;

        // Peso nos graves sem embolar o sub
        lowPunchL.configureLowShelf(105.0f, 3.2f, static_cast<float>(validSr));
        lowPunchR.configureLowShelf(105.0f, 3.2f, static_cast<float>(validSr));

        // Limpeza de médios-graves (tira som "encaixotado" no PA)
        midCleanL.configurePeaking(305.0f, -1.8f, 1.25f, static_cast<float>(validSr));
        midCleanR.configurePeaking(305.0f, -1.8f, 1.25f, static_cast<float>(validSr));

        // Presença e ataque no PA
        airPresenceL.configureHighShelf(5500.0f, 2.2f, static_cast<float>(validSr));
        airPresenceR.configureHighShelf(5500.0f, 2.2f, static_cast<float>(validSr));
    }

    inline void processStereoSample(float& l, float& r, int sr) {
        ensureSampleRate(sr);

        l = lowPunchL.process(l);
        r = lowPunchR.process(r);

        l = midCleanL.process(l);
        r = midCleanR.process(r);

        l = airPresenceL.process(l);
        r = airPresenceR.process(r);

        // Reverb estéreo curto e limpo
        const float dL = revBufL[revIdxL];
        const float dR = revBufR[revIdxR];
        revLpL = 0.68f * revLpL + 0.32f * dL;
        revLpR = 0.68f * revLpR + 0.32f * dR;

        revBufL[revIdxL] = l + revLpR * 0.32f;
        revBufR[revIdxR] = r + revLpL * 0.32f;
        revIdxL = (revIdxL + 1) % kDelayL;
        revIdxR = (revIdxR + 1) % kDelayR;

        const float wet = 0.10f;
        const float mixedL = l + revLpL * wet;
        const float mixedR = r + revLpR * wet;

        // Limiter dinâmico + soft clipper para evitar corte duro e dar corpo
        const float peak = std::max(std::fabs(mixedL), std::fabs(mixedR));
        if (peak > envFollower) {
            envFollower = 0.70f * envFollower + 0.30f * peak;
        } else {
            envFollower = 0.9992f * envFollower + 0.0008f * peak;
        }
        const float gainComp = (envFollower > 0.85f) ? (0.85f / envFollower) : 1.0f;
        const float norm = std::tanh(1.15f);

        l = std::tanh(mixedL * gainComp * 1.15f) / norm;
        r = std::tanh(mixedR * gainComp * 1.15f) / norm;
    }
};

StageMasterDsp gStageDsp;

} // namespace

TmTimbresEngine::TmTimbresEngine() {
    layers_[0].enabled = true;
    layers_[0].presetIndex = 0;
    layers_[0].minKey = 0;
    layers_[0].maxKey = 127;
    layers_[0].octaveOffset = 0;
    layers_[0].volume01 = 1.0f;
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
    for (int i = 0; i < kMaxLayers; ++i) {
        if (layers_[i].sf) {
            tsf_close(layers_[i].sf);
            layers_[i].sf = nullptr;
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
        ->setDataCallback(this)
        ->setErrorCallback(this);

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK || !stream_) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(stream_);
    }
    if (result != oboe::Result::OK || !stream_) {
        stream_.reset();
        return false;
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
    allNotesOff();
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

bool TmTimbresEngine::loadSoundFontFromPath(const std::string& path) {
    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) {
        return false;
    }

    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    const int count = tsf_get_presetcount(loaded);
    std::vector<std::string> names;
    names.reserve(count > 0 ? count : 0);
    for (int i = 0; i < count; ++i) {
        const char* rawName = tsf_get_presetname(loaded, i);
        names.emplace_back(rawName ? rawName : "");
    }
    cachedPresetNames_ = std::move(names);

    if (!stream_) {
        if (audioThreadSf_) {
            tsf_close(audioThreadSf_);
        }
        audioThreadSf_ = loaded;
        return true;
    }

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SwapSoundFont;
    cmd.newSf = loaded;
    while (!commandQueue_.push(cmd)) {
    }

    for (int attempt = 0; attempt < 200 && pendingDeleteSf_ == nullptr; ++attempt) {
    }
    if (pendingDeleteSf_) {
        tsf_close(pendingDeleteSf_);
        pendingDeleteSf_ = nullptr;
    }
    return true;
}

bool TmTimbresEngine::loadLayerSoundFontFromPath(int layerIndex, const std::string& path) {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) {
        return false;
    }

    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) {
        return false;
    }

    const int sr = sampleRate_ > 0 ? sampleRate_ : 48000;
    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sr, 0.0f);

    const int count = tsf_get_presetcount(loaded);
    std::vector<std::string> names;
    names.reserve(count > 0 ? count : 0);
    for (int i = 0; i < count; ++i) {
        const char* rawName = tsf_get_presetname(loaded, i);
        names.emplace_back(rawName ? rawName : "");
    }
    cachedLayerPresetNames_[layerIndex] = std::move(names);

    if (!stream_) {
        if (layers_[layerIndex].sf) {
            tsf_close(layers_[layerIndex].sf);
        }
        layers_[layerIndex].sf = loaded;
        layers_[layerIndex].presetIndex = 0;
        return true;
    }

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SetLayerSoundFont;
    cmd.value = layerIndex;
    cmd.newSf = loaded;
    while (!commandQueue_.push(cmd)) {
    }

    for (tsf* oldSf : pendingDeleteLayerSfs_) {
        if (oldSf) {
            tsf_close(oldSf);
        }
    }
    pendingDeleteLayerSfs_.clear();
    return true;
}

int TmTimbresEngine::getPresetCount() const {
    return static_cast<int>(cachedPresetNames_.size());
}

int TmTimbresEngine::getLayerPresetCount(int layerIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) {
        return 0;
    }
    return static_cast<int>(cachedLayerPresetNames_[layerIndex].size());
}

std::string TmTimbresEngine::getPresetName(int index) const {
    if (index < 0 || index >= static_cast<int>(cachedPresetNames_.size())) {
        return "";
    }
    return cachedPresetNames_[index];
}

std::string TmTimbresEngine::getLayerPresetName(int layerIndex, int presetIndex) const {
    if (layerIndex < 0 || layerIndex >= kMaxLayers) {
        return "";
    }
    const auto& vec = cachedLayerPresetNames_[layerIndex];
    if (presetIndex < 0 || presetIndex >= static_cast<int>(vec.size())) {
        return "";
    }
    return vec[presetIndex];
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
    cmd.velocity = std::clamp(gain, 0.0f, 1.5f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::remapActiveNotesForOctaveChangeOnAudioThread(
    int ch,
    int oldOctaveOffset,
    const LayerConfig& newConfig
) {
    tsf* targetSf = newConfig.sf ? newConfig.sf : audioThreadSf_;
    for (int k = 0; k < 128; ++k) {
        if (!activeLayerNotes_[ch][k]) {
            continue;
        }
        const int oldNote = std::clamp(k + oldOctaveOffset * 12, 0, 127);
        if (targetSf) {
            tsf_note_off(targetSf, newConfig.presetIndex, oldNote);
        }
        activeLayerNotes_[ch][k] = false;

        const bool inRange = newConfig.enabled && k >= newConfig.minKey && k <= newConfig.maxKey;
        if (inRange && targetSf) {
            const int newNote = std::clamp(k + newConfig.octaveOffset * 12, 0, 127);
            tsf_note_on(targetSf, newConfig.presetIndex, newNote, lastLayerVelocity_[ch][k]);
            activeLayerNotes_[ch][k] = true;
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
    tsf* targetSf = layers_[ch].sf ? layers_[ch].sf : audioThreadSf_;
    for (int k = 0; k < 128; ++k) {
        if (!activeLayerNotes_[ch][k]) {
            continue;
        }
        const bool keep = enabled && (k >= minKey) && (k <= maxKey);
        if (!keep) {
            if (targetSf) {
                const int note = std::clamp(k + octaveOffset * 12, 0, 127);
                tsf_note_off(targetSf, layers_[ch].presetIndex, note);
            }
            activeLayerNotes_[ch][k] = false;
        }
    }
}

void TmTimbresEngine::applyLayerConfigOnAudioThread(const LayerParams& params) {
    if (params.layerIndex < 0 || params.layerIndex >= kMaxLayers) {
        return;
    }
    const int ch = params.layerIndex;
    LayerConfig& cfg = layers_[ch];
    const int oldOctave = cfg.octaveOffset;
    const int oldPreset = cfg.presetIndex;
    tsf* targetSf = cfg.sf ? cfg.sf : audioThreadSf_;

    if (targetSf && oldPreset != params.presetIndex) {
        for (int k = 0; k < 128; ++k) {
            if (activeLayerNotes_[ch][k]) {
                const int note = std::clamp(k + oldOctave * 12, 0, 127);
                tsf_note_off(targetSf, oldPreset, note);
                activeLayerNotes_[ch][k] = false;
            }
        }
    }

    cfg.enabled = params.enabled;
    cfg.presetIndex = std::max(0, params.presetIndex);
    cfg.minKey = std::clamp(params.minKey, 0, 127);
    cfg.maxKey = std::clamp(params.maxKey, cfg.minKey, 127);
    cfg.octaveOffset = std::clamp(params.octaveOffset, -3, 3);
    cfg.volume01 = std::clamp(params.volume01, 0.0f, 1.0f);

    if (oldOctave != cfg.octaveOffset) {
        remapActiveNotesForOctaveChangeOnAudioThread(ch, oldOctave, cfg);
    } else {
        stopNotesOutsideRangeOnAudioThread(ch, cfg.minKey, cfg.maxKey, cfg.octaveOffset, cfg.enabled);
    }
}

void TmTimbresEngine::processCommandsOnAudioThread() {
    AudioCommand cmd{};
    while (commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCommandType::NoteOn: {
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    LayerConfig& cfg = layers_[ch];
                    tsf* targetSf = cfg.sf ? cfg.sf : audioThreadSf_;
                    if (!cfg.enabled || !targetSf) {
                        continue;
                    }
                    if (cmd.key < cfg.minKey || cmd.key > cfg.maxKey) {
                        continue;
                    }
                    const int note = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                    tsf_note_on(targetSf, cfg.presetIndex, note, cmd.velocity);
                    activeLayerNotes_[ch][cmd.key] = true;
                    lastLayerVelocity_[ch][cmd.key] = cmd.velocity;
                }
                break;
            }
            case AudioCommandType::NoteOff: {
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    LayerConfig& cfg = layers_[ch];
                    tsf* targetSf = cfg.sf ? cfg.sf : audioThreadSf_;
                    if (!targetSf || !activeLayerNotes_[ch][cmd.key]) {
                        continue;
                    }
                    const int note = std::clamp(cmd.key + cfg.octaveOffset * 12, 0, 127);
                    tsf_note_off(targetSf, cfg.presetIndex, note);
                    activeLayerNotes_[ch][cmd.key] = false;
                }
                break;
            }
            case AudioCommandType::SetPreset: {
                layers_[0].presetIndex = std::max(0, cmd.value);
                break;
            }
            case AudioCommandType::SetLayerConfig: {
                applyLayerConfigOnAudioThread(cmd.layer);
                break;
            }
            case AudioCommandType::SetLayerSoundFont: {
                const int ch = cmd.value;
                if (ch >= 0 && ch < kMaxLayers && cmd.newSf != nullptr) {
                    if (layers_[ch].sf) {
                        tsf_note_off_all(layers_[ch].sf);
                        pendingDeleteLayerSfs_.push_back(layers_[ch].sf);
                    }
                    for (int k = 0; k < 128; ++k) {
                        activeLayerNotes_[ch][k] = false;
                    }
                    layers_[ch].sf = cmd.newSf;
                    layers_[ch].presetIndex = 0;
                    tsf_set_output(layers_[ch].sf, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
                }
                break;
            }
            case AudioCommandType::SetPitchBend: {
                const float normalized = (std::clamp(cmd.value, 0, 16383) - 8192) / 8192.0f;
                const int bendVal = static_cast<int>(std::clamp(normalized * 8192.0f + 8192.0f, 0.0f, 16383.0f));
                if (audioThreadSf_) {
                    tsf_channel_set_pitchwheel(audioThreadSf_, 0, bendVal);
                }
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    if (layers_[ch].sf) {
                        tsf_channel_set_pitchwheel(layers_[ch].sf, 0, bendVal);
                    }
                }
                break;
            }
            case AudioCommandType::SetSustain: {
                const int ccVal = cmd.value ? 127 : 0;
                if (audioThreadSf_) {
                    tsf_channel_midi_control(audioThreadSf_, 0, 64, ccVal);
                }
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    if (layers_[ch].sf) {
                        tsf_channel_midi_control(layers_[ch].sf, 0, 64, ccVal);
                    }
                }
                break;
            }
            case AudioCommandType::SetMasterGain: {
                masterGain_ = std::clamp(cmd.velocity, 0.0f, 1.5f);
                break;
            }
            case AudioCommandType::AllNotesOff: {
                if (audioThreadSf_) {
                    tsf_note_off_all(audioThreadSf_);
                }
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    if (layers_[ch].sf) {
                        tsf_note_off_all(layers_[ch].sf);
                    }
                    for (int k = 0; k < 128; ++k) {
                        activeLayerNotes_[ch][k] = false;
                    }
                }
                break;
            }
            case AudioCommandType::SwapSoundFont: {
                if (cmd.newSf != nullptr) {
                    if (audioThreadSf_) {
                        tsf_note_off_all(audioThreadSf_);
                        pendingDeleteSf_ = audioThreadSf_;
                    }
                    audioThreadSf_ = cmd.newSf;
                    tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
                }
                break;
            }
        }
    }
}

oboe::DataCallbackResult TmTimbresEngine::onAudioReady(
    oboe::AudioStream* audioStream,
    void* audioData,
    int32_t numFrames
) {
    if (audioStream && audioStream->getSampleRate() > 0) {
        sampleRate_ = audioStream->getSampleRate();
    }

    processCommandsOnAudioThread();

    float* out = static_cast<float*>(audioData);
    const int totalSamples = numFrames * 2;
    std::fill(out, out + totalSamples, 0.0f);

    static thread_local std::vector<float> scratch;
    if (static_cast<int>(scratch.size()) < totalSamples) {
        scratch.resize(totalSamples);
    }

    bool anyLayerHasOwnSf = false;
    for (int ch = 0; ch < kMaxLayers; ++ch) {
        if (!layers_[ch].enabled || layers_[ch].volume01 <= 0.0001f) {
            continue;
        }
        if (layers_[ch].sf != nullptr) {
            anyLayerHasOwnSf = true;
            std::fill(scratch.begin(), scratch.begin() + totalSamples, 0.0f);
            tsf_render_float(layers_[ch].sf, scratch.data(), numFrames, 0);
            const float gain = layers_[ch].volume01 * masterGain_;
            for (int s = 0; s < totalSamples; ++s) {
                out[s] += scratch[s] * gain;
            }
        }
    }

    if (audioThreadSf_ != nullptr) {
        float sharedGainSum = 0.0f;
        for (int ch = 0; ch < kMaxLayers; ++ch) {
            if (layers_[ch].enabled && layers_[ch].sf == nullptr) {
                sharedGainSum += layers_[ch].volume01;
            }
        }
        if (sharedGainSum > 0.0001f || !anyLayerHasOwnSf) {
            std::fill(scratch.begin(), scratch.begin() + totalSamples, 0.0f);
            tsf_render_float(audioThreadSf_, scratch.data(), numFrames, 0);
            const float gain = (sharedGainSum > 0.0001f ? sharedGainSum : 1.0f) * masterGain_;
            for (int s = 0; s < totalSamples; ++s) {
                out[s] += scratch[s] * gain;
            }
        }
    }

    for (int i = 0; i < numFrames; ++i) {
        gStageDsp.processStereoSample(out[i * 2], out[i * 2 + 1], sampleRate_);
    }

    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result error) {
    if (error == oboe::Result::ErrorDisconnected) {
        stream_.reset();
    }
}
