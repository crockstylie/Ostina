#pragma once

#include <aaudio/AAudio.h>
#include <array>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "smf_track_parser.h"

struct tsf;

namespace ostinati {

static constexpr int kDefaultSampleRate = 48000;
static constexpr int kChannelCount = 2;
/** Canal virtuel batterie dédié au métronome (banque 128 de la SF2 active, hors pistes musicales). */
static constexpr int kMetronomeDrumChannel = kMaxVirtualTracks;
static constexpr int kMaxStandaloneBeats = 12;

/**
 * Paramètres de mixage par piste musicale 0-based (`0 .. kMaxVirtualTracks - 1`).
 * Chaque piste musicale SMF (`MTrk` portant des notes) est mappée 1:1 vers un canal virtuel `tsf.h`.
 */
struct TrackMixParams {
    std::atomic<float> targetGain{1.0f};
    std::atomic<bool> muted{false};
    std::atomic<float> pan{0.0f};          // -1.0 (L) .. +1.0 (R)
    std::atomic<bool> panDirty{false};
    std::atomic<int> programOverride{-1};  // -1 = use MIDI program
    std::atomic<bool> programDirty{false};
};

class OstinatiAudioEngine {
public:
    OstinatiAudioEngine();
    ~OstinatiAudioEngine();

    OstinatiAudioEngine(const OstinatiAudioEngine&) = delete;
    OstinatiAudioEngine& operator=(const OstinatiAudioEngine&) = delete;

    bool loadSoundFont(const uint8_t* data, int size);
    bool loadMidi(const uint8_t* data, int size);

    void play();
    void pause();
    void stop();
    void seekToTimeMs(int64_t timeMs);
    void seekToTick(int64_t tick);

    void setTempoRatio(float ratio);
    void setMetronomeVolume(float volume01);
    void setCountInBars(int bars);
    void setLoopTimeMs(int64_t startMs, int64_t endMs);
    void clearLoop();

    // Lot 8.7 : Sons batterie GM de la SF2 active (-1 = clic PCM synthétique) & métronome autonome
    void setMetronomeSounds(int accentKey, int beatKey);
    void previewMetronomeSound(int soundKey);
    void startStandaloneMetronome(int bpm, int beatsPerBar, int beatUnit, int subdivision, float volume01);
    void updateStandaloneMetronome(int bpm, int beatsPerBar, int beatUnit, int subdivision, float volume01);
    void setStandaloneBeatMode(int beatIndex, int mode); // 0=muet, 1=normal, 2=accentué
    void stopStandaloneMetronome();
    bool isStandaloneMetronomeRunning() const noexcept {
        return standaloneActive_.load(std::memory_order_relaxed);
    }
    int32_t getCurrentStandaloneBeat() const noexcept {
        return currentStandaloneBeat_.load(std::memory_order_relaxed);
    }
    int32_t getCurrentStandaloneSubBeat() const noexcept {
        return currentStandaloneSubBeat_.load(std::memory_order_relaxed);
    }

    /** Convention strictement 0-based : `trackIndex ∈ [0, kMaxVirtualTracks - 1]`. */
    void setTrackMix(int trackIndex, float linearGain, bool muted, float pan, int programOverride);

    int64_t getCurrentTimeMs() const noexcept { return currentTimeMs_.load(std::memory_order_relaxed); }
    int64_t getCurrentTick() const noexcept { return currentTick_.load(std::memory_order_relaxed); }
    int64_t getDurationMs() const noexcept { return songDurationMs_.load(std::memory_order_relaxed); }
    int64_t getDurationTicks() const noexcept { return songDurationTicks_.load(std::memory_order_relaxed); }
    int32_t getMusicalTrackCount() const noexcept { return musicalTrackCount_.load(std::memory_order_relaxed); }
    std::string getMusicalTrackName(int trackIndex) const;
    bool isMusicalTrackDrum(int trackIndex) const noexcept;
    int32_t getOutputLatencyMs() const noexcept { return outputLatencyMs_.load(std::memory_order_relaxed); }
    bool isPlaying() const noexcept { return isPlaying_.load(std::memory_order_relaxed); }

    // Lock-free diagnostics (OstinatiAudioDiag)
    float consumeMaxPeakBeforeLimiter() noexcept {
        return maxPeakBeforeLimiter_.exchange(0.0f, std::memory_order_relaxed);
    }
    int32_t getActiveVoices() const noexcept { return activeVoices_.load(std::memory_order_relaxed); }
    int32_t getXRunCount() noexcept;

    void release();

private:
    bool openStreamLocked();
    bool ensureStreamStartedLocked();
    void stopStreamLocked();
    void closeStreamLocked();
    void preallocateVirtualChannelsLocked();
    void scheduleReconnect();
    void reconnectLoop();

    static aaudio_data_callback_result_t dataCallback(
        AAudioStream* stream,
        void* userData,
        void* audioData,
        int32_t numFrames
    );
    static void errorCallback(
        AAudioStream* stream,
        void* userData,
        aaudio_result_t error
    );

    void renderBlock(float* outInterleaved, int32_t numFrames);
    void applyMidiEvent(const SmfEvent& ev, bool audible);
    void syncMetaAtPlayhead() noexcept;
    double currentBeatIntervalMs() const noexcept;
    void processSeek(int64_t targetMs);
    void triggerMetronomeClick(bool accent, bool forceAudible = false, float overrideVolume = -1.0f);
    void triggerMetronomeSoundKey(int soundKey, bool accent, float vol);
    void renderMetronome(float* outInterleaved, int32_t numFrames);
    void recordPeak(float absSample) noexcept;
    void logHarmonieDiagLocked() const;

    // Non-RT lifecycle mutex (never locked inside dataCallback!)
    std::mutex lifecycleMutex_;
    AAudioStream* stream_ = nullptr;
    int32_t sampleRate_ = kDefaultSampleRate;
    int32_t bufferSizeFrames_ = 0;
    int32_t bufferCapacityFrames_ = 0;

    // Reconnect helper
    std::atomic<bool> shuttingDown_{false};
    std::atomic<bool> reconnectRequested_{false};
    std::mutex reconnectMutex_;
    std::thread reconnectThread_;

    // Synth & parsed SMF state (swapped safely with rtPausedForSwap_ barrier)
    std::atomic<bool> rtPausedForSwap_{false};
    std::atomic<bool> rtInCallback_{false};
    tsf* synth_ = nullptr;
    SmfParsedSong song_;
    size_t eventCursor_ = 0;

    // Owned SF2 memory so callers can release JVM arrays immediately
    std::vector<uint8_t> sf2Buffer_;

    // Master lock-free clock (ADR-003)
    std::atomic<int64_t> currentTimeMs_{0};
    std::atomic<int64_t> currentTick_{0};
    std::atomic<int64_t> songDurationMs_{0};
    std::atomic<int64_t> songDurationTicks_{0};
    std::atomic<int32_t> musicalTrackCount_{0};
    double playheadMs_ = 0.0;
    double currentTickDouble_ = 0.0;

    // Lock-free diagnostics (OstinatiAudioDiag)
    std::atomic<float> maxPeakBeforeLimiter_{0.0f};
    std::atomic<int32_t> activeVoices_{0};
    std::atomic<int32_t> lastXRunCount_{0};
    std::atomic<int32_t> outputLatencyMs_{0};
    std::atomic<bool> hasValidLatencyEstimate_{false};
    double smoothedLatencyMs_ = 0.0;

    // Transport / playback atomics
    std::atomic<bool> isPlaying_{false};
    std::atomic<float> tempoRatio_{1.0f};
    std::atomic<int64_t> pendingSeekMs_{-1};
    std::atomic<bool> pendingAllNotesOff_{false};

    // Loop A/B in ms (-1 = disabled)
    std::atomic<int64_t> loopStartMs_{-1};
    std::atomic<int64_t> loopEndMs_{-1};

    // Per-virtual-track mix parameters (0-based, 1:1 with SMF musical tracks)
    std::array<TrackMixParams, kMaxVirtualTracks> trackMix_;
    std::array<float, kMaxVirtualTracks> smoothedGain_{};
    std::array<float, kMaxVirtualTracks> midiTrackVolume_{};
    std::array<float, kMaxVirtualTracks> midiTrackExpression_{};
    std::array<int, kMaxVirtualTracks> midiTrackProgram_{};

    // Metronome PCM synth (zero allocations) & SF2 drum key sounds (Lot 8.7)
    std::atomic<float> metronomeVolume_{0.0f};
    std::atomic<int> metronomeAccentKey_{-1};   // -1 = clic PCM synthétique, 35..81 = GM drum key
    std::atomic<int> metronomeBeatKey_{-1};
    std::atomic<int> pendingPreviewKey_{-999};  // -999 = none, -1 = PCM click, 35..81 = GM drum
    std::atomic<int> countInBars_{0};
    std::atomic<bool> pendingCountInArm_{false};

    // Standalone sample-accurate metronome state (Lot 8.7)
    std::atomic<bool> standaloneActive_{false};
    std::atomic<int> standaloneBpm_{120};
    std::atomic<int> standaloneBeatsPerBar_{4};
    std::atomic<int> standaloneBeatUnit_{4};
    std::atomic<int> standaloneSubdivision_{1}; // 1=noire, 2=croche, 3=triolet, 4=double-croche
    std::atomic<float> standaloneVolume_{0.80f};
    std::array<std::atomic<int>, kMaxStandaloneBeats> standaloneBeatModes_{};
    std::atomic<int32_t> currentStandaloneBeat_{0};
    std::atomic<int32_t> currentStandaloneSubBeat_{0};
    double standaloneAccumMs_ = 0.0;
    int standaloneSubStep_ = 0;
    int64_t standaloneFramesRendered_ = 0;
    struct PendingBeatDisplay {
        int64_t displayAtFrame = 0;
        int32_t beatIdx = 0;
        int32_t subIdx = 0;
    };
    static constexpr int kBeatQueueCap = 16;
    std::array<PendingBeatDisplay, kBeatQueueCap> beatDisplayQueue_{};
    int beatQueueHead_ = 0;
    int beatQueueTail_ = 0;

    double currentBpm_ = 120.0;
    int currentTimeSigNum_ = 4;
    int currentTimeSigDenom_ = 4;
    int countInBeatsRemaining_ = 0;
    int countInBeatIndex_ = 0;
    double countInAccumMs_ = 0.0;
    double beatAccumMs_ = 0.0;
    int beatIndex_ = 0;
    int clickSamplesRemaining_ = 0;
    int clickTotalSamples_ = 0;
    float clickPhase_ = 0.0f;
    float clickFreqHz_ = 1000.0f;
    float clickAmp_ = 0.0f;

    // Tight sub-block scratch buffer for accurate MIDI timing and zero clipping
    static constexpr int32_t kSubBlockFrames = 64;
    std::array<float, kSubBlockFrames * kChannelCount> scratchBuffer_{};
};

}  // namespace ostinati
