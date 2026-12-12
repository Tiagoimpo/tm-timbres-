#pragma once

#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <oboe/Oboe.h>
#include "LockFreeAudioQueue.h"
#include "tsf.h"

struct LayerParams {
    int layerIndex = 0;
    bool enabled = false;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int octaveOffset = 0;
    float volume01 = 1.0f;
    float pan = 0.0f;
    float brightness01 = 0.55f;
    float bass01 = 0.45f;
    float mid01 = 0.45f;
    float treble01 = 0.55f;
    float reverb01 = 0.0f;
};

struct LayerConfig {
    bool enabled = false;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int octaveOffset = 0;
    float volume01 = 1.0f;
    float pan = 0.0f;
    float brightness01 = 0.55f;
    float bass01 = 0.45f;
    float mid01 = 0.45f;
    float treble01 = 0.55f;
    float reverb01 = 0.0f;
    float lowStateL = 0.0f;
    float lowStateR = 0.0f;
    float highStateL = 0.0f;
    float highStateR = 0.0f;
    tsf* sf = nullptr;
};

enum class AudioCommandType {
    NoteOn,
    NoteOff,
    SetPreset,
    SetLayerConfig,
    SetLayerSoundFont,
    SetPitchBend,
    SetSustain,
    SetMasterGain,
    AllNotesOff,
    SwapSoundFont
};

struct AudioCommand {
    AudioCommandType type = AudioCommandType::AllNotesOff;
    int key = 0;
    float velocity = 0.0f;
    int value = 0;
    LayerParams layer{};
    tsf* newSf = nullptr;
};

class TmTimbresEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kMaxLayers = 12;

    TmTimbresEngine();
    ~TmTimbresEngine() override;

    bool startAudio();
    void stopAudio();
    bool setAudioOutputConfig(int32_t deviceId, int32_t bufferBursts);
    int32_t getCurrentSampleRate() const noexcept { return sampleRate_.load(std::memory_order_acquire); }
    float getEstimatedLatencyMs() const noexcept;

    bool loadSoundFontFromPath(const std::string& path);
    bool loadLayerSoundFontFromPath(int layerIndex, const std::string& path);
    int getPresetCount() const;
    int getLayerPresetCount(int layerIndex) const;
    std::string getPresetName(int index) const;
    std::string getLayerPresetName(int layerIndex, int presetIndex) const;

    void noteOn(int key, float velocity) noexcept;
    void noteOff(int key) noexcept;
    void setMainPreset(int presetIndex) noexcept;
    void setLayerConfig(const LayerParams& params) noexcept;
    void setPitchBend(int pitchWheel14Bit) noexcept;
    void setSustain(bool down) noexcept;
    void setMasterGain(float gain) noexcept;
    void allNotesOff() noexcept;

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    static constexpr int kReverbDelayL = 1489;
    static constexpr int kReverbDelayR = 2017;
    static constexpr size_t kInitialScratchSamples = 16384;

    std::atomic<std::shared_ptr<oboe::AudioStream>> stream_{};
    LockFreeAudioQueue<AudioCommand, 512> commandQueue_;

    mutable std::mutex presetCacheMutex_;
    tsf* audioThreadSf_ = nullptr;
    tsf* pendingDeleteSf_ = nullptr;
    tsf* pendingDeleteLayerSf_[kMaxLayers]{};
    std::vector<float> mixScratchBuffer_;
    std::vector<float> reverbBufL_;
    std::vector<float> reverbBufR_;
    int reverbIdxL_ = 0;
    int reverbIdxR_ = 0;
    std::vector<std::string> cachedPresetNames_;
    std::vector<std::vector<std::string>> cachedLayerPresetNames_{kMaxLayers};

    LayerConfig layers_[kMaxLayers]{};
    bool activeLayerNotes_[kMaxLayers][128]{};
    bool sustainedLayerNotes_[kMaxLayers][128]{};
    float lastLayerVelocity_[kMaxLayers][128]{};
    int layerCrossfadeRemaining_[kMaxLayers]{};
    int layerCrossfadeTotal_[kMaxLayers]{};
    std::atomic<bool> sustainDown_{false};
    std::atomic<float> masterGain_{1.0f};
    std::atomic<int32_t> sampleRate_{48000};
    int32_t cachedFilterSr_ = 0;
    float cachedLowAlpha_ = 0.028f;
    float cachedHighAlpha_ = 0.37f;
    std::atomic<int32_t> targetDeviceId_{0};
    std::atomic<int32_t> bufferBursts_{3};

    void triggerLayerSmoothTransitionOnAudioThread(int ch) noexcept;
    void processCommandsOnAudioThread() noexcept;
    void flushPendingSoundFontsOnAudioThread() noexcept;
    void releaseAllSoundFonts() noexcept;
    void applyLayerConfigOnAudioThread(const LayerParams& params) noexcept;
    void remapActiveNotesForOctaveChangeOnAudioThread(
        int ch,
        int oldOctaveOffset,
        const LayerConfig& newConfig
    ) noexcept;
    void stopNotesOutsideRangeOnAudioThread(
        int ch,
        int minKey,
        int maxKey,
        int octaveOffset,
        bool enabled
    ) noexcept;
};
