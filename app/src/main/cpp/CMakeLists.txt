cmake_minimum_required(VERSION 3.22.1)
project(gow3_core LANGUAGES C CXX)

# -----------------------------------------------------------------------------
# gow3_core — JNI facade for the GoW3 Nexus launcher.
#
# Two modes, decided at runtime:
#   1. UPSTREAM MODE — an optional libgow3_upstream.so is present. We dlopen()
#      it and forward every call to its real symbols. This is how the full
#      Daedalus/FEX/shadps4 runtime plugs in without touching any Kotlin.
#   2. STUB MODE     — no upstream library.
#
# On top of both, this shim hosts a Bachata-S4 style AF_UNIX runtime server
# (src/bachata/) so an external emulator core can attach over a Unix socket,
# handshake, and stream input snapshots.
#
# The app is fully usable and never crashes on a missing core.
# -----------------------------------------------------------------------------

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(gow3_core SHARED
    src/jni_shim.cpp
    src/surface_renderer.cpp
    src/game_probe.cpp
    src/bachata/controller_snapshot.cpp
    src/bachata/runtime_transport.cpp
)

target_include_directories(gow3_core PRIVATE src)

target_compile_options(gow3_core PRIVATE
    -Wall
    -Wextra
    -Wno-unused-parameter
)

# JNI entry points are exported by JNIEXPORT even though the rest of the library
# uses hidden visibility.
set_target_properties(gow3_core PROPERTIES
    OUTPUT_NAME "gow3_core"
    C_VISIBILITY_PRESET hidden
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN ON
)

target_compile_definitions(gow3_core PRIVATE GOW3_EXPORTS=1)

# Android.log, ANativeWindow and dlopen are the only platform dependencies.
# libm and libc++ come in automatically through the NDK toolchain file.
find_library(log-lib log)
find_library(android-lib android)
find_library(dl-lib dl)

target_link_libraries(gow3_core
    ${log-lib}
    ${android-lib}
    ${dl-lib}
)
