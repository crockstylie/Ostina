#include <jni.h>
#include "ostinati_audio_engine.h"

namespace {
ostinati::OstinatiAudioEngine* fromHandle(jlong handle) {
    return reinterpret_cast<ostinati::OstinatiAudioEngine*>(handle);
}
}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeCreate(JNIEnv*, jobject) {
    auto* engine = new ostinati::OstinatiAudioEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeRelease(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    if (engine != nullptr) {
        engine->release();
        delete engine;
    }
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeLoadSoundFont(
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
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeLoadMidi(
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
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativePlay(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->play();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativePause(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->pause();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeStop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->stop();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSeekToTimeMs(
    JNIEnv*, jobject, jlong handle, jlong timeMs
) {
    if (auto* engine = fromHandle(handle)) engine->seekToTimeMs(static_cast<int64_t>(timeMs));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSeekToTick(
    JNIEnv*, jobject, jlong handle, jlong tick
) {
    if (auto* engine = fromHandle(handle)) engine->seekToTick(static_cast<int64_t>(tick));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetTempoRatio(
    JNIEnv*, jobject, jlong handle, jfloat ratio
) {
    if (auto* engine = fromHandle(handle)) engine->setTempoRatio(ratio);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetMetronomeVolume(
    JNIEnv*, jobject, jlong handle, jfloat volume01
) {
    if (auto* engine = fromHandle(handle)) engine->setMetronomeVolume(volume01);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetCountInBars(
    JNIEnv*, jobject, jlong handle, jint bars
) {
    if (auto* engine = fromHandle(handle)) engine->setCountInBars(bars);
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetLoopTimeMs(
    JNIEnv*, jobject, jlong handle, jlong startMs, jlong endMs
) {
    if (auto* engine = fromHandle(handle)) engine->setLoopTimeMs(static_cast<int64_t>(startMs), static_cast<int64_t>(endMs));
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeClearLoop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->clearLoop();
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetTrackMix(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jfloat linearGain, jboolean muted, jfloat pan, jint programOverride
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setTrackMix(trackIndex, linearGain, muted == JNI_TRUE, pan, programOverride);
    }
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetCurrentTimeMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getCurrentTimeMs()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetCurrentTick(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getCurrentTick()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetDurationMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getDurationMs()) : 0L;
}

JNIEXPORT jlong JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetDurationTicks(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jlong>(engine->getDurationTicks()) : 0L;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetTrackCount(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getMusicalTrackCount()) : 0;
}

JNIEXPORT jobjectArray JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetTrackNames(JNIEnv* env, jobject, jlong handle) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) return nullptr;
    auto* engine = fromHandle(handle);
    if (engine == nullptr) {
        return env->NewObjectArray(0, stringClass, env->NewStringUTF(""));
    }
    const int count = engine->getMusicalTrackCount();
    jobjectArray arr = env->NewObjectArray(count, stringClass, nullptr);
    if (arr == nullptr) return nullptr;
    for (int i = 0; i < count; ++i) {
        const std::string name = engine->getMusicalTrackName(i);
        jstring jname = env->NewStringUTF(name.c_str());
        env->SetObjectArrayElement(arr, i, jname);
        env->DeleteLocalRef(jname);
    }
    return arr;
}

JNIEXPORT jbooleanArray JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetTrackIsDrum(JNIEnv* env, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    const int count = (engine != nullptr) ? engine->getMusicalTrackCount() : 0;
    jbooleanArray arr = env->NewBooleanArray(count);
    if (arr == nullptr) return nullptr;
    if (engine != nullptr && count > 0) {
        jboolean tmp[ostinati::kMaxVirtualTracks];
        const int safeCount = std::min(count, ostinati::kMaxVirtualTracks);
        for (int i = 0; i < safeCount; ++i) {
            tmp[i] = engine->isMusicalTrackDrum(i) ? JNI_TRUE : JNI_FALSE;
        }
        env->SetBooleanArrayRegion(arr, 0, safeCount, tmp);
    }
    return arr;
}

JNIEXPORT jfloat JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeConsumeMaxPeakBeforeLimiter(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jfloat>(engine->consumeMaxPeakBeforeLimiter()) : 0.0f;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetActiveVoices(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getActiveVoices()) : 0;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetXRunCount(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getXRunCount()) : 0;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetOutputLatencyMs(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getOutputLatencyMs()) : 0;
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeIsPlaying(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return (engine != nullptr && engine->isPlaying()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetMetronomeSounds(
    JNIEnv*, jobject, jlong handle, jint accentKey, jint beatKey
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setMetronomeSounds(static_cast<int>(accentKey), static_cast<int>(beatKey));
    }
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativePreviewMetronomeSound(
    JNIEnv*, jobject, jlong handle, jint soundKey
) {
    if (auto* engine = fromHandle(handle)) {
        engine->previewMetronomeSound(static_cast<int>(soundKey));
    }
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeStartStandaloneMetronome(
    JNIEnv*, jobject, jlong handle, jint bpm, jint beatsPerBar, jint beatUnit, jint subdivision, jfloat volume01
) {
    if (auto* engine = fromHandle(handle)) {
        engine->startStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision, volume01);
    }
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeUpdateStandaloneMetronome(
    JNIEnv*, jobject, jlong handle, jint bpm, jint beatsPerBar, jint beatUnit, jint subdivision, jfloat volume01
) {
    if (auto* engine = fromHandle(handle)) {
        engine->updateStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision, volume01);
    }
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeSetStandaloneBeatMode(
    JNIEnv*, jobject, jlong handle, jint beatIndex, jint mode
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setStandaloneBeatMode(beatIndex, mode);
    }
}

JNIEXPORT void JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeStopStandaloneMetronome(
    JNIEnv*, jobject, jlong handle
) {
    if (auto* engine = fromHandle(handle)) {
        engine->stopStandaloneMetronome();
    }
}

JNIEXPORT jboolean JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeIsStandaloneMetronomeRunning(
    JNIEnv*, jobject, jlong handle
) {
    auto* engine = fromHandle(handle);
    return (engine != nullptr && engine->isStandaloneMetronomeRunning()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetCurrentStandaloneBeat(
    JNIEnv*, jobject, jlong handle
) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getCurrentStandaloneBeat()) : 0;
}

JNIEXPORT jint JNICALL
Java_fr_antoinehory_ostinati_data_engine_tsf_TsfNativeBridge_nativeGetCurrentStandaloneSubBeat(
    JNIEnv*, jobject, jlong handle
) {
    auto* engine = fromHandle(handle);
    return engine != nullptr ? static_cast<jint>(engine->getCurrentStandaloneSubBeat()) : 0;
}

}  // extern "C"
