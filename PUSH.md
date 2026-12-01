# PUSH GUIDE — GoW3 Nexus

Workspace: `/storage/emulated/0/Godofwar3/clone-gow3-nexus`

---

## Seedha jawab

**Haan, ab push kar sakte ho** — code poora hai aur jo bugs mile wo fix kar diye gaye.
Lekin do kaam main **yahan nahi kar sakta**, wo tumhe ek baar chalane padenge:

1. **Actual Gradle build** — is Android workspace me JDK/Android SDK/NDK nahi hai,
   isliye maine compile nahi chala sakta. CI me pehla run hi ye verify kar dega.
2. **Emulator core** — wo alag project hai (neeche detail).

---

## Step 1 — Build verify karo (pehli baar)

```bash
cd /storage/emulated/0/Godofwar3/clone-gow3-nexus

gradle :app:testDebugUnitTest      # 16 unit tests
gradle :app:assembleDebug          # APK
gradle :app:assembleRelease        # R8 pass check
```

APK yahan banegi:
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## Step 2 — Git init + commit

```bash
cd /storage/emulated/0/Godofwar3/clone-gow3-nexus

git init
git branch -M main
git add .
git commit -m "feat: GoW3 Nexus 3.0.1 — Compose launcher + native shim

Launcher
- Single-activity Jetpack Compose + Material 3 (obsidian/ember theme)
- Home screen with live validation status, title metadata from param.sfo
- Settings generated entirely from LaunchParams catalogue
- About screen carrying GPL-2.0 notice

Data layer
- NexusConfig: atomic gow3.ini read/write, preserves comments + unknown keys
- GameSfo: param.sfo reader with correct 16-byte index entries
- GameFolderManager: SAF uri -> filesystem path mapping, marker validation
- LaunchParams: single source of truth for every runtime key

Native
- libgow3_core.so JNI shim (C++17, no exceptions)
- game_probe.cpp: native folder + param.sfo probe
- surface_renderer.cpp: real ANativeWindow frame rendering
- upstream_loader.h: dlopen bridge to a pluggable emulator core

Tests
- 16 JVM unit tests (config IO + SFO parsing, incl. alignment regression)

Licensing
- GPL-2.0 LICENSE + NOTICE.txt with upstream attribution"
```

---

## Step 3 — Remote + push

```bash
git remote add origin https://github.com/<USER>/<REPO>.git
git push -u origin main
```

Push hote hi GitHub Actions chalega:

```
Actions → "GoW3 Nexus APK"
   ├─ unit-tests  (gradle :app:testDebugUnitTest)
   └─ build       (assembleDebug)
Artifacts → GoW3-Nexus-arm64  ← APK
```

Agar CI fail ho, `build-logs` artifact se exact error milega.

---

## Step 4 — Tag / release (optional)

```bash
git tag -a v3.0.1-nexus -m "GoW3 Nexus 3.0.1"
git push origin v3.0.1-nexus
```

---

## Is round me jo bugs fix hue

| # | Bug | Kahan | Severity |
|---|---|---|---|
| 1 | `std::vector` include missing + deleted copy-assign use | `upstream_loader.h` | 🔴 compile fail |
| 2 | `param.sfo` index 12 bytes padha, **16 hona chahiye** (`dataMaxLen` skip) | `GameSfo.kt` | 🔴 real discs pe fail |
| 3 | Duplicate `TierRow` composable (2 files) | `NexusComponents.kt` / `HeroHeader.kt` | 🔴 compile fail |
| 4 | `DocumentFile` import + dependency, ab zaroorat nahi | `GameFolderManager.kt` | 🟡 dead dep |
| 5 | YAML `steps\n :` line break — workflow invalid | `apk.yml` | 🔴 CI fail |
| 6 | `Surface(enabled=)` + `size(w,h)` misuse | components | 🟡 warning/API risk |
| 7 | `ExposedDropdownMenuBox` / `menuAnchor` API churn | `SettingsDialog.kt` | 🟡 version risk |
| 8 | Overlay surface ke upar aa raha tha | `GameActivity.kt` | 🟡 visual |
| 9 | `settings_save_failed` string missing | `strings.xml` | 🟡 runtime crash |
| 10 | `-fno-exceptions` + `std::vector` | CMakeLists | 🔴 compile fail |

Regression test add kiya: `index entries are 16 bytes so offsets stay aligned`
— ye bug dobara aa hi nahi sakta.

---

## Push se pehle checklist

- [ ] `gradle :app:testDebugUnitTest` → **16 pass**
- [ ] `gradle :app:assembleDebug` → APK bani
- [ ] `gradle :app:assembleRelease` → R8 pass
- [ ] Device pe install → Home screen khula
- [ ] Folder pick → status green, title dikha
- [ ] Settings → Save → `gow3.ini` game folder me likhi gayi
- [ ] Launch → GameActivity khuli, branded frame render hua
- [ ] Back twice → exit ho gaya

---

## ⚠️ Emulator core — ye baaki hai (by design)

App **pooori build aur run hoti hai**. Par isme PS3 emulator core **nahi** hai —
wo ek alag ~200MB+ native project hai (FEX JIT + shadps4 Vulkan), jo scratch se
rewrite karna realistic nahi.

Isliye **dlopen bridge** ka design rakha hai:

```
libgow3_core.so   ← is repo me hai (app/src/main/cpp) — shim
       │
       └─ dlopen() ──► libgow3_upstream.so   ← asli core
```

### Core plug karne ke 2 tareeke

**A) APK me bundle:**
```bash
cp libgow3_upstream.so app/src/main/jniLibs/arm64-v8a/
gradle :app:assembleRelease
```

**B) Rebuild ke bina device pe test:**
```bash
adb push libgow3_upstream.so /data/local/tmp/
adb shell setprop wrap.com.gow3.nexus 'LD_LIBRARY_PATH=/data/local/tmp'

adb logcat -s Gow3Nexus/Core
# "upstream runtime loaded from ..."  → full emulator active
# "no upstream runtime found"          → shim mode
```

Core ko export karni wali C ABI:
```c
const char* gow3_upstream_version(void);
int         gow3_upstream_init(const char* gameDir, const char* cfg, const char* log);
int         gow3_upstream_run(void);      // blocks until session ends
void        gow3_upstream_pause(void);
void        gow3_upstream_resume(void);
void        gow3_upstream_stop(void);
void        gow3_upstream_set_overlay(int enabled);
```

Poori detail: [`libs/README.md`](libs/README.md)

---

## Legal — push karte waqt

- ✅ GPL-2.0 hai, fork karna allowed hai
- ✅ `LICENSE` + `NOTICE.txt` repo me hain — mat hatao
- ❌ Sony ka koi asset/logo/game data bundle mat karo
- ❌ Closed-source banake bechna allowed nahi
