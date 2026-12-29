// Java owns synchronization. Every native entry accessing these tables is a private
// static synchronized method on TinyAsrNative. A model cannot be freed under a session.
#include <jni.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>
#include <time.h>
#include "tinyasr.h"
#if defined(__arm__) && defined(__ANDROID__)
#include <sys/auxv.h>
#include <asm/hwcap.h>
#endif

enum { MAX_MODELS = 4, MAX_SESSIONS = 4, MAX_SAMPLES = 16000, MAX_JSON = 1048576 };
typedef struct {
    tinyasr_models *data;
    jlong id;
    unsigned users;
    bool retired;
} Model;
typedef struct {
    tinyasr_session *data;
    Model *model;
    jlong id;
    bool finished;
} Session;

static Model models[MAX_MODELS];
static Session sessions[MAX_SESSIONS];
static jlong next_id = 1;
// Shared only while holding the class monitor. Flat, reusable buffers avoid pinning
// Java audio memory during inference or allocating large arrays on the Android stack.
static jshort pcm[MAX_SAMPLES];
static float samples[MAX_SAMPLES];

static void erase(void *p, size_t n) {
    volatile unsigned char *data = p;
    while (n--) *data++ = 0;
}

static void fail(JNIEnv *env, const char *reason) {
    if ((*env)->ExceptionCheck(env)) return;
    jclass type = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (type) (*env)->ThrowNew(env, type, reason);
}

static bool read_string(JNIEnv *env, jbyteArray src, char *dst, size_t capacity) {
    jsize size = src ? (*env)->GetArrayLength(env, src) : 0;
    if (size <= 0 || (size_t)size >= capacity) {
        fail(env, "Invalid speech parameter length");
        return false;
    }
    (*env)->GetByteArrayRegion(env, src, 0, size, (jbyte *)dst);
    if ((*env)->ExceptionCheck(env)) return false;
    if (memchr(dst, 0, (size_t)size)) {
        fail(env, "Invalid speech parameter");
        return false;
    }
    dst[size] = 0;
    return true;
}

// Copy before releasing the monitor. Another push or free invalidates this pointer.
static jbyteArray copy_events(JNIEnv *env, const char *events) {
    size_t n = events ? strnlen(events, MAX_JSON + 1u) : 0;
    if (!n || n > MAX_JSON) {
        fail(env, "Invalid speech result");
        return NULL;
    }
    jbyteArray result = (*env)->NewByteArray(env, (jsize)n);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)n, (const jbyte *)events);
    return result;
}

static Model *find_model(JNIEnv *env, jlong id) {
    for (int i = 0; i < MAX_MODELS; ++i)
        if (id > 0 && models[i].id == id && !models[i].retired) return &models[i];
    fail(env, "Speech model closed");
    return NULL;
}

static Session *find_session(JNIEnv *env, jlong id) {
    for (int i = 0; i < MAX_SESSIONS; ++i)
        if (id > 0 && sessions[i].id == id && !sessions[i].finished) return &sessions[i];
    fail(env, "Speech session closed");
    return NULL;
}

static jint version(JNIEnv *env, jclass self) {
    return (jint)tinyasr_version();
}

static jlong load(JNIEnv *env, jclass self, jbyteArray path, jbyteArray vad, jint threads) {
    char asr_path[4096], vad_path[4096];
    if (!read_string(env, path, asr_path, sizeof asr_path) ||
        !read_string(env, vad, vad_path, sizeof vad_path)) return 0;
    if (threads < 1 || threads > 4 || tinyasr_version() != 10) {
        fail(env, "Invalid speech runtime configuration");
        return 0;
    }
    for (int i = 0; i < MAX_MODELS && next_id < INT64_MAX; ++i) {
        Model *model = &models[i];
        if (model->data) continue;
        // Keep paths and the native parser's error details out of Java logs.
        model->data = tinyasr_load_file(asr_path, vad_path, NULL, 0);
        if (!model->data) {
            fail(env, "Offline speech files could not be loaded");
            return 0;
        }
        tinyasr_set_threads(model->data, (uint32_t)threads);
        model->id = next_id++;
        return model->id;
    }
    fail(env, "Too many speech models");
    return 0;
}

static jint chunk_ms(JNIEnv *env, jclass self, jlong id) {
    Model *model = find_model(env, id);
    return model ? (jint)tinyasr_chunk_ms(model->data) : 0;
}

static jobjectArray languages(JNIEnv *env, jclass self, jlong id) {
    Model *model = find_model(env, id);
    if (!model) return NULL;
    uint32_t count = tinyasr_lang_count(model->data);
    if (!count || count > 256) {
        fail(env, "Invalid speech language count");
        return NULL;
    }
    jclass str = (*env)->FindClass(env, "java/lang/String");
    if (!str) return NULL;
    jobjectArray result = (*env)->NewObjectArray(env, (jsize)count, str, NULL);
    if (!result) return NULL;
    for (uint32_t i = 0; i < count; ++i) {
        const char *code = tinyasr_lang(model->data, i);
        // The only Modified UTF-8 call is for validated ASCII language identifiers.
        if (!code || !*code || strlen(code) > 31 ||
            code[strspn(code, "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_")]) {
            fail(env, "Invalid speech language code");
            return NULL;
        }
        jstring value = (*env)->NewStringUTF(env, code);
        if (!value) return NULL;
        (*env)->SetObjectArrayElement(env, result, (jsize)i, value);
        (*env)->DeleteLocalRef(env, value);
        if ((*env)->ExceptionCheck(env)) return NULL;
    }
    return result;
}

static double seconds(void) {
    struct timespec now;
    return clock_gettime(CLOCK_MONOTONIC, &now) == 0 ? now.tv_sec + now.tv_nsec * 1e-9 : 0.0;
}

static jlong session(JNIEnv *env, jclass self, jlong id, jbyteArray lang, jint beam, jboolean low_cpu) {
    Model *model = find_model(env, id);
    char code[32];
    if (!model || !read_string(env, lang, code, sizeof code)) return 0;
    if (beam < 0 || beam > 8 || strchr(code, ',')) {
        fail(env, "Invalid speech configuration");
        return 0;
    }
    for (int i = 0; i < MAX_SESSIONS && next_id < INT64_MAX; ++i) {
        Session *s = &sessions[i];
        if (s->data) continue;
        s->data = tinyasr_session_new(model->data, code, seconds, (uint32_t)beam, low_cpu, NULL, 0);
        if (!s->data) {
            fail(env, "Speech language unavailable");
            return 0;
        }
        s->model = model;
        ++model->users;
        s->id = next_id++;
        return s->id;
    }
    fail(env, "Too many speech sessions");
    return 0;
}

static void context(JNIEnv *env, jclass self, jlong id, jbyteArray title) {
    Session *s = find_session(env, id);
    char text[1025];
    if (!s || (title && !read_string(env, title, text, sizeof text))) return;
    tinyasr_session_set_context(s->data, title ? text : NULL, NULL, NULL, 0);
    erase(text, sizeof text);
}

static jbyteArray push(JNIEnv *env, jclass self, jlong id, jshortArray audio, jint count) {
    Session *s = find_session(env, id);
    if (!s) return NULL;
    if (!audio || count <= 0 || count > MAX_SAMPLES || count > (*env)->GetArrayLength(env, audio)) {
        fail(env, "Invalid PCM block");
        return NULL;
    }
    (*env)->GetShortArrayRegion(env, audio, 0, count, pcm);
    if ((*env)->ExceptionCheck(env)) {
        erase(pcm, sizeof pcm);
        return NULL;
    }
    for (int i = 0; i < count; ++i) samples[i] = (float)pcm[i] / 32768.0f;
    const char *events = tinyasr_session_push(s->data, samples, (size_t)count);
    erase(pcm, (size_t)count * sizeof *pcm);
    erase(samples, (size_t)count * sizeof *samples);
    return copy_events(env, events);
}

static jbyteArray finish(JNIEnv *env, jclass self, jlong id) {
    Session *s = find_session(env, id);
    if (!s) return NULL;
    s->finished = true;
    return copy_events(env, tinyasr_session_finish(s->data));
}

static void release_if_unused(Model *model) {
    if (model->retired && !model->users) {
        tinyasr_free(model->data);
        *model = (Model){0};
    }
}

static void free_model(JNIEnv *env, jclass self, jlong id) {
    for (int i = 0; i < MAX_MODELS; ++i) {
        if (id <= 0 || models[i].id != id) continue;
        models[i].retired = true;
        release_if_unused(&models[i]);
        return;
    }
}

static void free_session(JNIEnv *env, jclass self, jlong id) {
    for (int i = 0; i < MAX_SESSIONS; ++i) {
        Session *s = &sessions[i];
        if (id <= 0 || s->id != id) continue;
        Model *model = s->model;
        tinyasr_session_free(s->data);
        *s = (Session){0};
        --model->users;
        release_if_unused(model);
        return;
    }
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
#if defined(__arm__) && defined(__ANDROID__)
    // This target contains mandatory NEON assembly. Never enter Rust on incompatible CPUs.
    if (!(getauxval(AT_HWCAP) & HWCAP_NEON)) return JNI_ERR;
#endif
    static const JNINativeMethod methods[] = {
        {"nVersion", "()I", (void *)version},
        {"nLoad", "([B[BI)J", (void *)load},
        {"nLanguages", "(J)[Ljava/lang/String;", (void *)languages},
        {"nChunkMs", "(J)I", (void *)chunk_ms},
        {"nSession", "(J[BIZ)J", (void *)session},
        {"nContext", "(J[B)V", (void *)context},
        {"nPush", "(J[SI)[B", (void *)push},
        {"nFinish", "(J)[B", (void *)finish},
        {"nFreeSession", "(J)V", (void *)free_session},
        {"nFreeModel", "(J)V", (void *)free_model},
    };
    JNIEnv *env = NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass cls = (*env)->FindClass(env, "com/newtube/mobile/ui/hable/TinyAsrNative");
    if (!cls || (*env)->RegisterNatives(env, cls, methods, sizeof methods / sizeof methods[0]) != JNI_OK)
        return JNI_ERR;
    return JNI_VERSION_1_6;
}
