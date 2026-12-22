#pragma once

#include <atomic>
#include <array>
#include <cstdint>
#include <cstddef>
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

    // Bounded MPMC queue: MIDI can arrive from the USB receiver and the
    // on-screen keyboard at the same time. No producer touches TinySoundFont.
    enum class MidiEventType : std::uint8_t { NoteOn, NoteOff, AllNotesOff, PitchBend, Sustain };
    struct MidiEvent {
        MidiEventType type = MidiEventType::AllNotesOff;
        int note = 0;
        float value = 0.0f;
    };
    static constexpr std::size_t kMidiQueueCapacity = 256;
    struct MidiQueueCell {
        std::atomic<size_t> sequence{0};
        MidiEvent event{};
    };
    class MidiEventQueue {
    public:
        MidiEventQueue() {
            for (size_t i = 0; i < kMidiQueueCapacity; ++i) {
                cells[i].sequence.store(i, std::memory_order_relaxed);
            }
        }
        bool push(const MidiEvent& event) {
            size_t pos = enqueuePos.load(std::memory_order_relaxed);
            for (;;) {
                MidiQueueCell& cell = cells[pos & (kMidiQueueCapacity - 1)];
                size_t seq = cell.sequence.load(std::memory_order_acquire);
                std::intptr_t diff = static_cast<intptr_t>(seq) - static_cast<intptr_t>(pos);
                if (diff == 0) {
                    if (enqueuePos.compare_exchange_weak(pos, pos + 1,
                            std::memory_order_relaxed)) {
                        cell.event = event;
                        cell.sequence.store(pos + 1, std::memory_order_release);
                        return true;
                    }
                } else if (diff < 0) {
                    return false;
                } else {
                    pos = enqueuePos.load(std::memory_order_relaxed);
                }
            }
        }
        bool pop(MidiEvent& event) {
            size_t pos = dequeuePos.load(std::memory_order_relaxed);
            for (;;) {
                MidiQueueCell& cell = cells[pos & (kMidiQueueCapacity - 1)];
                size_t seq = cell.sequence.load(std::memory_order_acquire);
                intptr_t diff = static_cast<intptr_t>(seq) - static_cast<intptr_t>(pos + 1);
                if (diff == 0) {
                    if (dequeuePos.compare_exchange_weak(pos, pos + 1,
                            std::memory_order_relaxed)) {
                        event = cell.event;
                        cell.sequence.store(pos + kMidiQueueCapacity, std::memory_order_release);
                        return true;
                    }
                } else if (diff < 0) {
                    return false;
                } else {
                    pos = dequeuePos.load(std::memory_order_relaxed);
                }
            }
        }
    private:
        std::array<MidiQueueCell, kMidiQueueCapacity> cells{};
        alignas(64) std::atomic<size_t> enqueuePos{0};
        alignas(64) std::atomic<size_t> dequeuePos{0};
    };
    void processPendingMidiEventsLocked();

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

    MidiEventQueue midiEvents;
    std::atomic<bool> midiPanic{false};
    std::atomic<bool> pitchBendPending{false};
    std::atomic<bool> sustainPending{false};
    std::atomic<std::uint64_t> droppedMidiEvents{0};

    std::vector<float> mixBuffer;
    std::vector<float> layerBuffer;

    // Preallocated stereo feedback-comb network for low-cost room reverb.
    static constexpr std::size_t kReverbBufferSize = 8192;
    std::array<std::array<float, kReverbBufferSize>, 8> reverbDelayBuffers{};
    std::array<std::size_t, 8> reverbWriteIndices{};
    std::array<float, 8> reverbDampState{};
};

} // namespace tmtimbres
