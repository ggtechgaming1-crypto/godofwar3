// jni_shim.cpp — JNI entry points for com.gow3.nexus.nativebridge.NativeBridge.
//
// Dual-mode design (see CMakeLists.txt):
//   * UPSTREAM MODE — a sibling shared object exposes the real runtime symbols;
//     we dlopen it and forward every call. No Kotlin/Java change is needed.
//   * STUB MODE     — no upstream library. We probe the dump, render a real
//     ANativeWindow frame, expose pause/resume/overlay, and keep the app fully
//     interactive. Nothing crashes on a missing core.
#include "gow3_core.h"
#include "upstream_loader.h"

#include <android/native_window_jni.h>

#include <dlfcn.h>

#include <chrono>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <string>
#include <thread>

namespace gow3 {

// Session state. File-scope in this translation unit only; every JNI entry point
// below lives here, so no locking is needed beyond the atomics.
SurfaceRenderer g_renderer;
GameInfo g_info;
std::atomic<bool> g_running{false};
std::atomic<bool> g_paused{false};
std::atomic<bool> g_overlay{false};
std::string g_gameDir;
std::string g_logPath;
FILE* g_logFile = nullptr;

namespace {

/// Writes a line to logcat and, when open, to the session log file.
void LogLine(const char* fmt, ...) {
    char buffer[1024];
    va_list args;
    va_start(args, fmt);
    const int written = std::vsnprintf(buffer, sizeof(buffer), fmt, args);
    va_end(args);

    if (written > 0) LOGI("%s", buffer);
    if (g_logFile != nullptr) {
        std::fprintf(g_logFile, "%s\n", buffer);
        std::fflush(g_logFile);
    }
}

/// Renders frames on a background thread while the session is active.
void RenderLoop() {
    using clock = std::chrono::steady_clock;
    auto last = clock::now();
    float fps = 0.0f;

    while (g_running.load(std::memory_order_acquire)) {
        if (!g_paused.load(std::memory_order_acquire)) {
            if (!g_renderer.Render(&g_info, g_overlay.load(std::memory_order_relaxed), fps)) {
                std::this_thread::sleep_for(std::chrono::milliseconds(16));
            }

            const auto now = clock::now();
            const float delta = std::chrono::duration<float>(now - last).count();
            if (delta > 0.0f) fps = 1.0f / delta;
            last = now;
        } else {
            std::this_thread::sleep_for(std::chrono::milliseconds(32));
        }

        // ~60 Hz ceiling; the surface is not self-vsynced.
        std::this_thread::sleep_for(std::chrono::milliseconds(16));
    }
}

std::string JStringToStd(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

/// Resolves the upstream runtime once, on first use.
UpstreamRuntime& Runtime() {
    static UpstreamRuntime runtime = UpstreamRuntime::Load();
    return runtime;
}

}  // namespace
}  // namespace gow3

// =============================================================================
// JNI surface — names must match `NativeBridge.kt` exactly.
// =============================================================================

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeVersion(JNIEnv* env, jobject /*this*/) {
    auto& runtime = gow3::Runtime();
    const char* version = runtime.isLoaded() ? runtime.version() : nullptr;
    if (version == nullptr) {
        version = "nexus-shim " GOW3_SHIM_VERSION;
    }
    return env->NewStringUTF(version);
}

JNIEXPORT jint JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeInit(JNIEnv* env, jobject /*this*/,
                                                         jstring gameDir, jstring configPath,
                                                         jstring logPath) {
    using namespace gow3;

    g_gameDir = JStringToStd(env, gameDir);
    const std::string resolvedConfig = JStringToStd(env, configPath);
    g_logPath = JStringToStd(env, logPath);

    if (g_logFile != nullptr) {
        std::fclose(g_logFile);
        g_logFile = nullptr;
    }
    if (!g_logPath.empty()) {
        g_logFile = std::fopen(g_logPath.c_str(), "a");
    }

    LogLine("=== GoW3 Nexus core init ===");
    LogLine("game dir : %s", g_gameDir.c_str());
    LogLine("config   : %s", resolvedConfig.c_str());

    g_info = ProbeGameDir(g_gameDir);
    if (!g_info.valid) {
        LogLine("probe FAILED: %s", g_info.reason.c_str());
        return -1;
    }
    LogLine("probe OK  : %s (%s)", g_info.title.c_str(), g_info.titleId.c_str());

    auto& runtime = Runtime();
    if (runtime.isLoaded()) {
        const char* version = runtime.version();
        LogLine("upstream core detected: %s", version != nullptr ? version : "unknown");
        const int rc = runtime.init(g_gameDir.c_str(), resolvedConfig.c_str(), g_logPath.c_str());
        LogLine("upstream init returned %d", rc);
        return rc;
    }

    LogLine("no upstream core — running stub renderer");
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeRun(JNIEnv* /*env*/, jobject /*this*/) {
    using namespace gow3;

    if (!g_info.valid) return -1;

    g_running.store(true, std::memory_order_release);
    g_paused.store(false, std::memory_order_release);

    auto& runtime = Runtime();
    if (runtime.isLoaded()) {
        const int rc = runtime.run();
        g_running.store(false, std::memory_order_release);
        return rc;
    }

    std::thread loop(RenderLoop);
    // A stub session stays alive until the user exits; the surface holds the frame.
    while (g_running.load(std::memory_order_acquire)) {
        std::this_thread::sleep_for(std::chrono::milliseconds(100));
    }
    if (loop.joinable()) loop.join();

    if (g_logFile != nullptr) {
        std::fclose(g_logFile);
        g_logFile = nullptr;
    }
    return 0;
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativePause(JNIEnv* /*env*/, jobject /*this*/) {
    gow3::g_paused.store(true, std::memory_order_release);
    auto& runtime = gow3::Runtime();
    if (runtime.isLoaded()) runtime.pause();
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeResume(JNIEnv* /*env*/, jobject /*this*/) {
    gow3::g_paused.store(false, std::memory_order_release);
    auto& runtime = gow3::Runtime();
    if (runtime.isLoaded()) runtime.resume();
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeStop(JNIEnv* /*env*/, jobject /*this*/) {
    gow3::g_running.store(false, std::memory_order_release);
    auto& runtime = gow3::Runtime();
    if (runtime.isLoaded()) runtime.stop();
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSetOverlay(JNIEnv* /*env*/, jobject /*this*/,
                                                               jint enabled) {
    gow3::g_overlay.store(enabled != 0, std::memory_order_release);
    auto& runtime = gow3::Runtime();
    if (runtime.isLoaded()) runtime.setOverlay(enabled != 0);
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceCreated(JNIEnv* env, jobject /*this*/,
                                                                   jobject surface, jint width,
                                                                   jint height) {
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) {
        LOGE("ANativeWindow_fromSurface returned null");
        return;
    }
    gow3::g_renderer.Attach(window, width, height);
    ANativeWindow_release(window);  // the renderer keeps its own reference
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceChanged(JNIEnv* /*env*/,
                                                                   jobject /*this*/, jint width,
                                                                   jint height) {
    gow3::g_renderer.Resize(width, height);
}

JNIEXPORT void JNICALL
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceDestroyed(JNIEnv* /*env*/,
                                                                     jobject /*this*/) {
    gow3::g_renderer.Detach();
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    LOGI("gow3_core JNI_OnLoad (shim %s)", GOW3_SHIM_VERSION);
    return JNI_VERSION_1_6;
}

}  // extern "C"
