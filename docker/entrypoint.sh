#!/usr/bin/env bash
# Bootstraps the gradle wrapper on first run, then forwards args to ./gradlew.
# Anything that doesn't look like a gradle task (e.g. `bash`, `sdkmanager`) is
# executed directly so the image is also usable as a generic shell.
set -euo pipefail

cd /workspace

if [ ! -f gradle/wrapper/gradle-wrapper.jar ]; then
    echo "[entrypoint] Bootstrapping gradle wrapper..."
    gradle wrapper --gradle-version 8.9 --no-daemon
fi

# If the first arg is an executable on PATH and not a known gradle task name,
# exec it directly. Otherwise pass everything to ./gradlew.
if [ "$#" -gt 0 ] && command -v "$1" >/dev/null 2>&1 && [ "$1" != "gradle" ]; then
    exec "$@"
fi

exec ./gradlew --no-daemon "$@"
