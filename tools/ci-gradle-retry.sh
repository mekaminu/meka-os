#!/usr/bin/env bash
# Runs ./gradlew <args> for the deploy, with up to three more goes when it fails. Deletes nothing.
#
# 2026-12-17: the deploy's jobs failed on and off "Problems writing to Binary store" while resolving the build's own
# plugins (runs 49953468572, 49961827109, 49962605429's publish), with different restored caches, while CI and one deploy
# built the same code. The cause isn't proven; it looks like a download failing. So: the same again after a pause, then
# with --refresh-dependencies (which fixed 2026-12-02's remembered failed download), then with an empty Gradle home of its
# own, so nothing restored can be in the way. Each retry prints the stack trace, so the next failure says its real cause.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PAUSE=${CI_GRADLE_PAUSE_SEC:-30}
run() { "$HERE/ci-run.sh" ./gradlew "$@"; }
again() { echo "::warning title=Gradle retry::$1"; sleep "$PAUSE"; }

run "$@" && exit 0
again "the build failed once; trying again"
run --stacktrace "$@" && exit 0
again "the build failed twice; trying again with --refresh-dependencies"
run --stacktrace --refresh-dependencies "$@" && exit 0
again "the build failed three times; a last go with an empty Gradle home"
GRADLE_USER_HOME="$(mktemp -d)"
export GRADLE_USER_HOME
run --stacktrace "$@"
