// surface_renderer.cpp — real ANativeWindow rendering so the app shows something
// even when the upstream emulator core is absent. Draws a branded boot frame
// (gradient + ember horizon + state ticks), which doubles as the diagnostics view.
#include "gow3_core.h"

#include <android/native_window_jni.h>

#include <algorithm>
#include <cmath>
#include <cstring>
#include <vector>

namespace gow3 {

namespace {

constexpr uint32_t kOpaque = 0xFF000000u;

inline uint32_t PackRgb(uint8_t r, uint8_t g, uint8_t b) {
    return kOpaque | (static_cast<uint32_t>(r) << 16) | (static_cast<uint32_t>(g) << 8) |
           static_cast<uint32_t>(b);
}

inline uint8_t ChanR(uint32_t c) { return static_cast<uint8_t>((c >> 16) & 0xFF); }
inline uint8_t ChanG(uint32_t c) { return static_cast<uint8_t>((c >> 8) & 0xFF); }
inline uint8_t ChanB(uint32_t c) { return static_cast<uint8_t>(c & 0xFF); }

/// Draws the branded frame into a tightly packed RGBA8888 buffer.
void DrawBrandFrame(uint32_t* pixels, int width, int height, const GameInfo* info, bool overlay,
                    float fps) {
    if (pixels == nullptr || width <= 0 || height <= 0) return;

    // 1) Vertical gradient: obsidian -> ember-tinted dark.
    for (int y = 0; y < height; ++y) {
        const float t = height > 1 ? static_cast<float>(y) / static_cast<float>(height - 1) : 0.0f;
        const uint8_t r = static_cast<uint8_t>(11.0f + t * 48.0f);
        const uint8_t g = static_cast<uint8_t>(12.0f + t * 16.0f);
        const uint8_t b = static_cast<uint8_t>(16.0f + t * 22.0f);
        std::fill_n(pixels + static_cast<size_t>(y) * static_cast<size_t>(width),
                    static_cast<size_t>(width), PackRgb(r, g, b));
    }

    // 2) Ember horizon band, two thirds down.
    const int band = static_cast<int>(static_cast<float>(height) * 0.66f);
    const int thickness = height / 90 + 2;
    for (int y = band - thickness; y <= band + thickness; ++y) {
        if (y < 0 || y >= height) continue;
        const float falloff =
            1.0f - std::fabs(static_cast<float>(y - band)) / static_cast<float>(thickness + 1);
        const uint8_t emberR = static_cast<uint8_t>(200.0f * falloff);
        const uint8_t emberG = static_cast<uint8_t>(86.0f * falloff);
        const uint8_t emberB = static_cast<uint8_t>(43.0f * falloff);
        uint32_t* row = pixels + static_cast<size_t>(y) * static_cast<size_t>(width);
        for (int x = 0; x < width; ++x) {
            const uint32_t base = row[x];
            const uint8_t dstR = ChanR(base);
            const uint8_t dstG = ChanG(base);
            const uint8_t dstB = ChanB(base);
            row[x] = PackRgb(
                static_cast<uint8_t>(dstR + (emberR > dstR ? (emberR - dstR) / 2 : 0)),
                static_cast<uint8_t>(dstG + (emberG > dstG ? (emberG - dstG) / 2 : 0)),
                static_cast<uint8_t>(dstB + (emberB > dstB ? (emberB - dstB) / 2 : 0)));
        }
    }

    // 3) Centered HUD slab — readable state indicator without a font atlas.
    const int barH = height / 9;
    const int barW = static_cast<int>(static_cast<float>(width) * 0.62f);
    const int barX = (width - barW) / 2;
    const int barY = height / 2 - barH / 2;
    constexpr uint8_t kMix = 0x28;
    for (int y = barY; y < barY + barH && y < height; ++y) {
        if (y < 0) continue;
        uint32_t* row = pixels + static_cast<size_t>(y) * static_cast<size_t>(width);
        for (int x = barX; x < barX + barW && x < width; ++x) {
            if (x < 0) continue;
            const uint32_t base = row[x];
            const uint8_t dstR = ChanR(base);
            const uint8_t dstG = ChanG(base);
            const uint8_t dstB = ChanB(base);
            row[x] = PackRgb(
                static_cast<uint8_t>((dstR * (255 - kMix) + 226 * kMix) / 255),
                static_cast<uint8_t>((dstG * (255 - kMix) + 110 * kMix) / 255),
                static_cast<uint8_t>((dstB * (255 - kMix) + 70 * kMix) / 255));
        }
    }

    // 4) State ticks: green when the dump validated, red otherwise.
    const bool valid = info != nullptr && info->valid;
    const uint8_t onR = valid ? 76 : 214;
    const uint8_t onG = valid ? 175 : 69;
    const uint8_t onB = valid ? 125 : 69;
    const int tick = width / 40 > 2 ? width / 40 : 3;
    const int litTicks = valid ? 4 : 1;
    for (int i = 0; i < 4; ++i) {
        const int tx = barX + 8 + i * (tick + 6);
        const int ty = barY + barH - tick - 8;
        const uint32_t colour = i < litTicks ? PackRgb(onR, onG, onB) : PackRgb(0x40, 0x40, 0x40);
        for (int y = ty; y < ty + tick && y < height; ++y) {
            if (y < 0) continue;
            uint32_t* row = pixels + static_cast<size_t>(y) * static_cast<size_t>(width);
            for (int x = tx; x < tx + tick && x < width; ++x) {
                if (x < 0) continue;
                row[x] = colour;
            }
        }
    }

    // 5) Overlay marker: gold strip along the bottom edge.
    if (overlay) {
        const int stripY = height - (height / 60 + 2);
        for (int y = stripY > 0 ? stripY : 0; y < height; ++y) {
            std::fill_n(pixels + static_cast<size_t>(y) * static_cast<size_t>(width),
                        static_cast<size_t>(width), PackRgb(0xD9, 0xA9, 0x4C));
        }
    }
    (void)fps;
}

}  // namespace

SurfaceRenderer::SurfaceRenderer() = default;

SurfaceRenderer::~SurfaceRenderer() {
    Detach();
}

bool SurfaceRenderer::Attach(ANativeWindow* window, int width, int height) {
    if (window == nullptr) return false;

    Detach();
    window_ = window;
    width_ = width > 0 ? width : ANativeWindow_getWidth(window);
    height_ = height > 0 ? height : ANativeWindow_getHeight(window);
    if (width_ <= 0) width_ = 1;
    if (height_ <= 0) height_ = 1;

    ANativeWindow_acquire(window_);
    ANativeWindow_setBuffersGeometry(window_, width_, height_, format_);
    attached_.store(true, std::memory_order_release);
    LOGI("surface attached %dx%d", width_, height_);
    return true;
}

void SurfaceRenderer::Resize(int width, int height) {
    if (!attached_.load(std::memory_order_acquire) || window_ == nullptr) return;
    width_ = width > 0 ? width : width_;
    height_ = height > 0 ? height : height_;
    ANativeWindow_setBuffersGeometry(window_, width_, height_, format_);
    LOGI("surface resized %dx%d", width_, height_);
}

void SurfaceRenderer::Detach() {
    if (!attached_.exchange(false, std::memory_order_acq_rel)) {
        window_ = nullptr;
        return;
    }
    if (window_ != nullptr) {
        ANativeWindow_release(window_);
        LOGI("surface detached");
    }
    window_ = nullptr;
    width_ = 0;
    height_ = 0;
}

bool SurfaceRenderer::Render(const GameInfo* info, bool overlay, float fps) {
    if (!attached_.load(std::memory_order_acquire) || window_ == nullptr) return false;
    if (width_ <= 0 || height_ <= 0) return false;

    ANativeWindow_Buffer buffer{};
    if (ANativeWindow_lock(window_, &buffer, nullptr) != 0) {
        LOGW("ANativeWindow_lock failed");
        return false;
    }

    uint32_t* pixels = static_cast<uint32_t*>(buffer.bits);
    if (pixels == nullptr || buffer.stride <= 0 || buffer.height <= 0) {
        ANativeWindow_unlockAndPost(window_);
        return false;
    }

    const int rows = height_ < buffer.height ? height_ : buffer.height;

    if (buffer.stride == width_) {
        // Stride matches: render in place, clamped to the mapped rows.
        DrawBrandFrame(pixels, width_, rows, info, overlay, fps);
    } else {
        // Stride differs: render tightly, then copy row by row so we never write
        // past the mapped region.
        std::vector<uint32_t> scratch(static_cast<size_t>(width_) * static_cast<size_t>(rows));
        DrawBrandFrame(scratch.data(), width_, rows, info, overlay, fps);
        for (int y = 0; y < rows; ++y) {
            std::memcpy(pixels + static_cast<size_t>(y) * static_cast<size_t>(buffer.stride),
                        scratch.data() + static_cast<size_t>(y) * static_cast<size_t>(width_),
                        static_cast<size_t>(width_) * sizeof(uint32_t));
        }
    }

    ANativeWindow_unlockAndPost(window_);
    return true;
}

}  // namespace gow3