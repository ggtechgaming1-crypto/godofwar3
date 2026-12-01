// gow3_core.h — shared declarations for the GoW3 Nexus native shim.
#pragma once

#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>

#include <atomic>
#include <cstdint>
#include <string>

#define GOW3_TAG "Gow3Nexus/Core"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, GOW3_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, GOW3_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, GOW3_TAG, __VA_ARGS__)

#if defined(GOW3_EXPORTS)
#define GOW3_API __attribute__((visibility("default")))
#else
#define GOW3_API
#endif

namespace gow3 {

// ---------------------------------------------------------------- game probe

struct GameInfo {
    bool valid = false;
    std::string title;
    std::string titleId;
    std::string reason;
    bool hasPs3Game = false;
    bool hasEbOot = false;
    bool hasDiscSfb = false;
    bool hasUsrDir = false;
};

/// Inspects a game directory the same way the Kotlin launcher does, natively.
GameInfo ProbeGameDir(const std::string& path);

// ------------------------------------------------------------ surface render

/// Owns an ANativeWindow and blits a branded diagnostic frame into it.
class SurfaceRenderer {
public:
    SurfaceRenderer();
    ~SurfaceRenderer();

    SurfaceRenderer(const SurfaceRenderer&) = delete;
    SurfaceRenderer& operator=(const SurfaceRenderer&) = delete;

    /// Acquires the window and configures its buffer geometry.
    bool Attach(ANativeWindow* window, int width, int height);

    /// Reconfigures geometry after a rotation or window resize.
    void Resize(int width, int height);

    /// Releases the window reference. Safe to call repeatedly.
    void Detach();

    /// Draws one frame. Returns false when no window is attached.
    bool Render(const GameInfo* info, bool overlay, float fps);

private:
    ANativeWindow* window_ = nullptr;
    int width_ = 0;
    int height_ = 0;
    int32_t format_ = WINDOW_FORMAT_RGBA_8888;
    std::atomic<bool> attached_{false};
};

}  // namespace gow3
