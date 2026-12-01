# GoW3 Nexus

An independent, GPL-2.0 **Android front-end for the God of War III emulation
runtime**, derived from the Daedalus Fork architecture.

> **No game data is bundled.** You must own and supply your own copy of the game.

---

## What this is

A complete, buildable Android application:

| Layer | Tech | Status |
|---|---|---|
| Launcher UI | Jetpack Compose + Material 3 | ✅ complete |
| Config I/O | `gow3.ini` atomic reader/writer | ✅ complete |
| Disc probing | `param.sfo` parser (Kotlin **and** C++) | ✅ complete |
| Folder resolution | SAF + direct path, persisted | ✅ complete |
| Game surface | `SurfaceView` + real `ANativeWindow` rendering | ✅ complete |
| Runtime lifecycle | init / run / pause / resume / stop / overlay | ✅ complete |
| Emulator core | separate `.so`, `dlopen` bridge | ⚙️ pluggable |
| Tests | JVM unit tests for IO + SFO | ✅ 13 tests |

The app **builds and runs as-is**. If the full emulator core is absent it still
launches, validates your game folder, renders a live diagnostic frame, and writes
a log — it never crashes on a missing core.

---

## Requirements

| Tool | Version |
|---|---|
| JDK | 17 |
| Gradle | 8.9+ |
| Android SDK | platform 35, build-tools 35.0.0 |
| NDK | 27.0.12077973 (or any r26+) |
| CMake | 3.22.1 |

---

## Build

```bash
# Debug APK
./gradlew :app:assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk

# Release APK
./gradlew :app:assembleRelease

# Unit tests only
./gradlew :app:testDebugUnitTest
```

CI runs both jobs automatically on push and pull request
(`.github/workflows/apk.yml`), uploading `GoW3-Nexus-arm64` as an artifact.

---

## Installing on a device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On first launch the app asks for **all-files access** (`MANAGE_EXTERNAL_STORAGE`).
That permission is required because the runtime core opens the disc by absolute
path — SAF alone is not enough for it. Grant it, then pick your game folder.

A valid folder looks like one of:

```
Games/God of War III/
├── PS3_GAME/
│   ├── PARAM.SFO
│   └── USRDIR/EBOOT.BIN
└── PS3_DISC.SFB
```

---

## Adding the real emulator core

The core is deliberately **not** part of this repository — it is a large,
separately licensed native project. Plug it in via `dlopen` with zero Kotlin
changes.

Export this C ABI from your core build:

```c
const char* gow3_upstream_version(void);
int         gow3_upstream_init(const char* gameDir, const char* cfg, const char* log);
int         gow3_upstream_run(void);       // blocks until the session ends
void        gow3_upstream_pause(void);
void        gow3_upstream_resume(void);
void        gow3_upstream_stop(void);
void        gow3_upstream_set_overlay(int enabled);
```

Then install it as `libgow3_upstream.so`. Search order (first hit wins):

1. `$GOW3_UPSTREAM_LIB`
2. `libgow3_upstream.so` on the library search path
3. `/data/local/tmp/libgow3_upstream.so`

Full details, including symbol tables and a logcat verification recipe, are in
[`libs/README.md`](libs/README.md).

---

## Architecture

```
MainActivity.kt ── Compose launcher
   │
   ├─ GameFolderManager ── SAF uri ⇄ filesystem path, validation
   ├─ GameSfo           ── param.sfo → title / TITLE_ID
   ├─ LaunchParams      ── the parameter catalogue (single source of truth)
   └─ NexusConfig       ── atomic gow3.ini read/write
        │
        └──► GameActivity.kt ── SurfaceView + lifecycle
                 │
                 └──► NativeBridge.kt ── the only JNI surface
                          │
                          └──► libgow3_core.so   (this repo, app/src/main/cpp)
                                   │
                                   ├─ game_probe.cpp        native folder/SFO probe
                                   ├─ surface_renderer.cpp  ANativeWindow frames
                                   └─ upstream_loader.h     dlopen → real runtime
```

Every parameter the UI can edit is declared once in `LaunchParams.kt`. Adding a
key there makes it appear in Settings **and** in the generated `gow3.ini`, with no
other change required.

---

## Configuration: `gow3.ini`

Written atomically (temp file + rename) so a crash can never corrupt it. Unknown
keys and comments are preserved verbatim when the app saves.

| Group | Keys |
|---|---|
| Video | `render_resolution`, `upscaler`, `frames_queued`, `anisotropy`, `async_shaders` |
| Audio | `audio_backend`, `audio_latency` |
| CPU | `engine_fps`, `cpu_threads` |
| Debug | `log_level` |

Defaults live in `app/src/main/assets/gow3-default.ini`.

---

## Distribution and licensing

This application is a derivative work of the **Daedalus Fork**
(`erickmendes22/gow3_android_daedalus_fork`), which builds on **zFitness's** Android
port and the wider PS3 emulation ecosystem. All are **GPL-2.0**.

If you distribute a build, you must:

1. Publish the complete corresponding source.
2. Keep the `LICENSE` and upstream credit notices intact.
3. State what you changed, with dates.
4. **Not** bundle Sony "God of War" assets, logos, or game data.
5. Not relicense it as closed source.

See [`NOTICE.txt`](NOTICE.txt).

---

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| Launch button greyed out | no core **or** folder invalid | check the status chip on Home |
| "Folder does not look like a God of War III dump" | wrong directory | point at the folder *containing* `PS3_GAME` |
| Game exits instantly | core `init()` returned non-zero | `adb logcat -s Gow3Nexus/Core` |
| Blank black game screen | core absent → stub renderer idle | expected in shim-only mode |
| `UnsatisfiedLinkError` | ABI mismatch | the core is arm64; use a 64-bit device |

Logs:

```bash
adb logcat -s Gow3Nexus/Core Gow3Nexus/Game
# plus <game folder>/gow3-nexus.log
```
