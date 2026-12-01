#!/bin/sh
# Convenience launcher for Gradle.
#
# The wrapper JAR is not committed, so this script simply prefers a Gradle
# installation already on PATH. Android Studio and the CI workflow both provide
# Gradle 8.9+, which is what this project targets.
#
# Usage:  sh gradlew :app:assembleDebug

set -e

if command -v gradle >/dev/null 2>&1; then
    exec gradle "$@"
fi

PROPS="$(cd "$(dirname "$0")" && pwd)/gradle/wrapper/gradle-wrapper.properties"
DIST_URL=$(sed -n 's/^distributionUrl=//p' "$PROPS" 2>/dev/null | sed 's/\\:/:/g')

echo "Gradle not found on PATH." >&2
echo "Install Gradle 8.9+ (https://gradle.org/install) or open the project in Android Studio." >&2
[ -n "$DIST_URL" ] && echo "Pinned distribution: $DIST_URL" >&2
exit 1
