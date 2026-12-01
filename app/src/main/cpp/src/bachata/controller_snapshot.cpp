// bachata/controller_snapshot.cpp
#include "bachata/controller_snapshot.h"

#include <array>
#include <charconv>
#include <sstream>

#include "bachata/protocol.h"

namespace gow3::bachata {
namespace {

/// A snapshot line carries exactly these nine fields after the prefix:
///   slot sequence buttons lx ly rx ry lt rt
constexpr std::size_t FieldCount = 9;

std::string_view StripPrefix(std::string_view line) {
    const std::string_view prefix{InputPrefix};
    if (line.size() >= prefix.size() && line.substr(0, prefix.size()) == prefix) {
        return line.substr(prefix.size());
    }
    return {};
}

bool ParseInt(std::string_view text, int& out) {
    if (text.empty()) return false;
    const auto [end, error] = std::from_chars(text.data(), text.data() + text.size(), out);
    return error == std::errc{} && end == text.data() + text.size();
}

bool ParseU64(std::string_view text, std::uint64_t& out, int base) {
    if (text.empty()) return false;
    const auto [end, error] = std::from_chars(text.data(), text.data() + text.size(), out, base);
    return error == std::errc{} && end == text.data() + text.size();
}

}  // namespace

std::string ControllerSnapshot::Serialize() const {
    std::ostringstream os;
    os << InputPrefix << slot << ' ' << sequence << " 0x" << std::hex << buttons << std::dec << ' '
       << leftX << ' ' << leftY << ' ' << rightX << ' ' << rightY << ' ' << leftTrigger << ' '
       << rightTrigger;
    return os.str();
}

std::optional<ControllerSnapshot> ControllerSnapshot::Parse(std::string_view line) {
    line = StripPrefix(line);
    if (line.empty()) {
        return std::nullopt;
    }

    std::array<std::string_view, FieldCount> fields{};
    std::size_t count = 0;
    std::size_t start = 0;
    while (count < fields.size()) {
        const std::size_t space = line.find(' ', start);
        const std::size_t end = space == std::string_view::npos ? line.size() : space;
        fields[count++] = line.substr(start, end - start);
        if (space == std::string_view::npos) break;
        start = space + 1;
        // Collapse any accidental double spaces so frames stay robust.
        while (start < line.size() && line[start] == ' ') ++start;
    }
    if (count < fields.size()) {
        return std::nullopt;
    }

    ControllerSnapshot snapshot;
    std::uint64_t buttons = 0;
    if (!ParseInt(fields[0], snapshot.slot)) return std::nullopt;
    if (!ParseU64(fields[1], snapshot.sequence, 10)) return std::nullopt;

    const std::string_view buttonText =
        fields[2].size() > 2 && fields[2].substr(0, 2) == "0x" ? fields[2].substr(2) : fields[2];
    if (!ParseU64(buttonText, buttons, 16)) return std::nullopt;
    snapshot.buttons = buttons;

    if (!ParseInt(fields[3], snapshot.leftX)) return std::nullopt;
    if (!ParseInt(fields[4], snapshot.leftY)) return std::nullopt;
    if (!ParseInt(fields[5], snapshot.rightX)) return std::nullopt;
    if (!ParseInt(fields[6], snapshot.rightY)) return std::nullopt;
    if (!ParseInt(fields[7], snapshot.leftTrigger)) return std::nullopt;
    if (!ParseInt(fields[8], snapshot.rightTrigger)) return std::nullopt;

    return snapshot;
}

}  // namespace gow3::bachata
