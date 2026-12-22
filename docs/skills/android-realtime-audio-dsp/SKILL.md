---
name: android-realtime-audio-dsp
description: >-
  Real-time native C/C++17 audio synthesis and DSP on Android using AAudio,
  TinySoundFont (tsf.h), TinyMidiLoader (tml.h), SoundFonts (.sf2), and JNI.
  Activate before writing, modifying, or auditing any native audio engine,
  CMakeLists.txt, JNI bridge, SoundFont loader, acoustic mixer, or audio
  lifecycle / AudioFocus code.
---

# Android Real-Time Audio & DSP (AAudio + TinySoundFont + TinyMidiLoader)

Apply these invariants whenever touching C/C++17 audio code, `CMakeLists.txt`, `ScoreAudioEngine`, `SoundFontStorage`, or audio lifecycle management.

## 1. AAudio Stream Configuration & Lifecycle

- **Performance mode for score playback:** Always use `AAUDIO_PERFORMANCE_MODE_NONE` (never `LOW_LATENCY`). Sheet music playback does not need <10 ms round-trip latency, whereas `LOW_LATENCY` triggers XRuns on emulators and busy devices.
- **Buffer sizing:** Set `AAudioStream_setBufferSizeInFrames(stream, framesPerBurst * 4)` clamped to `AAudioStream_getBufferCapacityInFrames(stream)`.
- **Real sample rate:** Always query `const int32_t actualSampleRate = AAudioStream_getSampleRate(stream);` after opening the stream and pass `actualSampleRate` to `tsf_set_output(...)` and the clock integrator. Never hardcode `48000` in DSP math.
- **Lazy stream lifecycle (music stand battery):** Start the AAudio stream only on `play()`. Stop/close it on `stop()`, `ON_STOP`, or after a short release tail on `pause()` — never leave a 48 kHz callback spinning at idle.
- **Disconnect recovery:** Handle `AAUDIO_ERROR_DISCONNECTED` off the real-time thread by reopening the stream and restoring playback state (headset/Bluetooth switch).
- **Android AudioFocus & Noisy:** Request `AUDIOFOCUS_GAIN` on `play()`; pause cleanly on permanent/transient focus loss and on `AudioManager.ACTION_AUDIO_BECOMING_NOISY` (headset unplugged).

## 2. Real-Time Callback Hygiene (Zero Glitch)

Inside `AAudioStream_dataCallback`:

- **Hard RT bans:** Zero heap allocations (`new`, `malloc`, `std::vector` growth), zero blocking locks (`std::mutex`, `std::condition_variable`), zero JNI calls, zero file I/O, and zero `__android_log_print`.
- **Exact stereo interleaved layout:** Verify `AAUDIO_FORMAT_PCM_FLOAT` and `channelCount == 2`. Zero-fill the output buffer (`std::memset(out, 0, numFrames * 2 * sizeof(float))`) at callback start.
- **Sub-block MIDI pointer math:** When splitting a callback between `tml_message` events, advance the output pointer by **`framesToRender * 2`** (2 floats per stereo frame) — never by `framesToRender`.
- **Compiler & Google Play 16 KB ELF alignment (`CMakeLists.txt`):**
  - Use `-O3` and **do NOT use `-ffast-math`** (breaks NaN/denormal guards in limiters and filters).
  - Always pass `-Wl,-z,max-page-size=16384` in linker flags.
  - Verify Release `.so` alignment (`0x4000` on all `LOAD` segments across `arm64-v8a`, `armeabi-v7a`, `x86_64`) via `llvm-readelf -l`.

## 3. Sample-Accurate Master Clock & Latency Compensation

- **Audio is the sole master clock:** Never drive playback timing from Compose or a Kotlin `delay` loop.
- **Double-precision accumulation:** Advance musical time in `double`:
  ```cpp
  musicalTimeMs_ += (static_cast<double>(frames) * 1000.0 / actualSampleRate_) * tempoRatio_;
  ```
  Never use integer division `(frames * 1000) / sampleRate` per callback (causes cumulative drift).
- **Lock-free publication:** Publish current time (`currentTimeMsAtomic`) via `std::atomic<int64_t>` / `AtomicLong` (`memory_order_relaxed` / `release`).
- **Speaker latency compensation:** Subtract estimated output pipeline latency (`bufferSizeFrames * 1000.0 / actualSampleRate` or `AAudioStream_getTimestamp` delta, clamped `>= 0`) from the time reported to the UI cursor so visuals match audible output.
- **Clean seek (`seekToTimeMs`):** Rewind MIDI cursor and replay non-note state events silently (`ProgramChange`, `ControlChange`, `PitchBend`, tempo) up to the target timestamp before resuming audio.

## 4. Gain Staging, Polyphony Cap & Acoustic Mixer

- **Headroom in TinySoundFont:** Initialize with generous polyphonic headroom:
  ```cpp
  tsf_set_output(tsf_, TSF_STEREO_INTERLEAVED, actualSampleRate_, -15.0f);
  tsf_set_max_voices(tsf_, 64);
  ```
  Never run `global_gain_db = 0.0f` on multi-part scores.
- **Transparent threshold soft-clipper:** Keep the master output 100% linear while `|x| <= 0.75f`; apply smooth saturation only in `(0.75f, 0.98f]` (never wrap the entire signal in raw `tanhf(x)`).
- **Track-based virtual channels (1 `MTrk` -> 1 virtual `tsf` channel):**
  - Standard SMF MIDI caps at 16 channels; `tsf_channel_init` supports arbitrary virtual channels (`0..63+`).
  - Preserve the source `MTrk` index during MIDI loading (ignoring meta-only `MTrk 0` in SMF Type 1 so no phantom track appears).
  - Pre-allocate virtual channels off the RT thread in `loadMidi`, preserving `isDrum = (origMidiChannel == 9)` and wiring `tsf_channel_set_pan`.
  - Lock strict 0-based track indexing across Kotlin and C++.
- **Logarithmic faders & 1-tap Focus energy compensation:**
  - Map UI slider `s in [0, 1]` via `-48.0 * (1.0 - s)` dB (`s <= 0.001f -> 0.0f`).
  - In Focus mode on track `k` with `N` active background tracks and `focusDuckDb` (default `-14 dB`), set track `k` to `1.0` (`0 dB`) and scale each background track by:
    $$g_{\text{eff}, i} = g_{\text{user}, i} \cdot \frac{10^{\text{focusDuckDb}/20}}{\sqrt{\max(1, N)}}$$

## 5. SoundFont (`.sf2`) Safety & Verification Protocol

- **Validation on `Dispatchers.IO`:** Before copying or loading any user `.sf2` via SAF, verify the 12-byte RIFF header (`bytes[0..3] == "RIFF"` and `bytes[8..11] == "sfbk"`) and enforce a safe size guard.
- **Lock-free diagnostics (`OstinatiAudioDiag`):** Track `maxPeakBeforeLimiter`, `activeVoices` (`tsf_active_voice_count`), and `xRunCount` (`AAudioStream_getXRunCount`) in atomics and log once per second off the RT thread during debug verification.
  - Healthy targets on dense polyphonic scores: `maxPeakBeforeLimiter <= 0.80` and `xRunCount == 0`.
- **Emulator caveat:** Android AVD audio virtualization introduces host jitter and crackling. Never tune DSP or judge sound quality solely on AVD; verify with `OstinatiAudioDiag`, offline PCM/WAV rendering, and a physical Android device.
