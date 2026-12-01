// game_probe.cpp — native mirror of the Kotlin folder validation + param.sfo reader.
#include "gow3_core.h"

#include <dirent.h>
#include <sys/stat.h>

#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace gow3 {
namespace {

bool StatExists(const std::string& path) {
    struct stat st {};
    return ::stat(path.c_str(), &st) == 0;
}

bool IsDirectory(const std::string& path) {
    struct stat st {};
    if (::stat(path.c_str(), &st) != 0) return false;
    return S_ISDIR(st.st_mode) != 0;
}

std::string LowerAscii(const std::string& in) {
    std::string out = in;
    for (char& c : out) {
        if (c >= 'A' && c <= 'Z') c = static_cast<char>(c - 'A' + 'a');
    }
    return out;
}

/// Case-insensitive child lookup: dumps vary between PS3_GAME and ps3_game.
bool FindChildIgnoreCase(const std::string& dir, const std::string& name, std::string* out) {
    const std::string direct = dir + "/" + name;
    if (StatExists(direct)) {
        if (out != nullptr) *out = direct;
        return true;
    }

    const std::string want = LowerAscii(name);
    DIR* handle = ::opendir(dir.c_str());
    if (handle == nullptr) return false;

    bool found = false;
    while (struct dirent* entry = ::readdir(handle)) {
        if (std::strcmp(entry->d_name, ".") == 0 || std::strcmp(entry->d_name, "..") == 0) {
            continue;
        }
        if (LowerAscii(entry->d_name) == want) {
            if (out != nullptr) *out = dir + "/" + entry->d_name;
            found = true;
            break;
        }
    }
    ::closedir(handle);
    return found;
}

uint32_t ReadLE32(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) | (static_cast<uint32_t>(p[3]) << 24);
}

uint16_t ReadLE16(const uint8_t* p) {
    return static_cast<uint16_t>(static_cast<uint16_t>(p[0]) |
                                 static_cast<uint16_t>(static_cast<uint16_t>(p[1]) << 8));
}

/// Minimal param.sfo walk: enough to pull TITLE and TITLE_ID.
void ParseSfo(const std::string& path, GameInfo* info) {
    FILE* file = std::fopen(path.c_str(), "rb");
    if (file == nullptr) return;

    std::fseek(file, 0, SEEK_END);
    const long size = std::ftell(file);
    std::fseek(file, 0, SEEK_SET);
    if (size < 20 || size > 4L * 1024L * 1024L) {
        std::fclose(file);
        return;
    }

    std::vector<uint8_t> buf(static_cast<size_t>(size));
    const size_t read = std::fread(buf.data(), 1, buf.size(), file);
    std::fclose(file);
    if (read != buf.size()) return;

    // Magic is "\0PSF" == 0x46535000, stored little-endian.
    if (ReadLE32(buf.data()) != 0x46535000u) return;

    const uint32_t keyTable = ReadLE32(buf.data() + 8);
    const uint32_t dataTable = ReadLE32(buf.data() + 12);
    const uint32_t entries = ReadLE32(buf.data() + 16);
    if (entries == 0 || entries > 512) return;
    if (keyTable >= buf.size() || dataTable >= buf.size()) return;

    for (uint32_t i = 0; i < entries; ++i) {
        const size_t off = 20 + static_cast<size_t>(i) * 16;
        if (off + 16 > buf.size()) break;

        const uint16_t keyOffset = ReadLE16(buf.data() + off);
        const uint32_t dataOffset = ReadLE32(buf.data() + off + 12);

        const size_t keyPos = static_cast<size_t>(keyTable) + keyOffset;
        if (keyPos >= buf.size()) continue;
        const char* key = reinterpret_cast<const char*>(buf.data() + keyPos);
        const size_t keyMax = buf.size() - keyPos;
        const size_t keyLen = ::strnlen(key, keyMax);
        if (keyLen == 0 || keyLen == keyMax) continue;

        const size_t dataPos = static_cast<size_t>(dataTable) + dataOffset;
        if (dataPos >= buf.size()) continue;
        const char* value = reinterpret_cast<const char*>(buf.data() + dataPos);
        const size_t valueMax = buf.size() - dataPos;
        const size_t valueLen = ::strnlen(value, valueMax);
        if (valueLen == 0 || valueLen == valueMax) continue;

        const std::string k(key, keyLen);
        const std::string v(value, valueLen);
        if (k == "TITLE" && info->title.empty()) info->title = v;
        if (k == "TITLE_ID" && info->titleId.empty()) info->titleId = v;
    }
}

}  // namespace

GameInfo ProbeGameDir(const std::string& path) {
    GameInfo info;
    if (path.empty()) {
        info.reason = "empty path";
        return info;
    }
    if (!StatExists(path)) {
        info.reason = "path does not exist";
        return info;
    }
    if (!IsDirectory(path)) {
        info.reason = "path is not a folder";
        return info;
    }

    std::string ps3Game;
    std::string eboot;
    std::string discSfb;
    std::string usrDir;

    info.hasPs3Game = FindChildIgnoreCase(path, "PS3_GAME", &ps3Game);
    info.hasDiscSfb = FindChildIgnoreCase(path, "PS3_DISC.SFB", &discSfb);
    info.hasUsrDir = FindChildIgnoreCase(path, "USRDIR", &usrDir);

    // EBOOT.BIN lives either at the root or inside PS3_GAME/USRDIR.
    info.hasEbOot = FindChildIgnoreCase(path, "EBOOT.BIN", &eboot) ||
                    (info.hasUsrDir && FindChildIgnoreCase(usrDir, "EBOOT.BIN", &eboot)) ||
                    (info.hasPs3Game && FindChildIgnoreCase(ps3Game, "USRDIR", &usrDir) &&
                     FindChildIgnoreCase(usrDir, "EBOOT.BIN", &eboot));

    info.valid = info.hasPs3Game || info.hasEbOot || info.hasDiscSfb;
    if (!info.valid) {
        info.reason = "no PS3_GAME / EBOOT.BIN / PS3_DISC.SFB found";
        return info;
    }

    // Title metadata, in the order the runtime prefers it.
    const char* candidates[] = {
        "/PS3_GAME/PARAM.SFO",
        "/PARAM.SFO",
        "/PS3_GAME/USRDIR/PARAM.SFO",
    };
    for (const char* relative : candidates) {
        const std::string sfo = path + relative;
        if (StatExists(sfo)) {
            ParseSfo(sfo, &info);
            if (!info.title.empty()) break;
        }
    }

    if (info.title.empty()) info.title = "Unknown title";
    LOGI("probe ok: title=%s id=%s", info.title.c_str(), info.titleId.c_str());
    return info;
}

}  // namespace gow3
