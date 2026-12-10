#!/usr/bin/env bash
#
# Puente de credenciales E2E: e2e.properties → variables de entorno para XCUITest.
#
# ¿Por qué hace falta? Las dos suites leen las credenciales de sitios distintos:
#   - Android las recibe de Gradle, que ya lee `e2e.properties` (composeApp/build.gradle.kts).
#   - iOS las lee de variables de entorno, porque Xcode no sabe nada de ese fichero.
# La salida obvia sería pegarlas a mano en el scheme de Xcode, pero eso duplica los secretos en un
# `.xcscheme` que SÍ está trackeado en git. Esto las pasa en tiempo de ejecución y no deja rastro.
#
# `xcodebuild` reenvía al proceso de test toda variable con prefijo `TEST_RUNNER_`, quitándoselo.
# O sea que `TEST_RUNNER_E2E_USERNAME` llega a `E2ETestConfig.swift` como `E2E_USERNAME`.
#
# Uso:
#   source scripts/e2e-env.sh
#   xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosApp \
#     -destination 'id=<UDID>' -only-testing:iosAppUITests/BookmarksShareUITest \
#     -derivedDataPath /tmp/xcuitest-dd
#
# O de una vez:
#   scripts/e2e-env.sh xcodebuild test …
#
# Las credenciales tienen que ser **app-passwords** (Nextcloud → Ajustes → Seguridad → Dispositivos
# y sesiones), no la contraseña de la cuenta: son revocables una a una, no permiten cambiar la
# contraseña real, y funcionan aunque la cuenta tenga 2FA — con 2FA, la contraseña de la cuenta
# devuelve 401 por Basic Auth.
#
# Cómo preparar el servidor: composeApp/src/androidTest/…/e2e/deck/E2E_SERVER_SETUP.md.

# OJO: `set -e` NO se pone aquí. Este fichero se usa con `source`, así que corre en la shell del
# usuario: un `set -e` le cerraría el terminal entero al primer fallo.
set -u

# La raíz sale de git y no de la ruta del script.
#
# Antes era `dirname "${BASH_SOURCE[0]}"`, y eso **sólo funciona en bash**. La shell por defecto de
# macOS es **zsh**, donde `BASH_SOURCE` no existe: al hacer `source`, con `set -u` el script moría
# con *«BASH_SOURCE[0]: parameter not set»* y, sin él, `dirname ""` daba `.` → `REPO_ROOT=/` →
# «no existe //e2e.properties» → **exportaba 0 variables**. El síntoma no era ése, sino un test de
# iOS fallando por credenciales, que es mucho peor de diagnosticar. (Pasó el 2026-08-14.)
REPO_ROOT="$(git rev-parse --show-toplevel 2>/dev/null)"
if [ -z "$REPO_ROOT" ]; then
  echo "e2e-env: hay que ejecutarlo dentro del repositorio (git rev-parse falló)" >&2
  return 1 2>/dev/null || exit 1
fi
PROPS="$REPO_ROOT/e2e.properties"

if [[ ! -f "$PROPS" ]]; then
  echo "e2e-env: no existe $PROPS" >&2
  echo "         copia e2e.properties.example a e2e.properties y rellénalo." >&2
  return 1 2>/dev/null || exit 1
fi

# Sólo las claves que esperamos, y sin `eval`: el valor puede llevar cualquier cosa menos salto de
# línea, y no queremos que un `$(…)` en una contraseña se ejecute.
while IFS= read -r line; do
  [[ "$line" =~ ^[[:space:]]*# ]] && continue
  [[ "$line" != *=* ]] && continue
  key="${line%%=*}"
  value="${line#*=}"
  case "$key" in
    E2E_SERVER_URL|E2E_USERNAME|E2E_APP_PASSWORD|\
    E2E_B_USERNAME|E2E_B_APP_PASSWORD|\
    E2E_C_USERNAME|E2E_C_APP_PASSWORD)
      export "TEST_RUNNER_$key=$value"
      ;;
  esac
done < "$PROPS"

# Resumen sin secretos, para saber qué se ha cargado.
#
# El `eval` es a propósito y está acotado: `$1` es siempre un nombre de variable **literal** de las
# líneas de abajo, nunca entrada externa, y lo que se expande es el *nombre*, no el valor — la
# contraseña no llega a pasar por el parser. La alternativa de bash, `${!1}`, no existe en zsh
# (*bad substitution*), y zsh es la shell por defecto de macOS.
_e2e_state() {
  eval "_v=\${$1:-}"
  [ -n "$_v" ] && echo "ok" || echo "—"
}
{
  echo "e2e-env: cargado desde e2e.properties"
  echo "  servidor : ${TEST_RUNNER_E2E_SERVER_URL:-—}"
  echo "  A (dueña)        : ${TEST_RUNNER_E2E_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_APP_PASSWORD)"
  echo "  B (destinataria) : ${TEST_RUNNER_E2E_B_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_B_APP_PASSWORD)"
  echo "  C (negativo)     : ${TEST_RUNNER_E2E_C_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_C_APP_PASSWORD)"
  [[ -z "${TEST_RUNNER_E2E_C_USERNAME:-}" ]] && \
    echo "  ⚠️  sin cuenta C: los tests SHR-07/08 (control negativo) se saltan, NO se dan por buenos."
} >&2

# Si se pasan argumentos, se ejecutan con este entorno; si no, se asume `source`.
if [[ $# -gt 0 ]]; then
  exec "$@"
fi
