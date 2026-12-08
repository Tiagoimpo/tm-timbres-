#define TSF_IMPLEMENTATION
#include "TmTimbresEngine.h"
#include <algorithm>
#include <cstring>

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
}

bool TmTimbresEngine::startAudio() {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK || !stream_) {
        return false;
    }

    sampleRate_ = stream_->getSampleRate();
    if (audioThreadSf_) {
        tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
        tsf_set_max_voices(audioThreadSf_, 64);
    }

    return stream_->requestStart() == oboe::Result::OK;
}

void TmTimbresEngine::stopAudio() {
    if (stream_) {
        stream_->requestStop();
        stream_->close();
        stream_.reset();
    }
}

bool TmTimbresEngine::loadSoundFontFromPath(const std::string& path) {
    if (pendingDeleteSf_) {
        tsf_close(pendingDeleteSf_);
        pendingDeleteSf_ = nullptr;
    }

    tsf* loaded = tsf_load_filename(path.c_str());
    if (!loaded) {
        return false;
    }

    tsf_set_output(loaded, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
    tsf_set_max_voices(loaded, 64);

    const int count = tsf_get_presetcount(loaded);
    cachedPresetNames_.clear();
    cachedPresetNames_.reserve(std::max(0, count));
    for (int i = 0; i < count; ++i) {
        const char* name = tsf_get_presetname(loaded, i);
        cachedPresetNames_.emplace_back(name ? name : ("Preset " + std::to_string(i)));
    }

    AudioCommand cmd{};
    cmd.type = AudioCommandType::SwapSoundFont;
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

std::string TmTimbresEngine::getPresetName(int index) const {
    if (index < 0 || index >= static_cast<int>(cachedPresetNames_.size())) {
        return "";
    }
    return cachedPresetNames_[index];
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
    cmd.value = presetIndex;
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
    cmd.velocity = std::clamp(gain, 0.0f, 2.0f);
    commandQueue_.push(cmd);
}

void TmTimbresEngine::allNotesOff() {
    AudioCommand cmd{};
    cmd.type = AudioCommandType::AllNotesOff;
    commandQueue_.push(cmd);
}

void TmTimbresEngine::stopNotesOutsideRangeOnAudioThread(
    int ch,
    int minKey,
    int maxKey,
    int octaveOffset,
    bool enabled
) {
    for (int k = 0; k < 128; ++k) {
        if (!activeLayerNotes_[ch][k]) continue;
        const bool outOfRange = !enabled || (k < minKey) || (k > maxKey);
        if (outOfRange) {
            if (audioThreadSf_) {
                const int transposed = std::clamp(k + (octaveOffset * 12), 0, 127);
                tsf_channel_note_off(audioThreadSf_, ch, transposed);
            }
            activeLayerNotes_[ch][k] = false;
        }
    }
}

void TmTimbresEngine::remapActiveNotesForOctaveChangeOnAudioThread(
    int ch,
    int oldOctaveOffset,
    const LayerConfig& newConfig
) {
    if (!audioThreadSf_) {
        for (int k = 0; k < 128; ++k) {
            activeLayerNotes_[ch][k] = false;
        }
        return;
    }

    for (int k = 0; k < 128; ++k) {
        if (!activeLayerNotes_[ch][k]) continue;

        const int oldTransposed = std::clamp(k + (oldOctaveOffset * 12), 0, 127);
        tsf_channel_note_off(audioThreadSf_, ch, oldTransposed);

        const bool insideNewRange = (k >= newConfig.minKey) && (k <= newConfig.maxKey);
        if (newConfig.enabled && insideNewRange) {
            const int newTransposed = std::clamp(k + (newConfig.octaveOffset * 12), 0, 127);
            const float finalVel = std::clamp(lastLayerVelocity_[ch][k] * newConfig.volume01, 0.0f, 1.0f);
            tsf_channel_note_on(audioThreadSf_, ch, newTransposed, finalVel);
            activeLayerNotes_[ch][k] = true;
        } else {
            activeLayerNotes_[ch][k] = false;
        }
    }
}

void TmTimbresEngine::applyLayerConfigOnAudioThread(const LayerParams& params) {
    const int ch = std::clamp(params.layerIndex, 0, kMaxLayers - 1);
    LayerConfig& dst = layers_[ch];

    const int oldOctave = dst.octaveOffset;
    const bool octaveChanged = (params.octaveOffset != oldOctave);

    dst.enabled = params.enabled;
    dst.presetIndex = params.presetIndex;
    dst.minKey = params.minKey;
    dst.maxKey = params.maxKey;
    dst.octaveOffset = params.octaveOffset;
    dst.volume01 = params.volume01;

    if (octaveChanged) {
        remapActiveNotesForOctaveChangeOnAudioThread(ch, oldOctave, dst);
    } else {
        stopNotesOutsideRangeOnAudioThread(ch, dst.minKey, dst.maxKey, dst.octaveOffset, dst.enabled);
    }

    if (audioThreadSf_) {
        const int count = tsf_get_presetcount(audioThreadSf_);
        if (count > 0) {
            const int validPreset = std::clamp(dst.presetIndex, 0, count - 1);
            tsf_channel_set_presetindex(audioThreadSf_, ch, validPreset);
        }
        const int ccVolume = std::clamp(static_cast<int>(dst.volume01 * 127.0f), 0, 127);
        tsf_channel_midi_control(audioThreadSf_, ch, 7, ccVolume);
    }
}

void TmTimbresEngine::processCommandsOnAudioThread() {
    AudioCommand cmd{};
    while (commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCommandType::SwapSoundFont: {
                if (audioThreadSf_) {
                    tsf_note_off_all(audioThreadSf_);
                    pendingDeleteSf_ = audioThreadSf_;
                }
                audioThreadSf_ = cmd.newSf;
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    for (int k = 0; k < 128; ++k) {
                        activeLayerNotes_[ch][k] = false;
                        lastLayerVelocity_[ch][k] = 0.0f;
                    }
                    if (audioThreadSf_) {
                        const int count = tsf_get_presetcount(audioThreadSf_);
                        if (count > 0) {
                            const int valid = std::clamp(layers_[ch].presetIndex, 0, count - 1);
                            tsf_channel_set_presetindex(audioThreadSf_, ch, valid);
                        }
                        const int ccVol = std::clamp(static_cast<int>(layers_[ch].volume01 * 127.0f), 0, 127);
                        tsf_channel_midi_control(audioThreadSf_, ch, 7, ccVol);
                    }
                }
                break;
            }
            case AudioCommandType::NoteOn: {
                if (!audioThreadSf_) break;
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    const LayerConfig& layer = layers_[ch];
                    if (!layer.enabled) continue;
                    if (cmd.key >= layer.minKey && cmd.key <= layer.maxKey) {
                        activeLayerNotes_[ch][cmd.key] = true;
                        lastLayerVelocity_[ch][cmd.key] = cmd.velocity;
                        const int transposed = std::clamp(cmd.key + (layer.octaveOffset * 12), 0, 127);
                        const float finalVel = std::clamp(cmd.velocity * layer.volume01, 0.0f, 1.0f);
                        tsf_channel_note_on(audioThreadSf_, ch, transposed, finalVel);
                    }
                }
                break;
            }
            case AudioCommandType::NoteOff: {
                if (!audioThreadSf_) break;
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    if (activeLayerNotes_[ch][cmd.key]) {
                        const int transposed = std::clamp(cmd.key + (layers_[ch].octaveOffset * 12), 0, 127);
                        tsf_channel_note_off(audioThreadSf_, ch, transposed);
                        activeLayerNotes_[ch][cmd.key] = false;
                    }
                }
                break;
            }
            case AudioCommandType::SetPreset: {
                layers_[0].presetIndex = cmd.value;
                if (audioThreadSf_) {
                    const int count = tsf_get_presetcount(audioThreadSf_);
                    if (count > 0) {
                        const int valid = std::clamp(cmd.value, 0, count - 1);
                        tsf_channel_set_presetindex(audioThreadSf_, 0, valid);
                    }
                }
                break;
            }
            case AudioCommandType::SetLayerConfig: {
                applyLayerConfigOnAudioThread(cmd.layer);
                break;
            }
            case AudioCommandType::SetPitchBend: {
                if (!audioThreadSf_) break;
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    tsf_channel_set_pitchwheel(audioThreadSf_, ch, cmd.value);
                }
                break;
            }
            case AudioCommandType::SetSustain: {
                if (!audioThreadSf_) break;
                const int ccVal = (cmd.value != 0) ? 127 : 0;
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    tsf_channel_midi_control(audioThreadSf_, ch, 64, ccVal);
                }
                break;
            }
            case AudioCommandType::SetMasterGain: {
                masterGain_ = cmd.velocity;
                break;
            }
            case AudioCommandType::AllNotesOff: {
                if (audioThreadSf_) {
                    tsf_note_off_all(audioThreadSf_);
                }
                for (int ch = 0; ch < kMaxLayers; ++ch) {
                    for (int k = 0; k < 128; ++k) {
                        activeLayerNotes_[ch][k] = false;
                    }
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

    auto* out = static_cast<float*>(audioData);
    const int totalSamples = numFrames * 2;
    if (!audioThreadSf_) {
        std::memset(out, 0, sizeof(float) * totalSamples);
        return oboe::DataCallbackResult::Continue;
    }

    tsf_render_float(audioThreadSf_, out, numFrames, 0);
    if (masterGain_ != 1.0f) {
        for (int i = 0; i < totalSamples; ++i) {
            out[i] = std::clamp(out[i] * masterGain_, -1.0f, 1.0f);
        }
    }
    return oboe::DataCallbackResult::Continue;
}

void TmTimbresEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result /*error*/) {
    startAudio();
}
