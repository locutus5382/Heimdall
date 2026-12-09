#!/usr/bin/env bash
# Build a signed, R8-minified, read-only Odin QA APK on the developer's Mac.
# Reuses ~/.android/debug.keystore; never deletes app data or app signing keys.
set -euo pipefail

usage() {
  printf 'Usage: bash scripts/build_odin_qa.sh [--install]\n' >&2
  exit 2
}
if [[ $# -gt 1 ]]; then usage; fi
if [[ $# -eq 1 && "$1" != "--install" ]]; then usage; fi
cd "$(dirname "${BASH_SOURCE[0]}")/.."
if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  printf 'ERROR: Run in a Git clone so the APK Build ID can be verified.\n' >&2
  exit 1
fi
if [[ -n "$(git status --porcelain --untracked-files=normal)" ]]; then
  printf 'ERROR: Uncommitted/untracked files detected; clean/commit before source-attested build.\n' >&2
  exit 1
fi
SHA="$(git rev-parse HEAD)"
if [[ ! "$SHA" =~ ^[0-9a-f]{40}$ ]]; then
  printf 'ERROR: Invalid source commit SHA.\n' >&2
  exit 1
fi
if [[ "$(uname -s)" == "Darwin" ]] && command -v /usr/libexec/java_home >/dev/null 2>&1; then
  if JAVA17=$(/usr/libexec/java_home -v 17 2>/dev/null); then
    export JAVA_HOME="$JAVA17"
    export PATH="$JAVA_HOME/bin:$PATH"
  fi
fi
if ! command -v java >/dev/null 2>&1 || ! java -version 2>&1 | grep -q 'version "17'; then
  printf 'ERROR: JDK 17 is required. Set JAVA_HOME to JDK 17.\n' >&2
  exit 1
fi
if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi
if [[ -z "${ANDROID_HOME:-}" || ! -d "$ANDROID_HOME" ]]; then
  printf 'ERROR: Set ANDROID_HOME to your Android SDK folder.\n' >&2
  exit 1
fi
if [[ -x ./gradlew ]]; then
  GRADLE=./gradlew
elif command -v gradle >/dev/null 2>&1; then
  GRADLE=gradle
else
  printf 'ERROR: Install Gradle 8.11.1 (or a compatible version) first.\n' >&2
  exit 1
fi
export GITHUB_SHA="$SHA"
printf 'Building source %s using persistent local debug signing...\n' "$SHA"
"$GRADLE" --no-daemon :engine:test :app:assembleLeanDebug

APK="app/build/outputs/apk/leanDebug/app-leanDebug.apk"
MANIFEST="app/build/outputs/apk/leanDebug/heimdall-apk-sha256.txt"
if [[ ! -s "$APK" ]]; then
  printf 'ERROR: Expected optimized QA APK is missing.\n' >&2
  exit 1
fi
python3 - "$APK" "$MANIFEST" "$SHA" <<'PY'
import hashlib
import pathlib
import sys
apk, manifest, sha = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]), sys.argv[3]
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
manifest.write_text(
    f"source_commit={sha}\napk_filename={apk.name}\napk_sha256={digest}\n",
    encoding="utf-8",
)
print(f"Local Odin QA APK: {apk} ({apk.stat().st_size} bytes)")
PY
python3 scripts/verify_rc1_apk.py "$APK" "$MANIFEST" --commit "$SHA"
if [[ "${1:-}" == "--install" ]]; then
  if ! command -v adb >/dev/null 2>&1; then
    printf 'ERROR: adb is not on PATH. The verified APK was built.\n' >&2
    exit 1
  fi
  printf 'Installing without uninstalling or clearing Heimdall data...\n'
  if ! adb install -r "$APK"; then
    printf 'ERROR: Update rejected (possibly different signing key).\n' >&2
    printf 'Do NOT uninstall Heimdall or clear app data to bypass signature checks.\n' >&2
    exit 1
  fi
fi
printf 'PASS: Built and verified locally signed Odin QA APK from %s\n' "$SHA"
