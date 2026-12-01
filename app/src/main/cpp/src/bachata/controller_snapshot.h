// bachata/controller_snapshot.h — one pad frame exchanged with the core.
//
// Mirrors Platform::Bachata::ControllerSnapshot from shadps4-arm64. The wire
// form is a single line:
//
//   "BACHATA/1 INPUT <slot> <sequence> <buttons-hex> <lx> <ly> <rx> <ry> <lt> <rt>"
//
// Axis values are 0..255 with 128 as centre; triggers are 0..255.
#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace gow3::bachata {

struct ControllerSnapshot {
    int slot = 0;
    std::uint64_t sequence = 0;
    std::uint64_t buttons = 0;
    int leftX = 128;
    int leftY = 128;
    int rightX = 128;
    int rightY = 128;
    int leftTrigger = 0;
    int rightTrigger = 0;

    /// Serializes the snapshot into a single line (no trailing newline).
    std::string Serialize() const;

    /// Parses a line previously produced by [Serialize]. Returns std::nullopt on
    /// any malformed input so callers can simply drop the frame.
    static std::optional<ControllerSnapshot> Parse(std::string_view line);
};

}  // namespace gow3::bachata
