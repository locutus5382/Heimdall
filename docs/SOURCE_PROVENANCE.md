# Heimdall source provenance and upstream-reference register

**HUD review updated 19 December 2026.** The review covered the Beta 3
production Kotlin sources at `dd1831f` and the corresponding HUD files on
`main` at `7f21210`. Other entries record earlier component reviews.

## Baseline and original work

Heimdall is an independent Android package (`com.locutus5382.heimdall`) with its own
foreground recording service, Kotlin engine, SQLite v8 database, DUKO analyses,
2–6-run comparison and offline export logic. Older CoreMetrics inspired product
requirements but the independent Heimdall app does not import CoreMetrics'
legacy recorder process or status-provider implementation.

## ClusterTune — Aurelio Bernal — MIT

Reference: https://github.com/AurelioB/ClusterTune  
Upstream license: https://github.com/AurelioB/ClusterTune/blob/main/LICENSE

- **Concepts consulted:** CPU policy and hardware-frequency information,
  distinction between applied settings and observed values, overlay ownership.
- **Currently verified source inclusion:** the inspected Heimdall branch has no
  vendored `ClusterTuneApi.java` and no imported
  `OverlayWindowController.kt`.
- **Current integration:** user-entered ClusterTune profile names and source-qualified
  observed CPU/GPU frequency evidence. A manually declared profile is **not**
  a verified applied profile.
- **Current on-demand reader:** Tools provides an explicit, opt-in, read-only
  `state.get` request through ClusterTune's public ContentProvider API. It
  displays provider-reported profile and CPU/GPU maximums. It never uses
  `tuning.set`, `profile.apply`, root or device-control operations.
- **Safety boundaries:** individual UI requests only, maximum 64 KiB JSON,
  bounded CPU policy entries, null-preserving parsing and no periodic refresh.
- **Not yet implemented:** automatic capture and immutable provenance stamping
  into each DUKO recording. On-demand API status must not be presented as saved
  session evidence. Future session provenance also needs source, time and user
  authorization recorded alongside the profile.
- If MIT-covered source is incorporated later, preserve its license and
  required copyright notice in distributed copies.

## PULSE design reference and source review

**Finding.** No copied PULSE implementation was identified in the current
HUD. Heimdall has no PULSE runtime dependency. The earlier warning concerned
a previous version of one overlay host.

- The [original host](https://github.com/locutus5382/Heimdall/commit/dc5bc6a58fbc7f58990ef5ada453ce7eae09995d)
  credited PULSE and closely resembled its lifecycle structure.
- The [replacement](https://github.com/locutus5382/Heimdall/commit/de703e5f1fcd299cf72922613a628e967a344a41)
  separates the Compose view from its AndroidX owners. A dedicated
  `HudViewAttachment` tracks preparation, activation and disposal. The overlay
  controller retains the host until window removal is confirmed.
- The comparison used [PULSE OverlayViewHost.kt](https://github.com/keiretrogaming/pulse/blob/dca19d919b9af2e68d56b3f5d5e7dfc154c818d6/app/src/main/java/com/kei/pulse/overlay/OverlayViewHost.kt).
  Both hosts use AndroidX lifecycle, saved-state and view-model APIs.
  Heimdall also implements a native Canvas HUD. The overlay controller
  and recorder diagnostics acknowledge design inspiration.
- A comparison of 55-token sequences after normalizing Kotlin identifiers
  found only repetitive declarations and theme assignments. Package-name
  references support app recognition, launching and recording labels.
  The source review also checked the build files for PULSE dependencies.

Instrumentation tests cover owner identity, state changes, repeated cleanup
and rejection of reuse after disposal.

This finding supersedes the earlier warning about the old host. It covers
the revisions above and does not establish the origin of every line or
certify a binary for distribution. Keep the historical credits and review
new third-party contributions separately.

## Xendroid+ — phforner0 and contributors — AGPL-3.0

- **Source commit:** `8b1919d36a2634759d829342f1524678c5e1c1fc`
- **Source:** https://github.com/phforner0/Xendroid-Plus/blob/8b1919d36a2634759d829342f1524678c5e1c1fc/app/src/main/java/xendroid/compose/sessions/RunPerformance.kt
- **Imported/adapted in Heimdall:** `engine/src/main/kotlin/com/locutus5382/heimdall/engine/duko/DukoFrameTimeHistogram.kt`.
- **Scope:** per-game-frame histogram quantile traversal from `RunPerformance.frameTimeUpperMs`, with strict bin/count validation, min-frame gating and tests.
- **License:** AGPL-3.0-only; upstream copyright retained in code notice. Whole AGPL license text is in root `LICENSE`.
- **Does NOT include:** any Xendroid native runtime, GPU hooks, overlay, in-process FPS bridge, generated-frame tracking, UI styling, or telemetry collector.


## Xendroid run-report ZIP reader (independent parser, user-driven)

- Reference: `app/src/main/java/xendroid/compose/sessions/RunReport.kt`
  at commit `8b1919d36a2634759d829342f1524678c5e1c1fc`.
- Our Android parser `ui/v2/XendroidRunReportReader.kt` is a new bounded
  format reader, not copied Xendroid code. Its histogram math delegates
  to the attributed AGPL `DukoFrameTimeHistogram` adapter.
- User-selected files only; supports one v1 report JSON and 1–251
  frame-time bins, retains source caveats and prevents uncontrolled ZIP
  extraction, uploads, private data acquisition or automatic FPS claims.

## Peanuts Native session reports

Heimdall independently reads user-selected reports using the [v1 format](https://github.com/igawa6/peanuts-native/blob/a5ff1590ba4fad0fc6ee1cd441515acfa7c36e8c/peanuts-docs/development/SESSION-REPORT.md).
The review also covered Session.java, GameStats.java, Overlay.java, Hud.java and SocZones.java at the same revision. The upstream README, root license and Android notices describe different terms. No upstream code was copied.

The producer matches overlapping observations, caps its low-frame-rate histogram at 100 ms and exports at most 120 history points. Treat these as summary data. They cannot establish exact sample timestamps or a P99 frame time.

## VTools monitoring concepts

[ramabondanp/vtools_en](https://github.com/ramabondanp/vtools_en) (GPL-3.0) informed the review of CPU sampling, overlay controls and graphs. Heimdall uses its own implementation and includes no VTools code or graphics. Peak core utilization describes the busiest sampled CPU core across the device. It cannot identify a particular game thread.
