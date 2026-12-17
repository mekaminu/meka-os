#!/usr/bin/env bash
# Runs ./gradlew <args> for the deploy; if it fails, clears the runner's restored Gradle caches and tries once more.
#
# 2026-12-17: two deploys in a row failed "Problems writing to Binary store" while resolving the build's own plugins,
# though CI built the same commits on the same runner image: the deploy job's restored Gradle cache was bad, and a failed
# job saves its cache again, so every later deploy would have started from it (as on 2026-12-02). Clearing it in place
# means the next save is a good one. Only for a fresh CI runner: it deletes the Gradle user home's caches.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
"$HERE/ci-run.sh" ./gradlew "$@" && exit 0
[ "${CI:-}" = "true" ] || { echo "Not on CI: the Gradle caches are left alone."; exit 1; }
echo "::warning title=Gradle cache::the build failed once; clearing the restored caches and trying again"
./gradlew --stop || true
HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}"
rm -rf "$HOME_DIR/caches" "$HOME_DIR/.tmp" .gradle/configuration-cache
exec "$HERE/ci-run.sh" ./gradlew --stacktrace "$@"
