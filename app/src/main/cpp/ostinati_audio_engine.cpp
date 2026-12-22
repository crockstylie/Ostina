#include "ostinati_audio_engine.h"

#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstring>
#include <ctime>

#define TSF_IMPLEMENTATION
#define TSF_NO_STDIO
#include "third_party/tsf.h"

#define LOG_TAG "OstinatiAudio"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace ostinati {

namespace {
constexpr float kTwoPi = 6.2831853071795864769f;
constexpr float kBaseGlobalGainDb = -15.0f;
constexpr float kLargeEnsembleMinGainDb = -20.0f;
constexpr int kMaxVoices = 160;

/** Headroom adaptatif selon le nombre de pistes (Lot 8.2) : -15 dB ≤ 8, progressif jusqu'à -20 dB > 16. */
inline float adaptiveGainDbForTracks(int musicalTrackCount) noexcept {
    if (musicalTrackCount <= 8) return kBaseGlobalGainDb;
    if (musicalTrackCount >= 16) return kLargeEnsembleMinGainDb;
    const float t = static_cast<float>(musicalTrackCount - 8) / 8.0f;
    return kBaseGlobalGainDb + t * (kLargeEnsembleMinGainDb - kBaseGlobalGainDb);
}

/**
 * Soft-clipper transparent à seuil :
 * - 100 % linéaire tant que |x| <= 0.75f
 * - compression douce uniquement entre 0.75f et 0.98f
 */
inline float softClipTransparent(float x) noexcept {
    constexpr float kThreshold = 0.75f;
    constexpr float kCeiling = 0.98f;
    constexpr float kRange = kCeiling - kThreshold;  // 0.23f
    const float ax = std::fabs(x);
    if (ax <= kThreshold) {
        return x;
    }
    const float compressed = kThreshold + kRange * std::tanhf((ax - kThreshold) / kRange);
    return (x >= 0.0f) ? compressed : -compressed;
}
}  // namespace

OstinatiAudioEngine::OstinatiAudioEngine() {
    smoothedGain_.fill(1.0f);
    midiTrackVolume_.fill(1.0f);
    midiTrackExpression_.fill(1.0f);
    midiTrackProgram_.fill(0);
    for (int i = 0; i < kMaxStandaloneBeats; ++i) {
        standaloneBeatModes_[i].store(i == 0 ? 2 : 1, std::memory_order_relaxed);
    }
    // Stream is intentionally opened/started lazily on play() to save battery at rest.
}

OstinatiAudioEngine::~OstinatiAudioEngine() {
    release();
}

void OstinatiAudioEngine::release() {
    shuttingDown_.store(true, std::memory_order_release);

    {
        std::lock_guard<std::mutex> lock(lifecycleMutex_);
        isPlaying_.store(false, std::memory_order_release);
        closeStreamLocked();
        song_ = SmfParsedSong{};
        eventCursor_ = 0;
        if (synth_ != nullptr) {
            tsf_close(synth_);
            synth_ = nullptr;
        }
        sf2Buffer_.clear();
        sf2Buffer_.shrink_to_fit();
    }

    if (reconnectThread_.joinable()) {
        reconnectThread_.join();
    }
}

void OstinatiAudioEngine::preallocateVirtualChannelsLocked() {
    if (synth_ == nullptr) return;
    // Initialize highest virtual channel (dedicated metronome drum channel) first so tsf allocates once off RT thread.
    tsf_channel_set_presetnumber(synth_, kMetronomeDrumChannel, 0, 1);
    tsf_channel_set_volume(synth_, kMetronomeDrumChannel, 0.90f);
    tsf_channel_set_pan(synth_, kMetronomeDrumChannel, 0.5f);
    for (int vt = 0; vt < kMaxVirtualTracks; ++vt) {
        const int isDrum = song_.trackIsDrum[vt] ? 1 : 0;
        const int overrideProg = trackMix_[vt].programOverride.load(std::memory_order_relaxed);
        const int baseProg = (midiTrackProgram_[vt] >= 0) ? midiTrackProgram_[vt] : 0;
        const int preset = (overrideProg >= 0) ? overrideProg : baseProg;
        tsf_channel_set_presetnumber(synth_, vt, preset, isDrum);
        tsf_channel_set_volume(
            synth_,
            vt,
            midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]
        );
        const float pan01 = std::clamp((trackMix_[vt].pan.load(std::memory_order_relaxed) + 1.0f) * 0.5f, 0.0f, 1.0f);
        tsf_channel_set_pan(synth_, vt, pan01);
    }
}

bool OstinatiAudioEngine::openStreamLocked() {
    if (stream_ != nullptr) {
        return true;
    }

    AAudioStreamBuilder* builder = nullptr;
    aaudio_result_t result = AAudio_createStreamBuilder(&builder);
    if (result != AAUDIO_OK || builder == nullptr) {
        LOGE("AAudio_createStreamBuilder failed: %s", AAudio_convertResultToText(result));
        return false;
    }

    AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(builder, kChannelCount);
    AAudioStreamBuilder_setSampleRate(builder, sampleRate_);
    // AAUDIO_PERFORMANCE_MODE_NONE + burst*4 eliminates XRuns on real devices and emulators
    AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_NONE);
    AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_SHARED);
    AAudioStreamBuilder_setDataCallback(builder, &OstinatiAudioEngine::dataCallback, this);
    AAudioStreamBuilder_setErrorCallback(builder, &OstinatiAudioEngine::errorCallback, this);

    result = AAudioStreamBuilder_openStream(builder, &stream_);
    AAudioStreamBuilder_delete(builder);

    if (result != AAUDIO_OK || stream_ == nullptr) {
        LOGE("AAudioStreamBuilder_openStream failed: %s", AAudio_convertResultToText(result));
        stream_ = nullptr;
        return false;
    }

    const int32_t actualRate = AAudioStream_getSampleRate(stream_);
    if (actualRate > 0) {
        sampleRate_ = actualRate;
    }
    const int32_t framesPerBurst = AAudioStream_getFramesPerBurst(stream_);
    const int32_t capacity = AAudioStream_getBufferCapacityInFrames(stream_);
    bufferCapacityFrames_ = (capacity > 0) ? capacity : 0;
    if (framesPerBurst > 0 && capacity > 0) {
        const int32_t target = std::min(framesPerBurst * 4, capacity);
        AAudioStream_setBufferSizeInFrames(stream_, target);
    }
    bufferSizeFrames_ = AAudioStream_getBufferSizeInFrames(stream_);

    if (synth_ != nullptr) {
        tsf_set_output(synth_, TSF_STEREO_INTERLEAVED, sampleRate_, adaptiveGainDbForTracks(song_.musicalTrackCount));
    }

    LOGI("AAudio stream opened: %d Hz, burst=%d, capacity=%d, buf=%d",
         sampleRate_, framesPerBurst, capacity, bufferSizeFrames_);
    return true;
}

bool OstinatiAudioEngine::ensureStreamStartedLocked() {
    if (stream_ == nullptr && !openStreamLocked()) {
        return false;
    }
    const aaudio_stream_state_t state = AAudioStream_getState(stream_);
    if (state == AAUDIO_STREAM_STATE_STARTED || state == AAUDIO_STREAM_STATE_STARTING) {
        return true;
    }
    const aaudio_result_t res = AAudioStream_requestStart(stream_);
    if (res != AAUDIO_OK) {
        LOGE("AAudioStream_requestStart failed: %s", AAudio_convertResultToText(res));
        closeStreamLocked();
        if (!openStreamLocked()) return false;
        return AAudioStream_requestStart(stream_) == AAUDIO_OK;
    }
    return true;
}

void OstinatiAudioEngine::stopStreamLocked() {
    if (stream_ != nullptr) {
        lastXRunCount_.store(AAudioStream_getXRunCount(stream_), std::memory_order_relaxed);
        const aaudio_stream_state_t state = AAudioStream_getState(stream_);
        if (state == AAUDIO_STREAM_STATE_STARTED || state == AAUDIO_STREAM_STATE_STARTING) {
            AAudioStream_requestStop(stream_);
        }
    }
}

void OstinatiAudioEngine::closeStreamLocked() {
    if (stream_ != nullptr) {
        lastXRunCount_.store(AAudioStream_getXRunCount(stream_), std::memory_order_relaxed);
        AAudioStream_requestStop(stream_);
        AAudioStream_close(stream_);
        stream_ = nullptr;
        hasValidLatencyEstimate_.store(false, std::memory_order_release);
    }
}

int32_t OstinatiAudioEngine::getXRunCount() noexcept {
    std::unique_lock<std::mutex> lock(lifecycleMutex_, std::try_to_lock);
    if (lock.owns_lock() && stream_ != nullptr) {
        const int32_t count = AAudioStream_getXRunCount(stream_);
        lastXRunCount_.store(count, std::memory_order_relaxed);
        return count;
    }
    return lastXRunCount_.load(std::memory_order_relaxed);
}

void OstinatiAudioEngine::scheduleReconnect() {
    if (shuttingDown_.load(std::memory_order_acquire)) {
        return;
    }
    bool expected = false;
    if (!reconnectRequested_.compare_exchange_strong(expected, true)) {
        return;
    }
    std::lock_guard<std::mutex> lock(reconnectMutex_);
    if (reconnectThread_.joinable()) {
        reconnectThread_.detach();
    }
    reconnectThread_ = std::thread(&OstinatiAudioEngine::reconnectLoop, this);
}

void OstinatiAudioEngine::reconnectLoop() {
    if (shuttingDown_.load(std::memory_order_acquire)) {
        reconnectRequested_.store(false);
        return;
    }
    LOGW("Reconnecting AAudio stream after device change...");
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    closeStreamLocked();
    if (!shuttingDown_.load(std::memory_order_acquire) && isPlaying_.load(std::memory_order_acquire)) {
        ensureStreamStartedLocked();
    }
    reconnectRequested_.store(false);
}

bool OstinatiAudioEngine::loadSoundFont(const uint8_t* data, int size) {
    if (data == nullptr || size < 12) {
        LOGE("loadSoundFont: invalid buffer");
        return false;
    }
    if (std::memcmp(data, "RIFF", 4) != 0 || std::memcmp(data + 8, "sfbk", 4) != 0) {
        LOGE("loadSoundFont: invalid RIFF/sfbk header");
        return false;
    }

    std::vector<uint8_t> newCopy(data, data + size);
    tsf* newSynth = tsf_load_memory(newCopy.data(), static_cast<int>(newCopy.size()));
    if (newSynth == nullptr) {
        LOGE("tsf_load_memory failed for %d bytes", size);
        return false;
    }

    rtPausedForSwap_.store(true, std::memory_order_release);
    while (rtInCallback_.load(std::memory_order_acquire)) {
        std::this_thread::yield();
    }

    {
        std::lock_guard<std::mutex> lock(lifecycleMutex_);
        if (synth_ != nullptr) {
            tsf_close(synth_);
        }
        synth_ = newSynth;
        sf2Buffer_.swap(newCopy);
        tsf_set_max_voices(synth_, kMaxVoices);
        tsf_set_output(synth_, TSF_STEREO_INTERLEAVED, sampleRate_, adaptiveGainDbForTracks(song_.musicalTrackCount));
        preallocateVirtualChannelsLocked();
    }

    rtPausedForSwap_.store(false, std::memory_order_release);
    LOGI("SoundFont loaded successfully (%d bytes, maxVoices=%d, gain=%.1f dB)",
         size, kMaxVoices, adaptiveGainDbForTracks(song_.musicalTrackCount));
    return true;
}

bool OstinatiAudioEngine::loadMidi(const uint8_t* data, int size) {
    SmfParsedSong parsed;
    if (!parseSmfPreserveTracks(data, size, parsed)) {
        LOGE("parseSmfPreserveTracks failed for %d bytes", size);
        return false;
    }

    rtPausedForSwap_.store(true, std::memory_order_release);
    while (rtInCallback_.load(std::memory_order_acquire)) {
        std::this_thread::yield();
    }

    {
        std::lock_guard<std::mutex> lock(lifecycleMutex_);
        song_ = std::move(parsed);
        eventCursor_ = 0;
        playheadMs_ = 0.0;
        currentTickDouble_ = 0.0;
        currentBpm_ = 120.0;
        currentTimeSigNum_ = 4;
        currentTimeSigDenom_ = 4;
        countInBeatsRemaining_ = 0;
        countInBeatIndex_ = 0;
        countInAccumMs_ = 0.0;
        pendingCountInArm_.store(false, std::memory_order_release);
        beatAccumMs_ = 0.0;
        beatIndex_ = 0;
        currentTimeMs_.store(0, std::memory_order_relaxed);
        currentTick_.store(0, std::memory_order_relaxed);
        songDurationMs_.store(song_.durationMs, std::memory_order_relaxed);
        songDurationTicks_.store(song_.durationTicks, std::memory_order_relaxed);
        musicalTrackCount_.store(song_.musicalTrackCount, std::memory_order_relaxed);
        maxPeakBeforeLimiter_.store(0.0f, std::memory_order_relaxed);
        activeVoices_.store(0, std::memory_order_relaxed);
        midiTrackVolume_.fill(1.0f);
        midiTrackExpression_.fill(1.0f);
        midiTrackProgram_.fill(0);
        syncMetaAtPlayhead();
        if (synth_ != nullptr) {
            tsf_note_off_all(synth_);
            tsf_reset(synth_);
            tsf_set_output(synth_, TSF_STEREO_INTERLEAVED, sampleRate_, adaptiveGainDbForTracks(song_.musicalTrackCount));
            preallocateVirtualChannelsLocked();
        }
        logHarmonieDiagLocked();
    }

    rtPausedForSwap_.store(false, std::memory_order_release);
    LOGI("MIDI loaded (%d bytes, format=%u, musicalTracks=%d, gain=%.1f dB, duration=%lld ms, ticks=%lld)",
         size,
         static_cast<unsigned>(song_.format),
         song_.musicalTrackCount,
         adaptiveGainDbForTracks(song_.musicalTrackCount),
         static_cast<long long>(song_.durationMs),
         static_cast<long long>(song_.durationTicks));
    return true;
}

void OstinatiAudioEngine::logHarmonieDiagLocked() const {
    if (song_.musicalTrackCount <= 0) return;
    std::array<int, kMaxVirtualTracks> noteCounts{};
    std::array<int, kMaxVirtualTracks> minPitch{};
    std::array<int, kMaxVirtualTracks> maxPitch{};
    std::array<int, kMaxVirtualTracks> firstProg{};
    noteCounts.fill(0);
    minPitch.fill(127);
    maxPitch.fill(0);
    firstProg.fill(-1);
    for (const auto& ev : song_.events) {
        const int vt = ev.musicalTrack;
        if (vt < 0 || vt >= kMaxVirtualTracks) continue;
        if (ev.type == TML_PROGRAM_CHANGE && firstProg[vt] < 0) {
            firstProg[vt] = ev.data1;
        } else if (ev.type == TML_NOTE_ON && ev.data2 > 0) {
            noteCounts[vt]++;
            if (ev.data1 < minPitch[vt]) minPitch[vt] = ev.data1;
            if (ev.data1 > maxPitch[vt]) maxPitch[vt] = ev.data1;
        }
    }
    const int limit = std::min(song_.musicalTrackCount, kMaxVirtualTracks);
    for (int vt = 0; vt < limit; ++vt) {
        __android_log_print(
            ANDROID_LOG_INFO,
            "OstinatiHarmonieDiag",
            "vt=%d name='%s' isDrum=%d prog=%d notes=%d midi=[%d..%d]",
            vt,
            song_.trackNames[vt].c_str(),
            song_.trackIsDrum[vt] ? 1 : 0,
            firstProg[vt],
            noteCounts[vt],
            noteCounts[vt] > 0 ? minPitch[vt] : -1,
            noteCounts[vt] > 0 ? maxPitch[vt] : -1
        );
    }
}

std::string OstinatiAudioEngine::getMusicalTrackName(int trackIndex) const {
    if (trackIndex < 0 || trackIndex >= kMaxVirtualTracks) {
        return {};
    }
    return song_.trackNames[trackIndex];
}

bool OstinatiAudioEngine::isMusicalTrackDrum(int trackIndex) const noexcept {
    if (trackIndex < 0 || trackIndex >= kMaxVirtualTracks) {
        return false;
    }
    return song_.trackIsDrum[trackIndex];
}

void OstinatiAudioEngine::play() {
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    // Coupure propre du métronome autonome au lancement d'une partition (Lot 8.7)
    standaloneActive_.store(false, std::memory_order_release);
    const bool wasPlaying = isPlaying_.load(std::memory_order_relaxed);
    if (!wasPlaying && countInBars_.load(std::memory_order_relaxed) > 0) {
        pendingCountInArm_.store(true, std::memory_order_release);
    }
    isPlaying_.store(true, std::memory_order_release);
    if (!ensureStreamStartedLocked()) {
        pendingCountInArm_.store(false, std::memory_order_release);
        isPlaying_.store(false, std::memory_order_release);
    }
}

void OstinatiAudioEngine::pause() {
    isPlaying_.store(false, std::memory_order_release);
    pendingCountInArm_.store(false, std::memory_order_release);
    pendingAllNotesOff_.store(true, std::memory_order_release);
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    if (synth_ != nullptr) {
        tsf_note_off_all(synth_);
    }
    stopStreamLocked();
    activeVoices_.store(0, std::memory_order_relaxed);
}

void OstinatiAudioEngine::stop() {
    isPlaying_.store(false, std::memory_order_release);
    pendingCountInArm_.store(false, std::memory_order_release);
    pendingSeekMs_.store(0, std::memory_order_release);
    pendingAllNotesOff_.store(true, std::memory_order_release);
    currentTimeMs_.store(0, std::memory_order_relaxed);
    currentTick_.store(0, std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    if (synth_ != nullptr) {
        tsf_note_off_all(synth_);
    }
    stopStreamLocked();
    activeVoices_.store(0, std::memory_order_relaxed);
}

void OstinatiAudioEngine::seekToTimeMs(int64_t timeMs) {
    const int64_t clamped = std::max<int64_t>(0, timeMs);
    pendingSeekMs_.store(clamped, std::memory_order_release);
    currentTimeMs_.store(clamped, std::memory_order_relaxed);
}

void OstinatiAudioEngine::seekToTick(int64_t tick) {
    const int64_t clamped = std::max<int64_t>(0, tick);
    currentTick_.store(clamped, std::memory_order_relaxed);
}

void OstinatiAudioEngine::setTempoRatio(float ratio) {
    tempoRatio_.store(std::clamp(ratio, 0.25f, 2.0f), std::memory_order_relaxed);
}

void OstinatiAudioEngine::setMetronomeVolume(float volume01) {
    metronomeVolume_.store(std::clamp(volume01, 0.0f, 1.0f), std::memory_order_relaxed);
}

void OstinatiAudioEngine::setCountInBars(int bars) {
    countInBars_.store(std::clamp(bars, 0, 2), std::memory_order_relaxed);
}

void OstinatiAudioEngine::setLoopTimeMs(int64_t startMs, int64_t endMs) {
    if (startMs >= 0 && endMs > startMs) {
        loopStartMs_.store(startMs, std::memory_order_relaxed);
        loopEndMs_.store(endMs, std::memory_order_relaxed);
    } else {
        clearLoop();
    }
}

void OstinatiAudioEngine::clearLoop() {
    loopStartMs_.store(-1, std::memory_order_relaxed);
    loopEndMs_.store(-1, std::memory_order_relaxed);
}

void OstinatiAudioEngine::setTrackMix(int trackIndex, float linearGain, bool muted, float pan, int programOverride) {
    if (trackIndex < 0 || trackIndex >= kMaxVirtualTracks) {
        return;
    }
    auto& mix = trackMix_[trackIndex];
    mix.targetGain.store(std::clamp(linearGain, 0.0f, 2.0f), std::memory_order_relaxed);
    mix.muted.store(muted, std::memory_order_relaxed);
    const float clampedPan = std::clamp(pan, -1.0f, 1.0f);
    mix.pan.store(clampedPan, std::memory_order_relaxed);
    mix.panDirty.store(true, std::memory_order_release);
    const int prevOverride = mix.programOverride.exchange(programOverride, std::memory_order_relaxed);
    if (prevOverride != programOverride) {
        mix.programDirty.store(true, std::memory_order_release);
    }
}

void OstinatiAudioEngine::recordPeak(float absSample) noexcept {
    float cur = maxPeakBeforeLimiter_.load(std::memory_order_relaxed);
    while (absSample > cur &&
           !maxPeakBeforeLimiter_.compare_exchange_weak(cur, absSample, std::memory_order_relaxed)) {
    }
}

aaudio_data_callback_result_t OstinatiAudioEngine::dataCallback(
    AAudioStream* /*stream*/,
    void* userData,
    void* audioData,
    int32_t numFrames
) {
    auto* engine = static_cast<OstinatiAudioEngine*>(userData);
    auto* out = static_cast<float*>(audioData);
    if (engine == nullptr || out == nullptr || numFrames <= 0) {
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }

    // Zero output buffer unconditionally at callback entry
    std::memset(out, 0, static_cast<size_t>(numFrames) * kChannelCount * sizeof(float));

    if (engine->rtPausedForSwap_.load(std::memory_order_acquire)) {
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }

    engine->rtInCallback_.store(true, std::memory_order_release);
    engine->renderBlock(out, numFrames);
    engine->rtInCallback_.store(false, std::memory_order_release);
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void OstinatiAudioEngine::errorCallback(
    AAudioStream* /*stream*/,
    void* userData,
    aaudio_result_t error
) {
    if (error == AAUDIO_ERROR_DISCONNECTED && userData != nullptr) {
        static_cast<OstinatiAudioEngine*>(userData)->scheduleReconnect();
    }
}

void OstinatiAudioEngine::applyMidiEvent(const SmfEvent& ev, bool audible) {
    if (synth_ == nullptr) {
        return;
    }
    if (ev.type == TML_SET_TEMPO) {
        if (ev.tempoUsPerQuarter > 0) {
            currentBpm_ = 60000000.0 / static_cast<double>(ev.tempoUsPerQuarter);
        }
        return;
    }
    if (ev.type == kSmfMetaTimeSignature) {
        if (ev.data1 >= 1 && ev.data2 >= 1) {
            const int newNum = static_cast<int>(ev.data1);
            const int newDenom = static_cast<int>(ev.data2);
            if (newNum != currentTimeSigNum_ || newDenom != currentTimeSigDenom_) {
                currentTimeSigNum_ = newNum;
                currentTimeSigDenom_ = newDenom;
                beatIndex_ = 0;
                beatAccumMs_ = 0.0;
            }
        }
        return;
    }

    const int vt = ev.musicalTrack;
    if (vt < 0 || vt >= kMaxVirtualTracks) {
        return;
    }
    const int isDrum = song_.trackIsDrum[vt] ? 1 : 0;

    switch (ev.type) {
        case TML_PROGRAM_CHANGE: {
            midiTrackProgram_[vt] = ev.data1;
            const int overrideProg = trackMix_[vt].programOverride.load(std::memory_order_relaxed);
            const int finalProg = (overrideProg >= 0) ? overrideProg : midiTrackProgram_[vt];
            tsf_channel_set_presetnumber(synth_, vt, finalProg, isDrum);
            break;
        }
        case TML_CONTROL_CHANGE: {
            // Filtrer Bank Select (CC 0 / CC 32) parasites sur grands conducteurs pour ne pas basculer sur une banque absente
            if (ev.data1 == 0 || ev.data1 == 32) {
                break;
            }
            if (ev.data1 == TML_VOLUME_MSB) {
                midiTrackVolume_[vt] = static_cast<float>(ev.data2) / 127.0f;
                tsf_channel_set_volume(
                    synth_,
                    vt,
                    midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]
                );
            } else if (ev.data1 == TML_EXPRESSION_MSB) {
                midiTrackExpression_[vt] = static_cast<float>(ev.data2) / 127.0f;
                tsf_channel_set_volume(
                    synth_,
                    vt,
                    midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]
                );
            } else {
                tsf_channel_midi_control(synth_, vt, ev.data1, ev.data2);
            }
            break;
        }
        case TML_PITCH_BEND:
            tsf_channel_set_pitchwheel(synth_, vt, ev.pitchBend);
            break;
        case TML_NOTE_ON:
            if (audible) {
                if (ev.data2 > 0) {
                    if (smoothedGain_[vt] > 0.0005f) {
                        tsf_channel_note_on(synth_, vt, ev.data1, static_cast<float>(ev.data2) / 127.0f);
                    }
                } else {
                    tsf_channel_note_off(synth_, vt, ev.data1);
                }
            }
            break;
        case TML_NOTE_OFF:
            if (audible) {
                tsf_channel_note_off(synth_, vt, ev.data1);
            }
            break;
        default:
            break;
    }
}

void OstinatiAudioEngine::syncMetaAtPlayhead() noexcept {
    for (size_t i = eventCursor_; i < song_.events.size() && song_.events[i].timeMs <= playheadMs_ + 1e-6; ++i) {
        const auto& ev = song_.events[i];
        if (ev.type == TML_SET_TEMPO && ev.tempoUsPerQuarter > 0) {
            currentBpm_ = 60000000.0 / static_cast<double>(ev.tempoUsPerQuarter);
        } else if (ev.type == kSmfMetaTimeSignature && ev.data1 >= 1 && ev.data2 >= 1) {
            currentTimeSigNum_ = static_cast<int>(ev.data1);
            currentTimeSigDenom_ = static_cast<int>(ev.data2);
        }
    }
}

double OstinatiAudioEngine::currentBeatIntervalMs() const noexcept {
    const double bpm = std::clamp(currentBpm_, 20.0, 400.0);
    const double denom = static_cast<double>(std::max(1, currentTimeSigDenom_));
    return (60000.0 / bpm) * (4.0 / denom);
}

void OstinatiAudioEngine::processSeek(int64_t targetMs) {
    if (synth_ != nullptr) {
        tsf_note_off_all(synth_);
    }
    playheadMs_ = static_cast<double>(std::max<int64_t>(0, targetMs));
    currentBpm_ = 120.0;
    currentTimeSigNum_ = 4;
    currentTimeSigDenom_ = 4;
    countInBeatsRemaining_ = 0;
    countInBeatIndex_ = 0;
    countInAccumMs_ = 0.0;
    beatAccumMs_ = 0.0;
    beatIndex_ = 0;
    midiTrackVolume_.fill(1.0f);
    midiTrackExpression_.fill(1.0f);
    midiTrackProgram_.fill(0);
    eventCursor_ = 0;
    currentTickDouble_ = 0.0;

    if (synth_ != nullptr) {
        for (int vt = 0; vt < song_.musicalTrackCount && vt < kMaxVirtualTracks; ++vt) {
            const int overrideProg = trackMix_[vt].programOverride.load(std::memory_order_relaxed);
            const int initialProg = (overrideProg >= 0) ? overrideProg : 0;
            tsf_channel_set_presetnumber(synth_, vt, initialProg, song_.trackIsDrum[vt] ? 1 : 0);
            tsf_channel_set_volume(
                synth_,
                vt,
                midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]
            );
        }
    }

    // Fast-forward non-note state (programs, CCs, pitch bends, tempo, time signature) silently to targetMs.
    while (eventCursor_ < song_.events.size() && song_.events[eventCursor_].timeMs < playheadMs_) {
        const auto& ev = song_.events[eventCursor_];
        currentTickDouble_ = static_cast<double>(ev.tick);
        applyMidiEvent(ev, false);
        ++eventCursor_;
    }
    syncMetaAtPlayhead();

    currentTimeMs_.store(static_cast<int64_t>(playheadMs_), std::memory_order_relaxed);
    currentTick_.store(static_cast<int64_t>(currentTickDouble_), std::memory_order_relaxed);
}

void OstinatiAudioEngine::setMetronomeSounds(int accentKey, int beatKey) {
    metronomeAccentKey_.store(accentKey, std::memory_order_relaxed);
    metronomeBeatKey_.store(beatKey, std::memory_order_relaxed);
}

void OstinatiAudioEngine::previewMetronomeSound(int soundKey) {
    pendingPreviewKey_.store(soundKey, std::memory_order_release);
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    ensureStreamStartedLocked();
}

void OstinatiAudioEngine::startStandaloneMetronome(int bpm, int beatsPerBar, int beatUnit, int subdivision, float volume01) {
    updateStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision, volume01);
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    isPlaying_.store(false, std::memory_order_release);
    if (synth_ != nullptr) {
        tsf_note_off_all(synth_);
    }
    standaloneAccumMs_ = 1e9; // fire beat 0 immediately on first callback
    standaloneSubStep_ = 0;
    standaloneFramesRendered_ = 0;
    beatQueueHead_ = 0;
    beatQueueTail_ = 0;
    currentStandaloneBeat_.store(0, std::memory_order_relaxed);
    currentStandaloneSubBeat_.store(0, std::memory_order_relaxed);
    standaloneActive_.store(true, std::memory_order_release);
    ensureStreamStartedLocked();
}

void OstinatiAudioEngine::updateStandaloneMetronome(int bpm, int beatsPerBar, int beatUnit, int subdivision, float volume01) {
    standaloneBpm_.store(std::clamp(bpm, 30, 260), std::memory_order_relaxed);
    standaloneBeatsPerBar_.store(std::clamp(beatsPerBar, 1, kMaxStandaloneBeats), std::memory_order_relaxed);
    standaloneBeatUnit_.store(std::max(1, beatUnit), std::memory_order_relaxed);
    standaloneSubdivision_.store(std::clamp(subdivision, 1, 4), std::memory_order_relaxed);
    standaloneVolume_.store(std::clamp(volume01, 0.0f, 1.0f), std::memory_order_relaxed);
}

void OstinatiAudioEngine::setStandaloneBeatMode(int beatIndex, int mode) {
    if (beatIndex >= 0 && beatIndex < kMaxStandaloneBeats) {
        standaloneBeatModes_[beatIndex].store(std::clamp(mode, 0, 2), std::memory_order_relaxed);
    }
}

void OstinatiAudioEngine::stopStandaloneMetronome() {
    standaloneActive_.store(false, std::memory_order_release);
    currentStandaloneBeat_.store(0, std::memory_order_relaxed);
    currentStandaloneSubBeat_.store(0, std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    if (!isPlaying_.load(std::memory_order_relaxed)) {
        stopStreamLocked();
    }
}

void OstinatiAudioEngine::triggerMetronomeSoundKey(int soundKey, bool accent, float vol) {
    if (vol <= 0.001f) return;
    if (soundKey >= 35 && soundKey <= 81 && synth_ != nullptr) {
        tsf_channel_set_volume(synth_, kMetronomeDrumChannel, std::clamp(vol * 1.15f, 0.0f, 1.25f));
        tsf_channel_note_off(synth_, kMetronomeDrumChannel, soundKey);
        tsf_channel_note_on(synth_, kMetronomeDrumChannel, soundKey, accent ? 0.95f : 0.65f);
    } else {
        clickTotalSamples_ = std::max(1, sampleRate_ / 35);
        clickSamplesRemaining_ = clickTotalSamples_;
        clickPhase_ = 0.0f;
        clickFreqHz_ = accent ? 1320.0f : 880.0f;
        clickAmp_ = vol * (accent ? 0.55f : 0.35f);
    }
}

void OstinatiAudioEngine::triggerMetronomeClick(bool accent, bool forceAudible, float overrideVolume) {
    const float userVol = (overrideVolume >= 0.0f) ? overrideVolume : metronomeVolume_.load(std::memory_order_relaxed);
    const float vol = forceAudible ? std::max(userVol, 0.70f) : userVol;
    if (vol <= 0.001f) return;
    const int key = accent
        ? metronomeAccentKey_.load(std::memory_order_relaxed)
        : metronomeBeatKey_.load(std::memory_order_relaxed);
    triggerMetronomeSoundKey(key, accent, vol);
}

void OstinatiAudioEngine::renderMetronome(float* outInterleaved, int32_t numFrames) {
    if (clickSamplesRemaining_ <= 0) return;
    const float phaseInc = (kTwoPi * clickFreqHz_) / static_cast<float>(sampleRate_);
    for (int32_t i = 0; i < numFrames && clickSamplesRemaining_ > 0; ++i) {
        const float env = static_cast<float>(clickSamplesRemaining_) / static_cast<float>(clickTotalSamples_);
        const float sample = std::sinf(clickPhase_) * env * env * clickAmp_;
        outInterleaved[i * 2] += sample;
        outInterleaved[i * 2 + 1] += sample;
        clickPhase_ += phaseInc;
        --clickSamplesRemaining_;
    }
}

void OstinatiAudioEngine::renderBlock(float* outInterleaved, int32_t numFrames) {
    if (pendingAllNotesOff_.exchange(false, std::memory_order_acq_rel)) {
        if (synth_ != nullptr) {
            tsf_note_off_all(synth_);
        }
    }

    const int64_t seekTarget = pendingSeekMs_.exchange(-1, std::memory_order_acq_rel);
    if (seekTarget >= 0) {
        processSeek(seekTarget);
    }

    // Smooth per-virtual-track mix parameters (~5 ms one-pole anti-click)
    if (synth_ != nullptr) {
        const float blockSec = static_cast<float>(numFrames) / static_cast<float>(sampleRate_);
        const float alpha = 1.0f - std::expf(-blockSec / 0.005f);
        const int activeTrackLimit = std::min(std::max(song_.musicalTrackCount, 1), kMaxVirtualTracks);
        for (int vt = 0; vt < activeTrackLimit; ++vt) {
            auto& mix = trackMix_[vt];
            if (mix.programDirty.exchange(false, std::memory_order_acq_rel)) {
                const int overrideProg = mix.programOverride.load(std::memory_order_relaxed);
                const int prog = (overrideProg >= 0) ? overrideProg : midiTrackProgram_[vt];
                tsf_channel_set_presetnumber(synth_, vt, prog, song_.trackIsDrum[vt] ? 1 : 0);
            }
            if (mix.panDirty.exchange(false, std::memory_order_acq_rel)) {
                const float pan01 = std::clamp((mix.pan.load(std::memory_order_relaxed) + 1.0f) * 0.5f, 0.0f, 1.0f);
                tsf_channel_set_pan(synth_, vt, pan01);
            }
            const float target = mix.muted.load(std::memory_order_relaxed)
                ? 0.0f
                : mix.targetGain.load(std::memory_order_relaxed);
            const float prev = smoothedGain_[vt];
            const float next = prev + alpha * (target - prev);
            if (std::fabs(next - prev) > 0.0005f) {
                smoothedGain_[vt] = next;
                tsf_channel_set_volume(
                    synth_,
                    vt,
                    midiTrackVolume_[vt] * midiTrackExpression_[vt] * next
                );
            }
        }
    }

    const int previewKey = pendingPreviewKey_.exchange(-999, std::memory_order_acq_rel);
    if (previewKey != -999) {
        triggerMetronomeSoundKey(previewKey, true, 0.85f);
    }

    const bool standalone = standaloneActive_.load(std::memory_order_acquire);
    const bool playing = isPlaying_.load(std::memory_order_acquire);
    if (!playing) {
        countInBeatsRemaining_ = 0;
        countInAccumMs_ = 0.0;
    } else if (!song_.events.empty() && pendingCountInArm_.exchange(false, std::memory_order_acq_rel)) {
        syncMetaAtPlayhead();
        const int bars = countInBars_.load(std::memory_order_relaxed);
        if (bars > 0) {
            const int beatsPerBar = std::max(1, currentTimeSigNum_);
            countInBeatsRemaining_ = bars * beatsPerBar;
            countInBeatIndex_ = 0;
            countInAccumMs_ = 0.0;
            triggerMetronomeClick(true, true);
        }
    }

    const float tempo = tempoRatio_.load(std::memory_order_relaxed);
    const int64_t loopStart = loopStartMs_.load(std::memory_order_relaxed);
    const int64_t loopEnd = loopEndMs_.load(std::memory_order_relaxed);
    const int64_t durMs = songDurationMs_.load(std::memory_order_relaxed);

    float localMaxPeak = 0.0f;
    int32_t framesWritten = 0;
    while (framesWritten < numFrames) {
        const int32_t chunkFrames = std::min(kSubBlockFrames, numFrames - framesWritten);
        float* dest = outInterleaved + (framesWritten * kChannelCount);

        if (standalone && !playing) {
            const double chunkMs = (static_cast<double>(chunkFrames) * 1000.0) /
                static_cast<double>(sampleRate_);
            const double bpm = static_cast<double>(std::clamp(standaloneBpm_.load(std::memory_order_relaxed), 30, 260));
            const int beatsPerBar = std::clamp(standaloneBeatsPerBar_.load(std::memory_order_relaxed), 1, kMaxStandaloneBeats);
            const int beatUnit = std::max(1, standaloneBeatUnit_.load(std::memory_order_relaxed));
            const int subDiv = std::clamp(standaloneSubdivision_.load(std::memory_order_relaxed), 1, 4);
            const float vol = standaloneVolume_.load(std::memory_order_relaxed);
            const double beatIntervalMs = (60000.0 / bpm) * (4.0 / static_cast<double>(beatUnit));
            const double subIntervalMs = beatIntervalMs / static_cast<double>(subDiv);

            standaloneAccumMs_ += chunkMs;
            if (standaloneAccumMs_ >= subIntervalMs) {
                if (standaloneAccumMs_ > subIntervalMs * 2.0) {
                    standaloneAccumMs_ = 0.0;
                } else {
                    standaloneAccumMs_ -= subIntervalMs;
                }
                const int totalSubSteps = beatsPerBar * subDiv;
                const int curStep = standaloneSubStep_ % totalSubSteps;
                const int beatIdx = curStep / subDiv;
                const int subIdx = curStep % subDiv;
                const int mode = standaloneBeatModes_[beatIdx].load(std::memory_order_relaxed);
                // Compense la latence réelle du buffer AAudio (ex. ~325 ms) pour que la pastille 1
                // s'allume au moment exact où le son 1 sort du haut-parleur.
                const int64_t delayFrames = (bufferSizeFrames_ > 0) ? static_cast<int64_t>(bufferSizeFrames_) : 0;
                const int nextTail = (beatQueueTail_ + 1) % kBeatQueueCap;
                if (nextTail != beatQueueHead_) {
                    beatDisplayQueue_[beatQueueTail_] = PendingBeatDisplay{
                        standaloneFramesRendered_ + delayFrames,
                        beatIdx,
                        subIdx
                    };
                    beatQueueTail_ = nextTail;
                } else {
                    currentStandaloneBeat_.store(beatIdx, std::memory_order_relaxed);
                    currentStandaloneSubBeat_.store(subIdx, std::memory_order_relaxed);
                }
                if (mode > 0) {
                    if (subIdx == 0) {
                        const bool isAccent = (mode == 2);
                        triggerMetronomeClick(isAccent, false, vol);
                    } else {
                        triggerMetronomeClick(false, false, vol * 0.45f);
                    }
                }
                standaloneSubStep_ = (curStep + 1) % totalSubSteps;
            }
            standaloneFramesRendered_ += chunkFrames;
            while (beatQueueHead_ != beatQueueTail_ &&
                   beatDisplayQueue_[beatQueueHead_].displayAtFrame <= standaloneFramesRendered_) {
                const auto& item = beatDisplayQueue_[beatQueueHead_];
                currentStandaloneBeat_.store(item.beatIdx, std::memory_order_relaxed);
                currentStandaloneSubBeat_.store(item.subIdx, std::memory_order_relaxed);
                beatQueueHead_ = (beatQueueHead_ + 1) % kBeatQueueCap;
            }
        } else if (playing && !song_.events.empty()) {
            const double chunkMs = (static_cast<double>(chunkFrames) * 1000.0) /
                static_cast<double>(sampleRate_) * static_cast<double>(tempo);

            if (countInBeatsRemaining_ > 0) {
                countInAccumMs_ += chunkMs;
                const double beatMs = currentBeatIntervalMs();
                if (countInAccumMs_ >= beatMs) {
                    countInAccumMs_ -= beatMs;
                    --countInBeatsRemaining_;
                    ++countInBeatIndex_;
                    if (countInBeatsRemaining_ > 0) {
                        triggerMetronomeClick(
                            (countInBeatIndex_ % std::max(1, currentTimeSigNum_)) == 0,
                            true
                        );
                    } else {
                        beatAccumMs_ = 0.0;
                        beatIndex_ = 1;
                        triggerMetronomeClick(true, false);
                    }
                }
            } else {
                if (beatIndex_ == 0 && beatAccumMs_ == 0.0) {
                    triggerMetronomeClick(true, false);
                    beatIndex_ = 1;
                }
                const double chunkEndMs = playheadMs_ + chunkMs;

                while (eventCursor_ < song_.events.size() && song_.events[eventCursor_].timeMs <= chunkEndMs) {
                    const auto& ev = song_.events[eventCursor_];
                    currentTickDouble_ = static_cast<double>(ev.tick);
                    applyMidiEvent(ev, true);
                    ++eventCursor_;
                }

                playheadMs_ = chunkEndMs;

                const double beatIntervalMs = currentBeatIntervalMs();
                beatAccumMs_ += chunkMs;
                if (beatAccumMs_ >= beatIntervalMs) {
                    beatAccumMs_ -= beatIntervalMs;
                    triggerMetronomeClick((beatIndex_ % std::max(1, currentTimeSigNum_)) == 0, false);
                    ++beatIndex_;
                }

                if (loopStart >= 0 && loopEnd > loopStart && playheadMs_ >= static_cast<double>(loopEnd)) {
                    processSeek(loopStart);
                } else if (durMs > 0 && playheadMs_ >= static_cast<double>(durMs) + 1200.0) {
                    isPlaying_.store(false, std::memory_order_release);
                    if (synth_ != nullptr) {
                        tsf_note_off_all(synth_);
                    }
                }

                currentTick_.store(static_cast<int64_t>(currentTickDouble_), std::memory_order_relaxed);
            }
        }

        std::memset(scratchBuffer_.data(), 0, static_cast<size_t>(chunkFrames) * kChannelCount * sizeof(float));
        if (synth_ != nullptr) {
            tsf_render_float(synth_, scratchBuffer_.data(), chunkFrames, 0);
        }
        renderMetronome(scratchBuffer_.data(), chunkFrames);

        const int32_t sampleCount = chunkFrames * kChannelCount;
        for (int32_t i = 0; i < sampleCount; ++i) {
            const float raw = scratchBuffer_[i];
            const float absRaw = std::fabs(raw);
            if (absRaw > localMaxPeak) localMaxPeak = absRaw;
            dest[i] = softClipTransparent(raw);
        }

        framesWritten += chunkFrames;
    }

    // Compensate real AAudio output latency with EMA smoothing so cursor matches audio heard
    // at the speaker without jumping back to buffer fallback on pause/resume or Bluetooth hiccups.
    if (playing && sampleRate_ > 0) {
        if (countInBeatsRemaining_ > 0) {
            currentTimeMs_.store(static_cast<int64_t>(std::llround(playheadMs_)), std::memory_order_relaxed);
        } else {
            const double bufferFallbackMs =
                (static_cast<double>(bufferSizeFrames_) * 1000.0) / static_cast<double>(sampleRate_);
            bool hasEstimate = hasValidLatencyEstimate_.load(std::memory_order_relaxed);
            if (!hasEstimate) {
                smoothedLatencyMs_ = bufferFallbackMs;
            }
            if (stream_ != nullptr) {
                int64_t presentedFrames = 0;
                int64_t presentedTimeNs = 0;
                if (AAudioStream_getTimestamp(stream_, CLOCK_MONOTONIC, &presentedFrames, &presentedTimeNs) == AAUDIO_OK &&
                    presentedFrames > 0) {
                    struct timespec ts {};
                    if (clock_gettime(CLOCK_MONOTONIC, &ts) == 0) {
                        const int64_t nowNs = static_cast<int64_t>(ts.tv_sec) * 1000000000LL + ts.tv_nsec;
                        const double elapsedSec = std::clamp(static_cast<double>(nowNs - presentedTimeNs) / 1e9, 0.0, 0.5);
                        const double estPresented = static_cast<double>(presentedFrames) + elapsedSec * static_cast<double>(sampleRate_);
                        const double written = static_cast<double>(AAudioStream_getFramesWritten(stream_));
                        const double maxInFlight = static_cast<double>(sampleRate_) * 0.5;
                        const double inFlight = std::clamp(written - estPresented, 0.0, maxInFlight);
                        const double measuredLatencyMs = (inFlight * 1000.0) / static_cast<double>(sampleRate_);
                        if (!hasEstimate) {
                            smoothedLatencyMs_ = measuredLatencyMs;
                            hasValidLatencyEstimate_.store(true, std::memory_order_relaxed);
                        } else {
                            constexpr double kLatencyAlpha = 0.12;
                            smoothedLatencyMs_ += kLatencyAlpha * (measuredLatencyMs - smoothedLatencyMs_);
                        }
                    }
                }
            }
            const double heardMs = std::max(0.0, playheadMs_ - smoothedLatencyMs_ * static_cast<double>(tempo));
            currentTimeMs_.store(static_cast<int64_t>(std::llround(heardMs)), std::memory_order_relaxed);
            outputLatencyMs_.store(static_cast<int32_t>(std::llround(smoothedLatencyMs_)), std::memory_order_relaxed);
        }
    }

    if (localMaxPeak > 0.0f) {
        recordPeak(localMaxPeak);
    }
    if (synth_ != nullptr) {
        activeVoices_.store(tsf_active_voice_count(synth_), std::memory_order_relaxed);
    }
}

}  // namespace ostinati
