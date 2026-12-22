#include <jni.h>
#include "ostina_audio_engine.h"

namespace {
ostina::OstinaAudioEngine* fromHandle(jlong handle) {
    return reinterpret_cast<ostina::OstinaAudioEngine*>(handle);
}
}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeCreate(JNIEnv*, jobject) {
    auto* engine = new ostina::OstinaAudioEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeRelease(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    if (engine != nullptr) {
        engine->release();
        delete engine;
    }
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeLoadSoundFont(
    JNIEnv* env, jobject, jlong handle, jbyteArray data
) {
    auto* engine = fromHandle(handle);
    if (engine == nullptr || data == nullptr) return JNI_FALSE;
    const jsize len = env->GetArrayLength(data);
    jbyte* ptr = env->GetByteArrayElements(data, nullptr);
    if (ptr == nullptr) return JNI_FALSE;
    const bool ok = engine->loadSoundFont(reinterpret_cast<const uint8_t*>(ptr), static_cast<int>(len));
    env->ReleaseByteArrayElements(data, ptr, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeLoadMidi(
    JNIEnv* env, jobject, jlong handle, jbyteArray data
) {
    auto* engine = fromHandle(handle);
    if (engine == nullptr || data == nullptr) return JNI_FALSE;
    const jsize len = env->GetArrayLength(data);
    jbyte* ptr = env->GetByteArrayElements(data, nullptr);
    if (ptr == nullptr) return JNI_FALSE;
    const bool ok = engine->loadMidi(reinterpret_cast<const uint8_t*>(ptr), static_cast<int>(len));
    env->ReleaseByteArrayElements(data, ptr, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativePlay(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->play();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativePause(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->pause();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeStop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->stop();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSeekToTimeMs(
    JNIEnv*, jobject, jlong handle, jlong timeMs
) {
    if (auto* engine = fromHandle(handle)) engine->seekToTimeMs(static_cast<int64_t>(timeMs));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSeekToTick(
    JNIEnv*, jobject, jlong handle, jlong tick
) {
    if (auto* engine = fromHandle(handle)) engine->seekToTick(static_cast<int64_t>(tick));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSetTempoRatio(
    JNIEnv*, jobject, jlong handle, jfloat ratio
) {
    if (auto* engine = fromHandle(handle)) engine->setTempoRatio(ratio);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSetMetronomeVolume(
    JNIEnv*, jobject, jlong handle, jfloat volume01
) {
    if (auto* engine = fromHandle(handle)) engine->setMetronomeVolume(volume01);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSetCountInBars(
    JNIEnv*, jobject, jlong handle, jint bars
) {
    if (auto* engine = fromHandle(handle)) engine->setCountInBars(bars);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSetLoopTimeMs(
    JNIEnv*, jobject, jlong handle, jlong startMs, jlong endMs
) {
    if (auto* engine = fromHandle(handle)) engine->setLoopTimeMs(static_cast<int64_t>(startMs), static_cast<int64_t>(endMs));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeClearLoop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->clearLoop();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeSetTrackMix(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jfloat linearGain, jboolean muted, jfloat pan, jint programOverride
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setTrackMix(trackIndex, linearGain, muted == JNI_TRUE, pan, programOverride);
    }
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetCurrentTimeMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getCurrentTimeMs()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetCurrentTick(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getCurrentTick()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetDurationMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getDurationMs()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetDurationTicks(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getDurationTicks()) : 0L;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetTrackCount(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getMusicalTrackCount()) : 0;
}

JNIEXPORT jfloat JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeConsumeMaxPeakBeforeLimiter(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jfloat>(engine->consumeMaxPeakBeforeLimiter()) : 0.0f;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetActiveVoices(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getActiveVoices()) : 0;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetXRunCount(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getXRunCount()) : 0;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeGetOutputLatencyMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getOutputLatencyMs()) : 0;
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostina_data_engine_tsf_TsfNativeBridge_nativeIsPlaying(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return (engine != nullptr && engine->isPlaying()) ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
