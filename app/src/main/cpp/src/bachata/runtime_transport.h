// bachata/runtime_transport.h — AF_UNIX runtime server hosted by the app.
//
// The emulator core is a separate process/library that connects to a Unix
// domain socket owned by this app (same model as Bachata S4). This class:
//   * binds `abstractNamespace` (Linux abstract socket, no filesystem entry),
//   * accepts one client at a time,
//   * performs the binary Vortek handshake,
//   * then services the line protocol bidirectionally on a background thread.
#pragma once

#include <atomic>
#include <cstdint>
#include <functional>
#include <string>
#include <string_view>
#include <thread>

#include "bachata/controller_snapshot.h"

namespace gow3::bachata {

/// Callback invoked on the transport thread for every parsed input snapshot.
using InputCallback = std::function<void(const ControllerSnapshot&)>;

class RuntimeServer {
public:
    RuntimeServer();
    ~RuntimeServer();

    RuntimeServer(const RuntimeServer&) = delete;
    RuntimeServer& operator=(const RuntimeServer&) = delete;

    /// Binds the abstract socket `name` (e.g. "gow3nexus.runtime") and starts
    /// accepting clients on a background thread. Returns false on bind error.
    bool Start(std::string name, InputCallback onInput);

    /// Sends a lifecycle event line to the connected core, if any.
    void SendEvent(int code, std::string_view text);

    /// Stops the accept loop and closes both sockets. Safe to call twice.
    void Stop();

    /// True when a core process is currently connected and handshaken.
    [[nodiscard]] bool IsConnected() const noexcept { return clientFd_.load() >= 0; }

    /// Human-readable name the core should connect to, for logs/UI.
    [[nodiscard]] const std::string& SocketName() const noexcept { return name_; }

private:
    void AcceptLoop();
    void ServiceLoop(int fd);
    bool Handshake(int fd);
    void HandleLine(std::string_view line);

    std::string name_;
    InputCallback onInput_;
    std::atomic<int> listenFd_{-1};
    std::atomic<int> clientFd_{-1};
    std::atomic<bool> running_{false};
    std::thread acceptThread_;
    std::thread serviceThread_;
};

}  // namespace gow3::bachata
