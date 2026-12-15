#!/usr/bin/env bash
# Build a signed, R8-minified, read-only Odin QA APK on the developer's Mac.
# Reuses ~/.android/debug.keystore; never deletes app data or app signing keys.
set -euo pipefail
export PYTHONDONTWRITEBYTECODE=1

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
if [[ -z "${ANDROID_HOME:-}" && -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT:-}" ]]; then
  export ANDROID_HOME="$ANDROID_SDK_ROOT"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi
if [[ -z "${ANDROID_HOME:-}" || ! -d "$ANDROID_HOME" ]]; then
  printf 'ERROR: Set ANDROID_HOME to your Android SDK folder.\n' >&2
  exit 1
fi
export PATH="$ANDROID_HOME/platform-tools:$PATH"
AAPT="$ANDROID_HOME/build-tools/36.0.0/aapt"
if [[ ! -x "$AAPT" || ! -f "$ANDROID_HOME/platforms/android-36/android.jar" ]]; then
  printf 'ERROR: Install Android SDK Platform 36 and Build Tools 36.0.0 in Android Studio SDK Manager.\n' >&2
  exit 1
fi
if ! command -v python3 >/dev/null 2>&1; then
  printf 'ERROR: Python 3.9+ is required.\n' >&2
  exit 1
fi
# Check the official wrapper before running it, then use its pinned distribution.
python3 - <<'PY'
import hashlib
from pathlib import Path
p = Path("gradle/wrapper/gradle-wrapper.jar")
expected = "2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046"
if hashlib.sha256(p.read_bytes()).hexdigest() != expected:
    raise SystemExit("ERROR: Gradle wrapper JAR checksum mismatch.")
PY
GRADLE=./gradlew
# A previous build's manifest cannot certify an interrupted new build.
rm -f app/build/outputs/apk/leanDebug/heimdall-apk-sha256.txt
export GITHUB_SHA="$SHA"
printf 'Building source %s using persistent local debug signing...\n' "$SHA"
"$GRADLE" --no-daemon --stacktrace :engine:test :app:testDebugUnitTest :app:assembleDebug :app:assembleLeanDebug :app:assembleDebugAndroidTest
# Compile the actual optimized test variant too, without requiring a device.
"$GRADLE" --no-daemon --stacktrace -PheimdallAndroidTestBuildType=leanDebug :app:assembleLeanDebugAndroidTest
python3 -m unittest scripts.test_verify_rc1_apk scripts.test_odin_version -v
python3 scripts/check_apk_permissions.py "$AAPT" \
  app/build/outputs/apk/debug/app-debug.apk \
  app/build/outputs/apk/leanDebug/app-leanDebug.apk
python3 scripts/check_lean_test_abi.py app/build/outputs/apk/leanDebug/app-leanDebug.apk \
  kotlin.LazyKt kotlin.coroutines.intrinsics.IntrinsicsKt \
  androidx.compose.runtime.MonotonicFrameClock kotlinx.coroutines.JobKt \
  kotlinx.coroutines.BuildersKt kotlinx.coroutines.CoroutineScopeKt
"$AAPT" dump badging app/build/outputs/apk/leanDebug/app-leanDebug.apk | python3 scripts/check_odin_version.py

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
