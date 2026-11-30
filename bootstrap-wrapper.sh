#!/usr/bin/env sh
set -eu
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle is not installed or not on PATH. Install Gradle 9.5.0 first." >&2
  exit 1
fi
gradle wrapper --gradle-version 9.5.0 --distribution-type bin
echo "Gradle Wrapper generated. Run ./gradlew :app:testDebugUnitTest :app:assembleDebug"
