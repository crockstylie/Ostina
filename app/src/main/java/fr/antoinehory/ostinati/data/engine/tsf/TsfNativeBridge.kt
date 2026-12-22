package fr.antoinehory.ostinati.data.engine.tsf

/**
 * Pont JNI minimal vers `libostinati_audio.so` (TinySoundFont `tsf.h` + parseur SMF `MTrk`
 * + AAudio C++17 aligné 16 Ko Google Play — ADR-015).
 *
 * Isolé dans `data/engine/tsf/` conformément à la règle d'or de découplage (ADR-002).
 * Convention strictement **0-based** pour `trackIndex` (`0 .. trackCount - 1`).
 */
internal object TsfNativeBridge {

    val isAvailable: Boolean = try {
        System.loadLibrary("ostinati_audio")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    external fun nativeCreate(): Long
    external fun nativeRelease(handle: Long)
    external fun nativeLoadSoundFont(handle: Long, data: ByteArray): Boolean
    external fun nativeLoadMidi(handle: Long, data: ByteArray): Boolean
    external fun nativePlay(handle: Long)
    external fun nativePause(handle: Long)
    external fun nativeStop(handle: Long)
    external fun nativeSeekToTimeMs(handle: Long, timeMs: Long)
    external fun nativeSeekToTick(handle: Long, tick: Long)
    external fun nativeSetTempoRatio(handle: Long, ratio: Float)
    external fun nativeSetMetronomeVolume(handle: Long, volume01: Float)
    external fun nativeSetCountInBars(handle: Long, bars: Int)
    external fun nativeSetLoopTimeMs(handle: Long, startMs: Long, endMs: Long)
    external fun nativeClearLoop(handle: Long)
    external fun nativeSetTrackMix(
        handle: Long,
        trackIndex: Int,
        linearGain: Float,
        muted: Boolean,
        pan: Float,
        programOverride: Int
    )
    external fun nativeGetCurrentTimeMs(handle: Long): Long
    external fun nativeGetCurrentTick(handle: Long): Long
    external fun nativeGetDurationMs(handle: Long): Long
    external fun nativeGetDurationTicks(handle: Long): Long
    external fun nativeGetTrackCount(handle: Long): Int
    external fun nativeGetTrackNames(handle: Long): Array<String>
    external fun nativeGetTrackIsDrum(handle: Long): BooleanArray
    external fun nativeConsumeMaxPeakBeforeLimiter(handle: Long): Float
    external fun nativeGetActiveVoices(handle: Long): Int
    external fun nativeGetXRunCount(handle: Long): Int
    external fun nativeGetOutputLatencyMs(handle: Long): Int
    external fun nativeIsPlaying(handle: Long): Boolean
    external fun nativeSetMetronomeSounds(handle: Long, accentKey: Int, beatKey: Int)
    external fun nativePreviewMetronomeSound(handle: Long, soundKey: Int)
    external fun nativeStartStandaloneMetronome(
        handle: Long,
        bpm: Int,
        beatsPerBar: Int,
        beatUnit: Int,
        subdivision: Int,
        volume01: Float
    )
    external fun nativeUpdateStandaloneMetronome(
        handle: Long,
        bpm: Int,
        beatsPerBar: Int,
        beatUnit: Int,
        subdivision: Int,
        volume01: Float
    )
    external fun nativeSetStandaloneBeatMode(handle: Long, beatIndex: Int, mode: Int)
    external fun nativeStopStandaloneMetronome(handle: Long)
    external fun nativeIsStandaloneMetronomeRunning(handle: Long): Boolean
    external fun nativeGetCurrentStandaloneBeat(handle: Long): Int
    external fun nativeGetCurrentStandaloneSubBeat(handle: Long): Int
}
