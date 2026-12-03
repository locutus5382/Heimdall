# HEIMDALL

**We analyze how the handheld behaves, not how many frames a game renders.**

Heimdall is a **strictly offline**, Android-native handheld telemetry and DUKO
analysis application. It runs with one opt-in foreground recorder Service, one
sampler, a private SQLite database and an optional in-game Compose HUD. It
does **not** invent FPS, tune clocks/fans, require root, connect to the cloud
or create a second hidden sampler.

## Current development state — 2 December 2026

**Source version:** `0.9.2-product-reset-ready-hud-alpha` (versionCode 19)
in `app/build.gradle.kts`. **Active integration branch:**
[`design/product-reset-v1`](https://github.com/locutus5382/Heimdall/tree/design/product-reset-v1).
This is a **development alpha, not RC1 or an Odin-validated release**.

The clean-slate Bifrost V2 shell is active in `MainActivity`. It replaces the
previously rejected navigation and Canvas HUD presentation without replacing
the recorder, DUKO engine or saved recording database. The old v0.8.0 and
v0.8.7 baselines and their historical test notes are preserved separately.

### User-facing architecture

- **LIVE:** start/stop-and-save controls, live status and available CPU/GPU,
  power, thermal and memory evidence; prominent **LAUNCH/HIDE HUD** and
  **HUD SETTINGS** access. Separate Quick Settings tiles control the recorder
  and the HUD independently; the notification controls the **same recorder**.
- **ANALYZE:** saved-session DUKO evidence, interactive traces with actual
  min/max observation timestamps and arithmetic-mean guide lines, one-minute
  windows, CPU core/policy behavior, residency, thermal and PSI traces,
  frequency-cap evidence and an event timeline. Continuous thin trace lines
  and a reading-cursor slider inspect actually observed timestamps/values.
  Missing readings remain **unknown (—)**; gaps are not joined across
  missing samples.
- **RUNS:** recorded sessions and direct selection for analysis.
- **COMPARE:** evidence-gated multi-run DUKO comparisons and offline
  comparison exports. Correlations never claim to prove an FPS drop or a
  specific throttling cause.
- **TOOLS:** diagnostics, local test-condition declarations, optional
  read-only ClusterTune status query, and **HUD Studio**.
- **HUD:** one WindowManager-hosted Compose overlay with **GRID 2×4**,
  **VERTICAL**, and **RIBBON 2×4** layouts, up to eight selectable/reorderable
  metric slots, **75–155% text-size** adjustment, **18–95% opacity**, width
  presets, recording controls, drag-to-edge positioning, independent position
  pinning and touch-through mode with a **48dp unlock chip**. The HUD is an
  observer of recorder state, not another collector; Studio preview is marked
  DEMO. HUD launch/permission failures do not replace the recorder or erase
  session evidence.
- **Recording/data:** durable STOP/recovery semantics, bounded telemetry
  capture, SQLite **schema v8**, DUKO analyses, user-declared fan/performance
  profile/driver tags and local exports. Existing saved sessions must never be
  deleted to troubleshoot a development install.

Heimdall uses the independent package `com.locutus5382.heimdall`, not the old
CoreMetrics application ID. Installing it does **not** automatically grant
access to another app package's private data.

### Validation — what is and is not established

- GitHub Actions checks the pure Kotlin engine, Android debug and
  R8-optimized QA builds, release-equivalent variants, merged manifest
  permissions, APK SHA-256 integrity, and API 35 Android emulator tests.
- A passing CI run **does not** validate a real Odin 2 Portal GPU/CPU sensor
  path, WindowManager behavior, touchscreen ergonomics, thermal warning
  thresholds, background recording or physical battery/CPU overhead.
- The active development branch is the authoritative integration target;
  feature PRs and their build results are not an approved installable release
  until validated together at the *exact integration commit*.
- A physical **Odin 2 Portal** acceptance run remains required for gameplay
  HUD attach/movement/unlock, **Eden-first** Quick Settings START/STOP and HUD
  toggling, recording persistence, A/B integrity, actual trace-cursor behavior,
  renderer readability and long-run overhead.
- The source-provenance review is **open** for the Compose HUD host's
  structural similarities to a GPLv2-licensed upstream reference. See
  [SOURCE_PROVENANCE](docs/SOURCE_PROVENANCE.md). A successful build, a private
  install or a CI test does **not** constitute release-license clearance.
- No automatic resume-after-process-death claim is made. Interrupted sessions
  are flagged for recovery/review rather than inventing measurements.

### Build and test

Requires **JDK 17, Android SDK 36, Gradle 8.11.1**.

```bash
gradle :engine:test :app:assembleDebug :app:assembleLeanDebug --no-daemon
# With an API 35 emulator available:
gradle :app:connectedDebugAndroidTest --no-daemon
# The CI workflow additionally tests its optimized leanDebug and release QA.
```

[GitHub Actions — Heimdall recorder quality gates](https://github.com/locutus5382/Heimdall/actions/workflows/android.yml)
uploads installable debug/optimized QA APKs with exact source SHA-256 manifests
for qualifying successful runs. **For Odin testing use a successful PUSH run
on the integrated branch, not a pull-request run**: GitHub's pull_request
GITHUB_SHA can describe a synthetic merge commit rather than the PR's head.
Verify the APK manifest `source_commit` equals the exact integrated branch
commit, the SHA-256 bytes, and the 12-character Tools BUILD ID before
installing. The CI's debug signing key can change between
workflow runs. If Android refuses an update because of a certificate mismatch,
**do not uninstall or clear app data** just to force the upgrade: doing so can
erase local sessions. Keep release builds and temporary QA-signed APKs distinct.

### Reference documentation

- [Bifrost V2 product and architecture decisions](docs/BIFROST_V2_CLEAN_SLATE_ARCHITECTURE.md)
- [DUKO M1.8 analysis specification](docs/M1_8_DUKO_BCD.md)
- [Source provenance / open licensing gate](docs/SOURCE_PROVENANCE.md)
- [Bifrost V2 Odin 2 Portal hardware acceptance](docs/BIFROST_V2_ODIN_ACCEPTANCE.md)
- [Historical Odin 27-case acceptance matrix](docs/PHASE1_V086_ODIN_PRETEST.md)
- [Heimdall system architecture](docs/ARCHITECTURE.md)

Copyright © 2026 Aleksandar Dukovski. All rights reserved, subject to the
separate upstream licensing review and any applicable third-party obligations.
