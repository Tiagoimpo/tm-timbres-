#pragma once

#include "LockFreeAudioQueue.h"
#include "tsf.h"

#include <oboe/Oboe.h>

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

class TmTimbresEngine : public oboe::AudioStreamCallback {
public:
    static constexpr int kMaxLayers = 12;
    static constexpr size_t kQueueCapacity = 256;

    enum class CommandType : uint8_t {
        NoteOn,
        NoteOff,
        AllNotesOff,
        SetSustain,
        SetPitchBend,
        SetMasterGain,
        SetLayerConfig,
        SetLayerToneFx,
        LoadSoundFont
    };

    struct AudioCommand {
        AudioCommand() noexcept = default;

        CommandType type = CommandType::AllNotesOff;
        int layerIndex = 0;
        int key = 60;
        float velocity = 0.8f;
        bool enabled = true;
        int presetIndex = 0;
        int minKey = 0;
        int maxKey = 127;
        int octaveOffset = 0;
        float volume01 = 0.8f;
        float pan = 0.0f;
        float brightness01 = 0.5f;
        float bass01 = 0.5f;
        float mid01 = 0.5f;
        float treble01 = 0.5f;
        float reverb01 = 0.2f;
        bool sustainDown = false;
        int pitchBend14Bit = 8192;
        float masterGain = 0.85f;
        char sfPath[512] = {0};
    };

    struct LayerRuntime {
        bool enabled = true;
        int presetIndex = 0;
        int minKey = 0;
        int maxKey = 127;
        int octaveOffset = 0;
        float volume01 = 0.8f;
        float pan = 0.0f;
        float brightness01 = 0.5f;
        float bass01 = 0.5f;
        float mid01 = 0.5f;
        float treble01 = 0.5f;
        float reverb01 = 0.2f;
        float lowStateL = 0.0f;
        float lowStateR = 0.0f;
        tsf* soundFont = nullptr;
        std::string sfPath;
    };

    TmTimbresEngine();
    ~TmTimbresEngine() override;

    TmTimbresEngine(const TmTimbresEngine&) = delete;
    TmTimbresEngine& operator=(const TmTimbresEngine&) = delete;

    bool startAudio();
    void stopAudio();
    bool setAudioOutputConfig(int deviceId, int bufferBursts);
    float getEstimatedLatencyMs();

    bool loadLayerSoundFont(int layerIndex, const std::string& path);
    int getLayerPresetCount(int layerIndex);
    std::string getLayerPresetName(int layerIndex, int presetIndex);

    void noteOn(int key, float velocity);
    void noteOff(int key);
    void allNotesOff();
    void setSustain(bool down);
    void setPitchBend(int pitchWheel14Bit);
    void setMasterGain(float gain);

    void setLayerConfig(
        int layerIndex,
        bool enabled,
        int presetIndex,
        int minKey,
        int maxKey,
        int octaveOffset,
        float volume01
    );

    void setLayerToneFx(
        int layerIndex,
        float pan,
        float brightness01,
        float bass01,
        float mid01,
        float treble01,
        float reverb01
    );

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    void onErrorAfterClose(
        oboe::AudioStream* audioStream,
        oboe::Result error
    ) override;

private:
    static float sanitizeFinite(float value, float fallback);
    static float flushDenormal(float value);
    static int clampLayerIndex(int index);
    static int clampMidiKey(int key);
    static int clampOctave(int octave);
    static int clampPitchBend(int bend14Bit);
    static int clampBursts(int bursts);

    void drainCommandsOnAudioThread();
    void applyCommandOnAudioThread(const AudioCommand& cmd);
    void retireSoundFont(tsf* sf);
    void drainRetiredSoundFonts();
    void refreshPresetCache(int layerIndex, tsf* sf);

    std::mutex streamMutex_;
    std::shared_ptr<oboe::AudioStream> audioStream_;
    std::atomic<bool> streamNeedsRestart_{false};

    std::mutex presetCacheMutex_;
    std::array<std::vector<std::string>, kMaxLayers> cachedLayerPresetNames_;

    std::mutex retiredSfMutex_;
    std::vector<tsf*> retiredSoundFonts_;

    std::atomic<int> sampleRate_{48000};
    std::atomic<int> targetDeviceId_{0};
    std::atomic<int> bufferBursts_{3};
    std::atomic<bool> sustainDown_{false};
    std::atomic<float> masterGain_{0.85f};
    std::atomic<float> pitchBendNorm_{0.0f};
    std::atomic<float> estimatedLatencyMs_{0.0f};

    LockFreeAudioQueue<AudioCommand, kQueueCapacity> commandQueue_;
    std::array<LayerRuntime, kMaxLayers> layers_;
    std::vector<float> mixScratchBuffer_;

    static constexpr size_t kReverbDelaySize = 4096;
    std::array<float, kReverbDelaySize> reverbBufL_{};
    std::array<float, kReverbDelaySize> reverbBufR_{};
    size_t reverbIdx_ = 0;
};
