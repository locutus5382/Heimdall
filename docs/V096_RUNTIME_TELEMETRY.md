# Runtime-neutral telemetry: Eden, Peanuts Native and Android

## Runtime context
The user selects the runtime and version in Setup. Peanuts Native is a native translation/compatibility runtime, not a conventional emulator; native Android games are supported by the same device sampler. Existing free-text emulator column is reused as a runtime label; no schema migration, app inventory, root or access to another app's private data. All labels remain user-declared. Other runtimes remain selectable. Two- and multi-run reports qualify cross-runtime hardware comparisons rather than asserting equal workload or declaring a game performance winner.

## Source research (2026-12-10)
- https://peanuts-native.dev/faq — native execution/translation.
- https://github.com/igawa6/peanuts-native/blob/main/android/README.md — documented in-process nxhost_fps(out,n) used by GameActivity: game FPS, presented FPS, frame time, frame generation state, images per game frame and GPU time; log emits [vk] fps summaries every 15 seconds. The game's own process can measure RSS. The in-game overlay draws into presented images to avoid the cost of a separate changing compositor layer.
- https://github.com/igawa6/peanuts-native/blob/main/android/TESTING.md — testing/logging details.
These are promising source-specific facilities, not a documented cross-app Heimdall API. A user-exported log might later support offline aggregate FPS import after checking exact versioned syntax, timestamps, frame-generation semantics and session association. No import or live capture implemented in build 25; no source files copied.

## Future source contract
Keep device sensors independent from game telemetry. Distinguish original game frames, presented/generated frames, GPU busy time, and actual frame intervals. Keep source identity, runtime version, units, monotonic timestamp/session alignment, provenance and missing-data flags. Aggregate FPS samples cannot produce a genuine 1% low or per-frame percentile. No automatic access to another app's sandbox, accessibility scraping, intrusive overlay capture or display-refresh-as-FPS fallback. Prefer a cooperating opt-in runtime API or explicitly selected exported evidence.

## Odin acceptance
For the same owned game, compare Eden vs Peanuts Native on the same repeatable scene, resolution, refresh rate, game FPS cap, driver, performance/fan and power settings, mods and warmup. Record frame-generation/upscaling state and whether shaders are cold or warm in notes. Start with frame generation off in both runtimes, repeat alternating order; compare measured device temperature, available memory, system CPU/GPU, policy caps and battery-terminal power. Device telemetry alone cannot establish equal performance or per-game RAM. Test with both runtimes' own overlays off then on separately from Heimdall HUD; avoid treating compositor costs as game costs. Confirm interrupted recovery and standard/lightweight mode. No physical results yet.

## Additional runtime coverage — PS2, PS3, Xbox 360
- [ARMSX2](https://github.com/ARMSX2/ARMSX2) is a PCSX2-based ARM64 PS2 emulator. [ARMSX3](https://github.com/ARMSX2/ARMSX3) builds on RPCS3 for PS3. Both are separate runtime families in Setup and comparisons; no external FPS interface has been established by the README review. Emulator speed relative to target, guest frame rate, host presentation and renderer backend must remain distinct.
- [Xendroid Plus](https://github.com/phforner0/Xendroid-Plus) is an Xbox 360 emulator derived from Xenia/XenDroid. Source review: [RunPerformance.kt](https://github.com/phforner0/Xendroid-Plus/blob/main/app/src/main/java/xendroid/compose/sessions/RunPerformance.kt), [FpsOverlay.kt](https://github.com/phforner0/Xendroid-Plus/blob/main/app/src/main/java/xendroid/compose/FpsOverlay.kt), [PerformancePanel.kt](https://github.com/phforner0/Xendroid-Plus/blob/main/app/src/main/java/xendroid/compose/core/PerformancePanel.kt). Its session summaries distinguish 1-second guest FPS distribution from true per-guest-frame histogram, count host presentation submissions separately from scanout, track generation state and FPS limit, and use bounded recent histogram windows. Its overlay gates selected slow metrics and uses a separate cadence for fast frame data. Its README documents play history and diagnostics bundles; a compatible user-exported data format and live cross-app interface are not verified. Do not copy AGPL source into Heimdall. These are clean-room design requirements for future import and analysis, not a working integration.
- Preserve actual frame-time percentile bounds, sample coverage, open-ended histogram buckets, pause and loading distinctions, and original versus generated frames. Do not calculate 1% lows from one-second FPS averages. Never mistake a guest's 60 Hz simulation target or Android display refresh for measured game frames.
- Add PS2/PS3/Xbox 360 to physical acceptance alongside Eden, Peanuts Native and Android games. Cross-platform ports of the same title are different workloads; qualify comparisons accordingly. For repeated runs of one console game, record renderer, internal resolution, speedhacks, FPS limit, frame generation and shader cache state. No new polling, app access or permission is needed for runtime labels.


## Xendroid+-derived histogram processing foundation (license candidate)

A pure Kotlin `DukoFrameTimeHistogram` now accepts **only** 251-bin per-game-frame
interval histograms: 0–249 ms bins and a >=250 ms open tail, with a 30-frame
evidence floor, overflow/negative-count rejection and source-preserving
quantile bounds (median/P95/P99/P99.9). This adapts the calculation from
Xendroid+ RunPerformance at upstream revision
`8b1919d36a2634759d829342f1524678c5e1c1fc` under AGPL-3.0;
full provenance is in `docs/SOURCE_PROVENANCE.md`.

**No new FPS source, import format, in-game hook, UI FPS reading, or
cross-app access exists in this change.** The helper must never be fed one-second
FPS averages, compositor refresh, or simulated frames as guest-frame evidence.
Actual imported evidence requires verified provenance and clock alignment;
source licensing must be cleared before distributing any merged APK.

## Manual Xendroid+ run-report ZIP import (review candidate)

Xendroid+ user-facing Share run report generates a bounded ZIP with root
`run-report.json` first and `timeline.txt` second. Its v1 JSON includes
`run.performance.frameTimeHistogramMs`, a **trimmed** list of per-frame
millisecond-bucket counts. The engine now accepts 1–251 histogram bins and
preserves the >=250 ms open-tail semantics. See upstream
`app/src/main/java/xendroid/compose/sessions/RunReport.kt` and
`RunPerformance.kt` at revision
`8b1919d36a2634759d829342f1524678c5e1c1fc`.

Under Analyze > External report, the user can select a ZIP through Android's
document picker (read-only, no new permission). Import only reads the first
entry and caps decompression at 512 KiB; malformed or unsupported evidence
stays unavailable. The UI shows median/P95/P99/P99.9 percentile **upper
bounds** of actual guest-frame timing; reports are explicitly marked
user-supplied/unverified and remain transient rather than joining a
Heimdall SQLite session. No live FPS, 1% low, clock synchronization, runtime
control or cross-app reads are implemented. The import format is a
documented Xendroid+ convention, not a standardized telemetry protocol.

## External frame-time distribution

The import panel now displays disjoint measured interval counts and shares in
0–<16, 16–<33, 33–<50, 50–<100, 100–<250 and ≥250 ms bands. These are descriptive
interval groups, not counts of consecutive stutter events or FPS targets.
Quantiles use exact integer nearest-rank arithmetic; [249,250) and ≥250 ms
are distinguishable. Small samples (<1,000 intervals) qualify the P99.9 estimate.
The report remains transient, unauthenticated, not time-aligned, and independent
of device recording. No new sensor sampling or database changes.

## External A/B review

A second explicitly selected Xendroid ZIP can be reviewed beside A without
persisting either report or changing device sessions. Invalid replacements keep
prior successful results. Percentile bounds and disjoint band shares are shown
side by side, with sample-size and title/workload caveats; no winner or aligned
timeline is claimed. Both reports use the same bounded decoder.
