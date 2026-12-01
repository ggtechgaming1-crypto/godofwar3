@echo off
rem Convenience launcher for Gradle on Windows.
rem Prefers a Gradle installation already on PATH (8.9+).

setlocal

where gradle >nul 2>nul
if %ERRORLEVEL% equ 0 (
    gradle %*
    exit /b %ERRORLEVEL%
)

echo Gradle not found on PATH. 1>&2
echo Install Gradle 8.9+ or open the project in Android Studio. 1>&2
exit /b 1
