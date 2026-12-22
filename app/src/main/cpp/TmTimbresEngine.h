#pragma once

#include <atomic>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include <oboe/Oboe.h>
#include "tsf.h"

namespace tmtimbres {

constexpr int kNumLayers = 12;
constexpr int kMaxTotalVoices = 128;

struct LayerRuntime {
    tsf* soundFont = nullptr;
    bool enabled = true;
    int presetIndex = 0;
    int minKey = 0;
    int maxKey = 127;
    int transposeSemitones = 0;
    float gain = 0.85f;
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
    static constexpr int kMaxLayers = kNumLayers;

    TmTimbresEngine();
    ~TmTimbresEngine() override;

    bool startAudio();
    void stopAudio();
    bool setAudioOutputConfig(int deviceId, int bufferBursts);
    bool configureStream(int deviceId, int bufferMultiplier, int qualityMode);
    void releaseAll();

    bool loadLayerSoundFont(int layerIndex, const char* path);
    int getLayerPresetCount(int layerIndex) const;
    std::string getLayerPresetName(int layerIndex, int presetIndex) const;

    void setLayerConfig(
        int layerIndex,
        bool enabled,
        int presetIndex,
        float gain,
        float pan,
        int lowNote,
        int highNote,
        int transposeSemitones
    );

    void setLayerToneFx(
        int layerIndex,
        float brightness,
        float bass,
        float mid,
        float treble,
        float reverb
    );

    void noteOn(int note, float velocity);
    void noteOff(int note);
    void allNotesOff();

    void setPitchBend(float bend);
    void setSustain(bool enabled);
    void setMuted(bool muted);
    void setMasterGain(float gain);

    float getEstimatedLatencyMs() const;
    int getSampleRate() const;

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    bool onError(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    static constexpr int kMaxCallbackFrames = 4096;

    void configureSoundFontLocked(LayerRuntime& layer, int sr, int activeLayerCount) const;
    void reconfigureAllSoundFontsLocked(int sr);
    void updateBufferSizeLocked();
    void updateLatencyEstimateLocked();
    void closeStreamLocked();
    void releaseAllSoundFontsLocked();

    mutable std::mutex stateMutex;
    std::shared_ptr<oboe::AudioStream> stream;
    std::vector<LayerRuntime> layers{kMaxLayers};

    std::atomic<bool> muted{false};
    std::atomic<bool> sustain{false};
    std::atomic<float> masterGain{0.75f};
    std::atomic<float> pitchBend{0.0f};
    std::atomic<int> sampleRate{48000};
    std::atomic<int> framesPerBurst{192};
    std::atomic<int> bufferMultiplier{4};
    std::atomic<int> qualityMode{1};
    std::atomic<int> deviceId{oboe::kUnspecified};
    std::atomic<float> estimatedLatencyMs{0.0f};

    std::vector<float> mixBuffer;
    std::vector<float> layerBuffer;
};

} // namespace tmtimbres
