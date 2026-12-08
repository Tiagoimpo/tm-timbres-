#include <jni.h>
#include <memory>
#include <string>
#include "TmTimbresEngine.h"

namespace {
std::unique_ptr<TmTimbresEngine> gEngine;

std::string jstringToStdString(JNIEnv* env, jstring jStr) {
    if (!jStr) return "";
    const char* chars = env->GetStringUTFChars(jStr, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jStr, chars);
    return out;
}
} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStartAudio(JNIEnv* /*env*/, jobject /*thiz*/) {
    if (!gEngine) {
        gEngine = std::make_unique<TmTimbresEngine>();
    }
    return gEngine->startAudio() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeStopAudio(JNIEnv* /*env*/, jobject /*thiz*/) {
    if (gEngine) {
        gEngine->stopAudio();
    }
}

JNIEXPORT jboolean JNICALL
Java_com_tmtimbres_app_MainActivity_nativeLoadSoundFont(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring path
) {
    if (!gEngine) {
        gEngine = std::make_unique<TmTimbresEngine>();
    }
    const std::string cppPath = jstringToStdString(env, path);
    if (cppPath.empty()) return JNI_FALSE;
    return gEngine->loadSoundFontFromPath(cppPath) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetPresetCount(JNIEnv* /*env*/, jobject /*thiz*/) {
    if (!gEngine) return 0;
    return gEngine->getPresetCount();
}

JNIEXPORT jstring JNICALL
Java_com_tmtimbres_app_MainActivity_nativeGetPresetName(
    JNIEnv* env,
    jobject /*thiz*/,
    jint index
) {
    if (!gEngine) return env->NewStringUTF("");
    const std::string name = gEngine->getPresetName(index);
    return env->NewStringUTF(name.c_str());
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOn(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint key,
    jfloat velocity
) {
    if (gEngine) {
        gEngine->noteOn(key, velocity);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeNoteOff(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint key
) {
    if (gEngine) {
        gEngine->noteOff(key);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetMainPreset(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint presetIndex
) {
    if (gEngine) {
        gEngine->setMainPreset(presetIndex);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetLayerConfig(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint layerIndex,
    jboolean enabled,
    jint presetIndex,
    jint minKey,
    jint maxKey,
    jint octaveOffset,
    jfloat volume01
) {
    if (gEngine) {
        LayerParams params{};
        params.layerIndex = layerIndex;
        params.enabled = (enabled == JNI_TRUE);
        params.presetIndex = presetIndex;
        params.minKey = minKey;
        params.maxKey = maxKey;
        params.octaveOffset = octaveOffset;
        params.volume01 = volume01;
        gEngine->setLayerConfig(params);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetPitchBend(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint pitchWheel14Bit
) {
    if (gEngine) {
        gEngine->setPitchBend(pitchWheel14Bit);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetSustain(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean down
) {
    if (gEngine) {
        gEngine->setSustain(down == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeSetMasterGain(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jfloat gain
) {
    if (gEngine) {
        gEngine->setMasterGain(gain);
    }
}

JNIEXPORT void JNICALL
Java_com_tmtimbres_app_MainActivity_nativeAllNotesOff(JNIEnv* /*env*/, jobject /*thiz*/) {
    if (gEngine) {
        gEngine->allNotesOff();
    }
}

} // extern "C"
