#!/usr/bin/env bash
#
# E2E credentials bridge: e2e.properties → environment variables for XCUITest.
#
# Why it is needed: the two suites read the credentials from different places:
#   - Android gets them from Gradle, which already reads `e2e.properties` (composeApp/build.gradle.kts).
#   - iOS reads them from environment variables, because Xcode knows nothing about that file.
# The obvious way out would be to paste them by hand into the Xcode scheme, but that duplicates the
# secrets in an `.xcscheme` that IS tracked in git. This passes them at run time and leaves no trace.
#
# `xcodebuild` forwards to the test process every variable with the `TEST_RUNNER_` prefix, removing it.
# So `TEST_RUNNER_E2E_USERNAME` reaches `E2ETestConfig.swift` as `E2E_USERNAME`.
#
# Usage:
#   source scripts/e2e-env.sh
#   xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosApp \
#     -destination 'id=<UDID>' -only-testing:iosAppUITests/BookmarksShareUITest \
#     -derivedDataPath /tmp/xcuitest-dd
#
# Or in one go:
#   scripts/e2e-env.sh xcodebuild test …
#
# The credentials have to be **app passwords** (Nextcloud → Settings → Security → Devices
# and sessions), not the account password: they can be revoked one by one, they do not allow
# changing the real password, and they work even if the account has 2FA — with 2FA, the account
# password returns 401 on Basic Auth.
#
# How to prepare the server: composeApp/src/androidInstrumentedTest/…/e2e/deck/E2E_SERVER_SETUP.md.

# NOTE: `set -e` is NOT used here. This file is used with `source`, so it runs in the user's shell:
# a `set -e` would close the whole terminal on the first failure.
set -u

# The root comes from git and not from the script path.
#
# `dirname "${BASH_SOURCE[0]}"` **only works in bash**. The default shell of macOS is **zsh**,
# where `BASH_SOURCE` does not exist: when sourced, with `set -u` the script died with
# *"BASH_SOURCE[0]: parameter not set"* and, without it, `dirname ""` gave `.` → `REPO_ROOT=/` →
# "//e2e.properties does not exist" → **it exported 0 variables**. The symptom was not that, but an
# iOS test failing because of credentials, which is much harder to diagnose.
REPO_ROOT="$(git rev-parse --show-toplevel 2>/dev/null)"
if [ -z "$REPO_ROOT" ]; then
  echo "e2e-env: it has to run inside the repository (git rev-parse failed)" >&2
  return 1 2>/dev/null || exit 1
fi
PROPS="$REPO_ROOT/e2e.properties"

if [[ ! -f "$PROPS" ]]; then
  echo "e2e-env: $PROPS does not exist" >&2
  echo "         copy e2e.properties.example to e2e.properties and fill it in." >&2
  return 1 2>/dev/null || exit 1
fi

# Only the keys we expect, and without `eval`: the value can contain anything except a newline,
# and we do not want a `$(…)` in a password to be executed.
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

# Summary without secrets, to know what was loaded.
#
# The `eval` is deliberate and bounded: `$1` is always a **literal** variable name from the
# lines below, never external input, and what gets expanded is the *name*, not the value — the
# password never goes through the parser. The bash alternative, `${!1}`, does not exist in zsh
# (*bad substitution*), and zsh is the default shell of macOS.
_e2e_state() {
  eval "_v=\${$1:-}"
  [ -n "$_v" ] && echo "ok" || echo "—"
}
{
  echo "e2e-env: loaded from e2e.properties"
  echo "  server   : ${TEST_RUNNER_E2E_SERVER_URL:-—}"
  echo "  A (owner)        : ${TEST_RUNNER_E2E_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_APP_PASSWORD)"
  echo "  B (recipient)    : ${TEST_RUNNER_E2E_B_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_B_APP_PASSWORD)"
  echo "  C (negative)     : ${TEST_RUNNER_E2E_C_USERNAME:-—}   password: $(_e2e_state TEST_RUNNER_E2E_C_APP_PASSWORD)"
  [[ -z "${TEST_RUNNER_E2E_C_USERNAME:-}" ]] && \
    echo "  ⚠️  no C account: the SHR-07/08 tests (negative control) are skipped, NOT counted as passing."
} >&2

# If arguments are given, they run with this environment; otherwise `source` is assumed.
if [[ $# -gt 0 ]]; then
  exec "$@"
fi
