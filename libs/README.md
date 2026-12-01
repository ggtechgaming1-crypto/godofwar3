# GoW3 Nexus — where to put the runtime core

This directory documents the **optional** native core. It is intentionally empty
in git: the emulation runtime is a large, separately licensed project and is not
redistributed here.

## Two ways to run

### 1. Shim-only (default — works right now)

Nothing to do. `app/src/main/cpp/` builds `libgow3_core.so`, which:

* parses `param.sfo` and validates the disc layout natively
* renders a real frame to the `SurfaceView` through `ANativeWindow`
* honours pause / resume / stop / overlay
* writes `gow3-nexus.log` next to the game

Launch and Settings are exercised end to end. The Launch button is enabled only
when the core loaded **and** the folder validated.

### 2. Full runtime (drop-in)

Build the upstream runtime (e.g. the Daedalus / FEX / shadps4 stack) as a single
shared object exporting this C ABI:

```c
const char* gow3_upstream_version(void);
int         gow3_upstream_init(const char* gameDir, const char* cfg, const char* log);
int         gow3_upstream_run(void);          // blocks until the session ends
void        gow3_upstream_pause(void);
void        gow3_upstream_resume(void);
void        gow3_upstream_stop(void);
void        gow3_upstream_set_overlay(int enabled);
```

Then place it so the loader can find it. Search order, first hit wins:

| # | Location |
|---|---|
| 1 | `$GOW3_UPSTREAM_LIB` (read with `getenv`) |
| 2 | `libgow3_upstream.so` on the normal library search path |
| 3 | `/data/local/tmp/libgow3_upstream.so` |

For a packaged build, ship it in the APK by putting it at:

```
app/src/main/jniLibs/arm64-v8a/libgow3_upstream.so
```

For a quick device test without rebuilding the APK:

```bash
adb push libgow3_upstream.so /data/local/tmp/
adb shell setprop wrap.com.gow3.nexus 'LD_LIBRARY_PATH=/data/local/tmp'
```

Verify from logcat:

```bash
adb logcat -s Gow3Nexus/Core Gow3Nexus/Game
# "upstream runtime loaded from ..."  => full runtime active
# "no upstream runtime found"          => shim-only mode
```

## Why a shim instead of vendoring the core

* **Licensing:** the runtime and its third-party pieces each carry their own
  notices. Keeping them in a separate `.so` keeps those notices separable.
* **Build time:** the core is a long multi-hour native build; the launcher stays
  a two-minute Gradle build.
* **Upgrading:** swap the `.so`, keep the app. No Kotlin changes ever.

## Symbols the shim exports

`libgow3_core.so` — the JNI surface consumed by `NativeBridge.kt`:

```
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeVersion
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeInit
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeRun
Java_com_gow3_nexus_nativebridge_NativeBridge_nativePause
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeResume
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeStop
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSetOverlay
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceCreated
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceChanged
Java_com_gow3_nexus_nativebridge_NativeBridge_nativeSurfaceDestroyed
JNI_OnLoad
```
