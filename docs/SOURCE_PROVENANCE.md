# Heimdall source provenance and upstream-reference register

**Audit date:** 1 December 2026  
**Scope:** `design/product-reset-v1`; this document is a source-review register, not
a legal determination or an exhaustive clone-detection report.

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

## PULSE — keiretrogaming — GNU GPL version 2

Reference: https://github.com/keiretrogaming/pulse  
Upstream license: https://github.com/keiretrogaming/pulse/blob/main/LICENSE

- **Concepts consulted:** Android Compose-in-WindowManager lifecycle hosting,
  visibility decision gates, exit forensics, presentation tiers and battery estimates.
- **Specific source-level review required:** Heimdall
  `app/src/main/java/com/locutus5382/heimdall/recording/ComposeHudHost.kt`
  is closely structurally similar to PULSE
  `app/src/main/java/com/kei/pulse/overlay/OverlayViewHost.kt`. It also names
  that upstream source in its documentation. Renamed classes and rearranged
  statements do **not** by themselves demonstrate an independent reimplementation.
- **Other references:** `ComposeHudOverlay.kt` and `HeimdallComposeHud.kt` note
  conceptual inspiration. `RecorderForensics.kt` credits diagnostic inspiration.
- **Disposition:** do **not** describe the entire HUD code as legally cleared
  or clean-room. Before distribution as an all-rights-reserved application,
  remove or license any protectable PULSE-derived implementation as appropriate.
  An independently written, independently documented AndroidX lifecycle host
  using public APIs may be preferable, but must actually be independently developed
  and reviewed rather than mechanically paraphrased from the GPL code.

## Operating guardrails

- No copied third-party UI artwork, fonts or source without an explicit license
  inventory and, where required, attribution and notices.
- No privileged tuning, root control, automatic FPS, or network code.
- HUD runs as an observer of the sole recorder and must not add sensor polling.
- Record concrete files, origin, upstream version/commit, license, disposition,
  and reviewer sign-off before marking any third-party source inclusion cleared.

**Release gate (UNRESOLVED):** potential GPLv2-only PULSE-derived HUD host cannot be automatically relicensed under AGPLv3. Do not distribute a combined AGPL APK until independent ownership, an explicit compatible license grant, or an independently implemented and reviewed replacement is established. Tests and internal QA do not settle license provenance.


## Xendroid+ — phforner0 and contributors — AGPL-3.0

- **Source commit:** `8b1919d36a2634759d829342f1524678c5e1c1fc`
- **Source:** https://github.com/phforner0/Xendroid-Plus/blob/8b1919d36a2634759d829342f1524678c5e1c1fc/app/src/main/java/xendroid/compose/sessions/RunPerformance.kt
- **Imported/adapted in Heimdall:** `engine/src/main/kotlin/com/locutus5382/heimdall/engine/duko/DukoFrameTimeHistogram.kt`.
- **Scope:** per-game-frame histogram quantile traversal from `RunPerformance.frameTimeUpperMs`, with strict bin/count validation, min-frame gating and tests.
- **License:** AGPL-3.0-only; upstream copyright retained in code notice. Whole AGPL license text is in root `LICENSE`.
- **Does NOT include:** any Xendroid native runtime, GPU hooks, overlay, in-process FPS bridge, generated-frame tracking, UI styling, or telemetry collector.
- **Release restriction:** upstream AGPL inheritance is supported for this component, but overall APK distribution remains blocked pending PULSE-derived HUD-host licensing review.


### New HUD owner architecture — independent implementation candidate

- The revised `ComposeHudHost.kt` is an attachment facade around a separate
  `HudViewAttachment` owner with explicit PREPARED/VISIBLE/RELEASED phases.
  `ComposeHudOverlay` still owns `WindowManager` and will dispose the view
  only after confirmed removal. The new host uses publicly documented
  AndroidX lifecycle, saved-state and view-model tree APIs.
- New instrumented regression tests assert owner identity, state changes,
  idempotent cleanup and rejection of reuse after disposal.
- This replaces the earlier structurally similar class, **but does not by itself
  prove clean provenance**. The wider HUD source, any other structural overlap,
  and license compatibility still require independent review before release.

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
