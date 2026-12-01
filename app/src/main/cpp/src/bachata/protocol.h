// bachata/protocol.h — Bachata-S4 style AF_UNIX runtime protocol.
//
// Mirror of zenithblue-oss/shadps4-arm64 runtime/vortek-protocol semantics:
// the emulator core connects to the Android app over an AF_UNIX SOCK_STREAM
// socket, performs a binary handshake, then exchanges line-oriented text frames:
//
//   server -> client : "BACHATA/1 INPUT  ..."  (input snapshots)
//   client -> server : "BACHATA/1 EVENT  ..."  (lifecycle / status)
//
// Wire order after connect:
//   1. Client sends HEADER_SIZE(8) + HandshakeRequest{protocolVersion, features}
//      requestCode = RequestCodeHandshake(3), requestLength = sizeof(HandshakeRequest)
//   2. Server replies HEADER_SIZE(8) + HandshakeResponse{status, serverVersion, features}
//   3. Both sides switch to the line protocol described above.
//
// All integers are little-endian.
#pragma once

#include <cstdint>

namespace gow3::bachata {

/// Every binary message is prefixed by an 8-byte header: code + length.
constexpr std::uint32_t HeaderSize = 8;
constexpr std::uint32_t RequestCodeHandshake = 3;
constexpr std::uint32_t ProtocolVersion = 1;

/// Line protocol markers.
constexpr const char* InputPrefix = "BACHATA/1 INPUT ";
constexpr const char* EventPrefix = "BACHATA/1 EVENT ";
constexpr const char* HelloToken = "BACHATA/1 HELLO";

/// Capability bits advertised during the handshake.
enum class Feature : std::uint32_t {
    None = 0,
    Input = 1u << 0,
    Audio = 1u << 1,
    SharedMemory = 1u << 2,
    X11 = 1u << 3,
    /// Every capability this build understands.
    All = (1u << 0) | (1u << 1) | (1u << 2) | (1u << 3),
};

/// Client handshake payload (little-endian on the wire).
#pragma pack(push, 1)
struct HandshakeRequest {
    std::uint32_t protocolVersion;
    std::uint32_t features;
};

struct HandshakeResponse {
    std::uint32_t status;        // 0 == accepted
    std::uint32_t serverVersion; // ProtocolVersion
    std::uint32_t features;      // Feature mask the server provides
};
#pragma pack(pop)

/// Lifecycle event codes, carried in "BACHATA/1 EVENT <code> <text>".
enum class EventCode : std::uint32_t {
    Hello = 0,
    Starting = 1,
    Running = 2,
    Paused = 3,
    Stopped = 4,
    Error = 5,
};

}  // namespace gow3::bachata
