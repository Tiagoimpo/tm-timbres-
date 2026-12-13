#pragma once

#include <atomic>
#include <memory>
#include <mutex>
#include <vector>
#include <oboe/Oboe.h>
#include "tsf.h"

constexpr int kEngineNumLayers = 12;
constexpr int kEngineMaxVoicesTotal = 64;

struct LayerRuntime {
    tsf* soundFont = nullptr;
    int presetIndex = 0;
    bool enabled = true;
    float volume = 0.85f;
    float pan = 0.0f;
    float brightness = 0.5f;
    float bass = 0.5f;
    float mid = 0.5f;
    float treble = 0.5f;
    float reverb = 0.15f;
};

class TmTimbresEngine : public oboe::AudioStreamDataCallback,
                        public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kMaxLayers = kEngineNumLayers;

    TmTimbresEngine();
    ~TmTimbresEngine() override;

    void openStream(int requestedDeviceId, int multiplier, int mode);
    void closeStream();
    void releaseAll();

    bool loadSoundFont(int slotIndex, const char* path, int presetIndex);
    void setLayerPreset(int slotIndex, int presetIndex);
    void setLayerEnabled(int slotIndex, bool enabled);
    void setLayerParams(
        int slotIndex,
        float volume,
        float pan,
        float brightness,
        float bass,
        float mid,
        float treble,
        float reverb
    );

    void noteOn(int note, float velocity);
    void noteOff(int note);
    void setSustain(bool enabled);
    void setMuted(bool muted);
    void setMasterVolume(float volume);

    float getLatencyMs() const;
    int getSampleRate() const;

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    bool onError(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    void configureSoundFontLocked(LayerRuntime& layer, int sr);
    void reconfigureAllSoundFontsLocked(int sr);
    void updateBufferSizeLocked();
    void updateLatencyEstimateLocked();
    void closeStreamLocked();

    mutable std::mutex stateMutex;
    std::shared_ptr<oboe::AudioStream> stream;
    std::vector<LayerRuntime> layers{kMaxLayers};

    std::atomic<bool> muted{false};
    std::atomic<bool> sustain{false};
    std::atomic<float> masterVolume{0.75f};
    std::atomic<int> sampleRate{48000};
    std::atomic<int> framesPerBurst{192};
    std::atomic<int> bufferMultiplier{4};
    std::atomic<int> qualityMode{1};
    std::atomic<int> deviceId{oboe::kUnspecified};
    std::atomic<float> currentLatencyMs{0.0f};

    std::vector<float> mixBuffer;
    std::vector<float> layerBuffer;
};
