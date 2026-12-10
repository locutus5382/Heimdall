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

**Release gate:** provenance review remains open for the Compose HUD host.
Builds and device tests are allowed on this isolated development branch; that
does not by itself clear the licensing review.
