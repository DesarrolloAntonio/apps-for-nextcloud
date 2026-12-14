#!/usr/bin/env bash
#
# Is the next iOS build going to be slow?
#
# The Kotlin/Native link is what costs ~15 min, and it runs when ANY Kotlin file in
# `commonMain`/`iosMain` of a module the framework exports changes. A change ONLY in Swift does not
# trigger it and builds in seconds. This compares the date of the already built framework with the
# newest Kotlin file and says so before you press Run in Xcode.
#
# Usage:  scripts/ios-needs-relink.sh [iosArm64|iosSimulatorArm64]
#
# It is NOT a "do I need a clean" checker: that is almost never needed.

set -u
ARCH="${1:-iosArm64}"   # "Designed for iPad" on the Mac uses the DEVICE slice (iosArm64)
ROOT="$(git rev-parse --show-toplevel)"
FW="$ROOT/composeApp/build/bin/$ARCH/debugFramework/ComposeApp.framework/ComposeApp"

if [ ! -f "$FW" ]; then
  echo "There is no $ARCH framework built yet → the next build will be LONG."
  exit 0
fi

NEWEST=$(find "$ROOT" -type f -name '*.kt' \
  \( -path '*/src/commonMain/*' -o -path '*/src/iosMain/*' \) \
  -not -path '*/build/*' -newer "$FW" -print -quit)

if [ -n "$NEWEST" ]; then
  echo "LONG: there is Kotlin newer than the $ARCH framework."
  echo "  e.g. ${NEWEST#$ROOT/}"
  echo "  Tip: launch it from the terminal and carry on with your work:"
  case "$ARCH" in
    iosArm64)          echo "    ./gradlew :composeApp:linkDebugFrameworkIosArm64" ;;
    iosSimulatorArm64) echo "    ./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64" ;;
  esac
else
  echo "SHORT: the $ARCH framework is up to date; only the Swift is recompiled."
fi
