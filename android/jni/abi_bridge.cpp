#include <android/log.h>
extern "C" {
const char* gow3_upstream_version(void) { return "rpcs3-android 0.1"; }

int gow3_upstream_init(const char* gameDir, const char* cfg, const char* log) {
    return rpcs3_android_boot(gameDir, cfg, log) ? 0 : -1;
}
int  gow3_upstream_run(void)            { return rpcs3_android_run(); }
void gow3_upstream_pause(void)          { rpcs3_android_pause(); }
void gow3_upstream_resume(void)         { rpcs3_android_resume(); }
void gow3_upstream_stop(void)           { rpcs3_android_stop(); }
void gow3_upstream_set_overlay(int e)   { rpcs3_android_overlay(e); }
void gow3_upstream_set_pad(int b, float lx, float ly, float rx, float ry) {
    rpcs3_android_set_pad(b, lx, ly, rx, ry);
}
}