// upstream_loader.h — optional, dlopen()-based bridge to the full emulator core.
//
// This is the piece that lets you keep the real Daedalus / FEX / shadps4 runtime
// completely separate from this APK. Drop `libgow3_upstream.so` (or set
// GOW3_UPSTREAM_LIB) and every call is transparently forwarded.
//
// Expected upstream C ABI:
//   const char* gow3_upstream_version(void);
//   int  gow3_upstream_init(const char* gameDir, const char* cfg, const char* log);
//   int  gow3_upstream_run(void);
//   void gow3_upstream_pause(void);
//   void gow3_upstream_resume(void);
//   void gow3_upstream_stop(void);
//   void gow3_upstream_set_overlay(int enabled);
//
// Optional (loaded if present, silently skipped otherwise):
//   void gow3_upstream_set_pad(int buttons, float lx, float ly, float rx, float ry);
#pragma once

#include "gow3_core.h"

#include <dlfcn.h>

#include <cstdlib>
#include <string>
#include <vector>

#define GOW3_SHIM_VERSION "3.0.1"

namespace gow3 {

/// Owns the dlopen handle and the resolved function pointers.
///
/// Move-only: the destructor closes the handle, so copying is forbidden but
/// moving is supported (needed for the by-value return in `Load()`).
class UpstreamRuntime {
public:
    using VersionFn = const char* (*)();
    using InitFn = int (*)(const char*, const char*, const char*);
    using RunFn = int (*)();
    using VoidFn = void (*)();
    using OverlayFn = void (*)(int);
    using PadFn = void (*)(int, float, float, float, float);

    UpstreamRuntime() = default;

    ~UpstreamRuntime() { Close(); }

    UpstreamRuntime(const UpstreamRuntime&) = delete;
    UpstreamRuntime& operator=(const UpstreamRuntime&) = delete;

    UpstreamRuntime(UpstreamRuntime&& other) noexcept { Adopt(other); }

    UpstreamRuntime& operator=(UpstreamRuntime&& other) noexcept {
        if (this != &other) {
            Close();
            Adopt(other);
        }
        return *this;
    }

    /// Probes the candidate paths and returns the first working runtime.
    /// Returns an unloaded instance (isLoaded() == false) when none is found.
    static UpstreamRuntime Load() {
        UpstreamRuntime runtime;

        // Candidate paths, in priority order.
        std::vector<std::string> candidates;
        if (const char* fromEnv = std::getenv("GOW3_UPSTREAM_LIB")) {
            candidates.emplace_back(fromEnv);
        }
        candidates.emplace_back("libgow3_upstream.so");
        candidates.emplace_back("/data/local/tmp/libgow3_upstream.so");

        for (const std::string& path : candidates) {
            void* handle = ::dlopen(path.c_str(), RTLD_NOW | RTLD_LOCAL);
            if (handle == nullptr) continue;

            runtime.handle_ = handle;
            runtime.version_ = reinterpret_cast<VersionFn>(
                ::dlsym(handle, "gow3_upstream_version"));
            runtime.init_ = reinterpret_cast<InitFn>(::dlsym(handle, "gow3_upstream_init"));
            runtime.run_ = reinterpret_cast<RunFn>(::dlsym(handle, "gow3_upstream_run"));
            runtime.pause_ = reinterpret_cast<VoidFn>(::dlsym(handle, "gow3_upstream_pause"));
            runtime.resume_ = reinterpret_cast<VoidFn>(::dlsym(handle, "gow3_upstream_resume"));
            runtime.stop_ = reinterpret_cast<VoidFn>(::dlsym(handle, "gow3_upstream_stop"));
            runtime.overlay_ = reinterpret_cast<OverlayFn>(
                ::dlsym(handle, "gow3_upstream_set_overlay"));
            // Optional: only a real core that consumes pad input exports this.
            runtime.pad_ = reinterpret_cast<PadFn>(::dlsym(handle, "gow3_upstream_set_pad"));

            // init + run are the only mandatory entry points.
            if (runtime.init_ != nullptr && runtime.run_ != nullptr) {
                LOGI("upstream runtime loaded from %s", path.c_str());
                return runtime;
            }

            LOGW("upstream %s missing required symbols; ignoring", path.c_str());
            runtime.Close();
        }

        LOGI("no upstream runtime found — shim runs standalone");
        return runtime;
    }

    bool isLoaded() const { return handle_ != nullptr; }

    /// True only when the loaded core accepts pad state.
    bool acceptsPad() const { return pad_ != nullptr; }

    const char* version() const { return version_ != nullptr ? version_() : nullptr; }

    int init(const char* gameDir, const char* cfg, const char* log) const {
        return init_ != nullptr ? init_(gameDir, cfg, log) : -1;
    }

    int run() const { return run_ != nullptr ? run_() : -1; }

    void pause() const { if (pause_ != nullptr) pause_(); }
    void resume() const { if (resume_ != nullptr) resume_(); }
    void stop() const { if (stop_ != nullptr) stop_(); }
    void setOverlay(bool enabled) const { if (overlay_ != nullptr) overlay_(enabled ? 1 : 0); }

    /// Forwards a pad frame to the core. A no-op when the core has no pad hook.
    void setPad(const PadState& pad) const {
        if (pad_ != nullptr) {
            pad_(pad.buttons, pad.leftX, pad.leftY, pad.rightX, pad.rightY);
        }
    }

private:
    /// Takes ownership of [other]'s handle and function pointers.
    void Adopt(UpstreamRuntime& other) noexcept {
        handle_ = other.handle_;
        version_ = other.version_;
        init_ = other.init_;
        run_ = other.run_;
        pause_ = other.pause_;
        resume_ = other.resume_;
        stop_ = other.stop_;
        overlay_ = other.overlay_;
        pad_ = other.pad_;

        other.handle_ = nullptr;
        other.version_ = nullptr;
        other.init_ = nullptr;
        other.run_ = nullptr;
        other.pause_ = nullptr;
        other.resume_ = nullptr;
        other.stop_ = nullptr;
        other.overlay_ = nullptr;
        other.pad_ = nullptr;
    }

    /// Releases the handle and clears every pointer. Safe to call repeatedly.
    void Close() noexcept {
        if (handle_ != nullptr) {
            ::dlclose(handle_);
        }
        handle_ = nullptr;
        version_ = nullptr;
        init_ = nullptr;
        run_ = nullptr;
        pause_ = nullptr;
        resume_ = nullptr;
        stop_ = nullptr;
        overlay_ = nullptr;
        pad_ = nullptr;
    }

    void* handle_ = nullptr;
    VersionFn version_ = nullptr;
    InitFn init_ = nullptr;
    RunFn run_ = nullptr;
    VoidFn pause_ = nullptr;
    VoidFn resume_ = nullptr;
    VoidFn stop_ = nullptr;
    OverlayFn overlay_ = nullptr;
    PadFn pad_ = nullptr;
};

}  // namespace gow3
