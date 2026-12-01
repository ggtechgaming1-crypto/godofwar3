// bachata/runtime_transport.cpp
#include "bachata/runtime_transport.h"

#include <android/log.h>

#include <cerrno>
#include <cstddef>
#include <cstring>
#include <string>

#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

#include "bachata/protocol.h"

namespace gow3::bachata {
namespace {

constexpr const char* Tag = "Gow3Nexus/Runtime";

// Reads exactly `size` bytes into `out`. Returns false on EOF/error.
bool ReadFull(int fd, void* out, std::size_t size) {
    auto* bytes = static_cast<std::uint8_t*>(out);
    std::size_t done = 0;
    while (done < size) {
        const ssize_t n = ::read(fd, bytes + done, size - done);
        if (n <= 0) {
            return false;
        }
        done += static_cast<std::size_t>(n);
    }
    return true;
}

bool WriteFull(int fd, const void* data, std::size_t size) {
    const auto* bytes = static_cast<const std::uint8_t*>(data);
    std::size_t done = 0;
    while (done < size) {
        const ssize_t n = ::write(fd, bytes + done, size - done);
        if (n <= 0) {
            return false;
        }
        done += static_cast<std::size_t>(n);
    }
    return true;
}

std::uint32_t ReadLe32(const std::uint8_t* p) {
    return static_cast<std::uint32_t>(p[0]) | (static_cast<std::uint32_t>(p[1]) << 8) |
           (static_cast<std::uint32_t>(p[2]) << 16) | (static_cast<std::uint32_t>(p[3]) << 24);
}

void WriteLe32(std::uint8_t* p, std::uint32_t v) {
    p[0] = static_cast<std::uint8_t>(v & 0xff);
    p[1] = static_cast<std::uint8_t>((v >> 8) & 0xff);
    p[2] = static_cast<std::uint8_t>((v >> 16) & 0xff);
    p[3] = static_cast<std::uint8_t>((v >> 24) & 0xff);
}

}  // namespace

RuntimeServer::RuntimeServer() = default;

RuntimeServer::~RuntimeServer() {
    Stop();
}

bool RuntimeServer::Start(std::string name, InputCallback onInput) {
    if (running_.load()) {
        return true;
    }
    name_ = std::move(name);
    onInput_ = std::move(onInput);

    const int fd = ::socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (fd < 0) {
        __android_log_print(ANDROID_LOG_ERROR, Tag, "socket() failed: %s", std::strerror(errno));
        return false;
    }

    sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    // Abstract namespace: sun_path[0] == '\0', name follows.
    if (name_.size() + 1 > sizeof(addr.sun_path)) {
        __android_log_print(ANDROID_LOG_ERROR, Tag, "socket name too long");
        ::close(fd);
        return false;
    }
    addr.sun_path[0] = '\0';
    std::memcpy(addr.sun_path + 1, name_.data(), name_.size());

    const socklen_t len =
        static_cast<socklen_t>(offsetof(sockaddr_un, sun_path) + 1 + name_.size());
    if (::bind(fd, reinterpret_cast<sockaddr*>(&addr), len) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, Tag, "bind() failed: %s", std::strerror(errno));
        ::close(fd);
        return false;
    }
    if (::listen(fd, 1) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, Tag, "listen() failed: %s", std::strerror(errno));
        ::close(fd);
        return false;
    }

    listenFd_.store(fd);
    running_.store(true);
    acceptThread_ = std::thread([this] { AcceptLoop(); });
    __android_log_print(ANDROID_LOG_INFO, Tag, "runtime server listening on @%s", name_.c_str());
    return true;
}

void RuntimeServer::SendEvent(int code, std::string_view text) {
    const int fd = clientFd_.load();
    if (fd < 0) {
        return;
    }
    std::string line =
        std::string(EventPrefix) + std::to_string(code) + " " + std::string(text) + "\n";
    WriteFull(fd, line.data(), line.size());
}

void RuntimeServer::Stop() {
    if (!running_.exchange(false)) {
        return;
    }
    const int listenFd = listenFd_.exchange(-1);
    if (listenFd >= 0) {
        ::shutdown(listenFd, SHUT_RDWR);
        ::close(listenFd);
    }
    const int clientFd = clientFd_.exchange(-1);
    if (clientFd >= 0) {
        ::shutdown(clientFd, SHUT_RDWR);
        ::close(clientFd);
    }
    if (acceptThread_.joinable()) acceptThread_.join();
    if (serviceThread_.joinable()) serviceThread_.join();
}

void RuntimeServer::AcceptLoop() {
    while (running_.load()) {
        const int listenFd = listenFd_.load();
        if (listenFd < 0) break;
        const int fd = ::accept4(listenFd, nullptr, nullptr, SOCK_CLOEXEC);
        if (fd < 0) {
            if (running_.load()) {
                __android_log_print(ANDROID_LOG_WARN, Tag, "accept() failed: %s",
                                    std::strerror(errno));
            }
            break;
        }
        if (!Handshake(fd)) {
            __android_log_print(ANDROID_LOG_WARN, Tag, "handshake rejected; closing client");
            ::close(fd);
            continue;
        }
        clientFd_.store(fd);
        SendEvent(static_cast<int>(EventCode::Hello), "ok");
        ServiceLoop(fd);
        ::close(fd);
        clientFd_.store(-1);
    }
}

bool RuntimeServer::Handshake(int fd) {
    std::uint8_t header[HeaderSize];
    if (!ReadFull(fd, header, sizeof(header))) {
        return false;
    }
    const std::uint32_t code = ReadLe32(header);
    const std::uint32_t length = ReadLe32(header + 4);
    if (code != RequestCodeHandshake || length < sizeof(HandshakeRequest) || length > 64) {
        __android_log_print(ANDROID_LOG_ERROR, Tag, "bad handshake code=%u len=%u", code, length);
        return false;
    }

    std::uint8_t payload[64];
    if (!ReadFull(fd, payload, length)) {
        return false;
    }
    const std::uint32_t clientVersion = ReadLe32(payload);
    const std::uint32_t clientFeatures = ReadLe32(payload + 4);
    __android_log_print(ANDROID_LOG_INFO, Tag, "handshake client v%u features=0x%x", clientVersion,
                        clientFeatures);

    HandshakeResponse response{};
    response.status = clientVersion == ProtocolVersion ? 0u : 1u;
    response.serverVersion = ProtocolVersion;
    response.features = static_cast<std::uint32_t>(Feature::All);

    std::uint8_t outHeader[HeaderSize];
    WriteLe32(outHeader, RequestCodeHandshake);
    WriteLe32(outHeader + 4, sizeof(response));
    if (!WriteFull(fd, outHeader, sizeof(outHeader)) || !WriteFull(fd, &response, sizeof(response))) {
        return false;
    }
    return response.status == 0;
}

void RuntimeServer::ServiceLoop(int fd) {
    std::string buffer;
    buffer.reserve(256);
    char chunk[256];
    while (running_.load()) {
        const ssize_t n = ::read(fd, chunk, sizeof(chunk));
        if (n <= 0) {
            break;
        }
        buffer.append(chunk, static_cast<std::size_t>(n));
        std::size_t newline;
        while ((newline = buffer.find('\n')) != std::string::npos) {
            std::string_view line(buffer.data(), newline);
            HandleLine(line);
            buffer.erase(0, newline + 1);
        }
        if (buffer.size() > 4096) {
            buffer.clear();  // defensive: never grow unbounded on garbage input
        }
    }
}

void RuntimeServer::HandleLine(std::string_view line) {
    if (line.rfind(InputPrefix, 0) == 0) {
        if (auto snapshot = ControllerSnapshot::Parse(line); snapshot && onInput_) {
            onInput_(*snapshot);
        }
    }
    // Other line types (audio, log) are parsed by higher layers.
}

}  // namespace gow3::bachata
