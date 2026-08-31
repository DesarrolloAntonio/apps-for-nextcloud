#!/usr/bin/env bash
#
# ¿Va a tardar la próxima compilación de iOS?
#
# El link de Kotlin/Native es lo que cuesta ~15 min, y salta cuando cambia CUALQUIER Kotlin de
# `commonMain`/`iosMain` de un módulo que el framework exporta. Un cambio SOLO en Swift no lo
# dispara y compila en segundos. Esto compara la fecha del framework ya construido con la del
# Kotlin más reciente y lo dice antes de darle a Play en Xcode.
#
# Uso:  scripts/ios-necesita-relink.sh [iosArm64|iosSimulatorArm64]
#
# NO es un comprobador de "hace falta clean": eso casi nunca hace falta. Ver README §1.5.

set -u
ARCH="${1:-iosArm64}"   # «Designed for iPad» en el Mac usa el slice de DEVICE (iosArm64)
ROOT="$(git rev-parse --show-toplevel)"
FW="$ROOT/composeApp/build/bin/$ARCH/debugFramework/ComposeApp.framework/ComposeApp"

if [ ! -f "$FW" ]; then
  echo "No hay framework de $ARCH construido todavía → la próxima compilación será LARGA."
  exit 0
fi

NEWEST=$(find "$ROOT" -type f -name '*.kt' \
  \( -path '*/src/commonMain/*' -o -path '*/src/iosMain/*' \) \
  -not -path '*/build/*' -newer "$FW" -print -quit)

if [ -n "$NEWEST" ]; then
  echo "LARGA: hay Kotlin más nuevo que el framework de $ARCH."
  echo "  p. ej. ${NEWEST#$ROOT/}"
  echo "  Consejo: lánzalo desde la terminal y sigue a lo tuyo:"
  case "$ARCH" in
    iosArm64)          echo "    ./gradlew :composeApp:linkDebugFrameworkIosArm64" ;;
    iosSimulatorArm64) echo "    ./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64" ;;
  esac
else
  echo "CORTA: el framework de $ARCH está al día; sólo se recompila el Swift."
fi
