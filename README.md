# Heimdall 1.0.0-rc9 / Build 68

Open **Live → Get started** to add the Record and HUD tiles, apply a starter ribbon or create a named game profile. Reopen the guide with **Setup**.

[Mac build with the optional FPS plugin and Odin checks](docs/B68-ODIN-BUILD.md)

[Polar Flare Ice, chart controls and Odin checks](docs/B66-POLAR-FLARE.md)

[Run library, export folders, clock overlap and Odin QA](docs/B65-RUN-LIBRARY.md)

[Game profiles, Mac build and Odin checks](docs/B64-ODIN-RC.md)

Open **Live → Game profiles** to reuse a setup or **Runs → ••• → Copy to game profile** to start with a previous recording. Gameplay review now streams FPS intervals. **Tools → Diagnostics → Memory & CPU** compares HUD modes within a run.

[Gameplay review, A/B efficiency, CSV and Odin checks](docs/B63-GAMEPLAY-REVIEW.md)

Open **Analyze → Results → Gameplay review** or **Compare → Gameplay A/B**. Choose measured gameplay intervals or all device samples, trim warm-up time and inspect synchronized traces. The review works on saved evidence and adds no live polling.

[Game tracking, timed recording and Odin checks](docs/B62-GAME-TRACKING.md)

Follow recorded game keeps one FPS target through temporary app switches. Choose a package in Tools → Frame monitoring or start a recording over the game. Live offers a stop timer and bookmarks. Analyze → Results shows saved markers. Select a minimized layout in HUD Studio → Appearance.

Enable monitoring under **Tools → Frame monitoring**. The **Show FPS in HUD** switch is also available in **HUD Studio → Metrics** and in the expanded overlay's metric drawer. It changes visibility independently of saving. During a recording, **FPS —** means no current reading. The minimized timer stays compact.

For an app-switch check, record a moving game scene and then switch to another app and back. Presented FPS requires two consecutive valid samples for one foreground app and layer. Check Live or Frame monitoring for the current reason when no reading is available. A failed monitor retries after ten seconds. Tap Retry in Frame monitoring to retry immediately. Opening Heimdall can itself change the foreground app.


Choose **HUD Studio → Appearance → Gameplay renderer → Native Canvas** to test the Android View overlay. Automatic keeps Compose during validation. See [B60 native HUD and Odin QA](docs/B60-NATIVE-HUD.md) for the controls, build instructions and memory comparison.

See [B59 analysis and Runs QA](docs/B59-ANALYSIS.md) for recording selection, shared FPS windows and export behavior.

Build 63 retains **Tools → Frame monitoring → Enable FPS monitoring**. It defaults to off. Switch it off during a run to clear the live reading and cancel polling without stopping device telemetry. Already saved data stays with the run.

- While enabled, the visible settings page previews the provider. Only a recording can save readings or show them on the recording HUD. The module sleeps outside both lifetimes. Saving and HUD visibility are independent.
- See [B58 monitoring and Odin acceptance](docs/B58-MONITORING.md). The standard checkout has no transport. Only a discovered optional transport exposes the consent setting. Automatic checks Auto Tune before starting the presented FPS source.
- SURFACE_LAYER shows the change in one foreground layer's cumulative frame count divided by monotonic elapsed time. The provider requests `-clear -enable`, then `-dump` about every two seconds, then `-disable` and stop. A foreground switch, ambiguous layer, reset or invalid interval requires another baseline. This measures layer activity, which can differ from emulator guest FPS.
- The separate CLUSTERTUNE option reads existing Auto Tune measurements through the companion API. It never starts Auto Tune. A pending Android IPC call can finish after cancellation. Its late result is discarded.
- Analyze → Results and Compare align observations to the active analysis window. A three-page comparison PDF can include the traces and package names by explicit selection. Mixed sources, packages or backends retain source labels and suppress the combined mean. Imported emulator reports stay separate.
- On Odin, check the disconnected state, opt-in and off during recording, repeated toggles, foreground switches, stop and restart, HUD lock and minimized mode. Inspect saved labels and export both with and without the package option. Compare memory and recording gaps in the same scene with monitoring off and on.

- Runs shows recorded game and emulator tags. Use Name or Rename to set a local label up to 48 characters. Save a blank name to restore the default. Search covers loaded names, tags, dates and IDs. Local names stay outside reports and exports.
- In Analysis, the run picker includes all loaded runs and can load older entries. An empty time range offers Retry range and Return to full run. Selected CSV export requires a matching run and time window.
- In HUD Studio, use Appearance, Metrics, Order and Profiles alongside the demo. In landscape the editor scrolls independently. Check saved profiles and the real overlay after changing metrics.
- In Compare, select A and B. Each pair of bars shares its own scale. Select a row to inspect its chart. Noncomparable runs show no delta.
- Under Hardware, select a core to inspect its trace, or open Clocks for paired CPU and GPU charts. In Explore, Linked metrics has an A/B signal selector and Swap. In Results, tap a minimum or maximum timestamp to return to the charts.
- Live shows up to three recent runs while idle. Analyze opens that recording and Compare sets it as the baseline. During recording, select a trend to expand the last 60 observed samples. Gaps remain visible.
- In Results, tap a card with a peak time to move the shared cursor to that reading. The charts show nearby bucket averages, so a raw peak can exceed the plotted value.
- Runs combines search and status filters in landscape. Clear removes the search term without changing the filter.
- Record and Stop share one HUD slot. Look for a circle to start, a square to save, and an open padlock to restore touch controls.
- Analysis opens with four measurements and synchronized charts. Tap a chart heading for overlays, the run number to switch recordings, or Zoom & details to step through samples.
- Check control spacing and touch-through over a bright game and a dark launcher. Check A/B conditions, controller focus and chart labels at larger font scales.
- Inside Heimdall use L1 and R1 to cycle tabs, X to open Runs, Y to toggle HUD Studio, and B to go back. These shortcuts pause while editing text. The overlay leaves controller focus with the game.
- In Runs, tap Newest or Longest to reorder loaded recordings. Search and status filters still apply.
- The minimized HUD keeps the timer and recording state. Live retains four readings per chart point. When Android asks the hidden app to trim memory, inactive comparison plots can be reloaded from Compare. Saved runs, selections and reports stay intact.
- A missed HUD Stop can be retried after five seconds. The command carries the displayed session ID. An old Stop cannot finalize a later recording.

### Mac build and Odin checks

Run `bash scripts/build_odin_qa.sh` from a clean checkout of `feature/b56-modular-fps` with JDK 17, Android SDK 36, Build Tools 36.0.0 and Python 3.9+. Use `--install` with a connected Odin to update the existing installation. Keep your local debug signing key.

1. In Tools, check Build 56 and the revision against your checkout. Test shoulder navigation, text entry and Back.
2. Start a HUD recording over a game. Change presets, restore Custom and reorder readings. Lock, unlock, minimize, restore and hide the HUD. Verify one continuous saved run.
3. Start another run. Tap Stop twice quickly and verify that only the current run is finalized. Start a third run and verify that it remains active.
4. Compare two saved runs. Send Heimdall to the background, then return. Reload charts if offered and check that the run IDs and selected windows are unchanged.
5. For performance testing repeat the same scene with the same emulator, graphics settings, cadence and cooling. Compare memory use and sampling gaps with the HUD expanded, minimized and hidden.

## Horizon QA / Build 35

Results shows the leading DUKO finding and its limitation. Jump to the finding or step through events in the selected range. Tap or drag horizontally across the charts to inspect the same elapsed time. Details shows up to twelve device signals with the time of each nearby bucket average. Peak buttons jump to the recorded maximum timestamp. The average at that time may differ from the raw maximum.

Compare highlights eligible changes in time averages from A to B. Tap a highlight to inspect the signal. Open Conditions to review recording intervals, window durations, declared settings and opening CPU temperature averages when available. A solid line identifies A and a dashed line identifies B. The two windows start at zero on the comparison axis.

These views reuse recorded data. No additional device sampling is required. Android compilation and on-device checks are pending.

## Horizon QA / Build 34

Open the sliders on the expanded HUD. Record and Stop remain available below the drawer.

- **Metrics** lets you select up to eight readings. Swipe across the presets for Gaming, Thermal, Battery, Pressure and Eight cores. Custom returns to the readings and order saved before the first preset. This also works after restarting the app. Remove a reading when full to reveal available groups.
- **Order** lets you drag a handle or tap arrows. A drag saves once on release.
- **Display** offers pinning, labels, CPU history, category colors and text shadow. Hide HUD removes the overlay while recording continues. Use the Heimdall Quick Settings tile or Live to restore it.

Battery runtime uses current discharge and remaining charge when available. It can change with load. Android compilation, instrumentation and device checks are pending.

## Horizon QA / Build 33

The expanded HUD keeps Record or Stop beside the metric selector, touch lock and edge dock. Stop saves the current recording. Use the sliders to choose up to eight displayed metrics or pin the position. The padlock passes touches through to the game. Tap the separate unlock chip to regain control. Tap the minimized timer to restore the HUD. Drag it to reposition it. HUD Studio simulates recording and keeps display preferences.

Live shows up to 60 samples observed while the screen is open. Tap CPU load, GPU load, CPU temperature or battery draw to change the chart. Returning to Live starts a fresh chart. Use Analysis for recorded history.

Android compilation, instrumentation and on-device testing are pending.

## Obsidian QA / Build 32

The active V2 interface uses neutral Obsidian surfaces, orange CPU/primary, cobalt GPU/run B, yellow thermal/caution and coral stop/error. A/B charts use line pattern as well as color. The landscape A/B result workspace pins the header and gives the metrics and traces independently bounded scroll regions; narrow/short layouts and expanded setup/export use page scrolling. Tap a metric to select its historical trace. Battery power reuses the exact observation accepted by the existing energy accumulator; all 12 comparison metrics now have bounded historical timelines from the same existing read pass. No additional polling or schema changes.

The Live recorder shows only the valid start or stop action, with HUD launch directly accessible. Single-run analysis has persistent section navigation, shared zoom/cursor, collapsed chart details and a separate external report view. The HUD uses high-contrast controls and compensates backdrop alpha for the Android window alpha limit without changing that limit. Studio models locked window opacity in its demo. Existing custom preferences remain unchanged. Version 0.9.12-obsidian-qa (32) is a source-level candidate; compilation, instrumentation, actual device UI and performance tests are required.

# HEIMDALL

**Read-only, offline Android handheld performance monitoring and DUKO analysis.**
Heimdall explains observed CPU, GPU, memory, power and thermal behavior; it
does **not** estimate FPS, modify device frequencies, require root or upload data.

**Consolidated local QA branch:** [`qa/v097-mac-local`](https://github.com/locutus5382/Heimdall/tree/qa/v097-mac-local)  
**Application ID:** `com.locutus5382.heimdall`  
**Earlier source version:** `0.9.20-horizon-qa` (versionCode 40)
**Status as of 14 December 2026:** Odin QA candidate, **not** a public release or an
Odin 2 Portal hardware-verified release.

The default `main` branch is still a README-only bootstrap; **do not** build
or install it as if it were the active application.

## Open-source licensing (candidate; no public APK distribution yet)

Heimdall-authored code is being released under the **GNU Affero General Public
License version 3 (AGPL-3.0-only)**; see [LICENSE](LICENSE).
Existing dependency licenses and third-party authors' rights remain intact.
The HUD host has a new attachment-scoped implementation with lifecycle tests,
but the entire HUD still needs provenance clearance.
The new per-frame histogram analyzer adapts AGPL-licensed Xendroid+ code
with pinned-source attribution and tests. **It does not read or claim game FPS.**

**Release blocker:** the Compose HUD host is documented as potentially derived
from GPLv2-only PULSE code. Compatibility and source ownership must be
resolved or that implementation replaced and reviewed **before distributing
a combined AGPL APK**. A public repository and successful CI do not clear
this issue. Read [NOTICE.md](NOTICE.md),
[licensing release gates](docs/OPEN_SOURCE_COMPLIANCE.md) and
[source provenance](docs/SOURCE_PROVENANCE.md).

## Brand identity — Sentinel / Horizon

The approved Horizon variation (option 05) is Heimdall's app mark: a smooth helmet, angular wings, segmented halo and rising horizon. The Android launcher
(normal and round adaptive icons), Android themed icon, notification and
Quick Settings tiles use related vector artwork; the application shell
uses the colored mark in landscape and portrait. Cyan and ice-blue on
deep charcoal are the primary colors. No bitmap or animation is required.

## HUD Precision / Build 31

The existing Compose overlay owner and recorder remain the default. The
Ribbon becomes compact when locked, with short inline labels where space
permits; Instrument Table uses fixed, right-aligned monospace readouts.
Width/row planning considers the display size, selection, font scale and
available height. Extremely small or unusual windows still require visual QA.
Six persistent anchors plus free drag are available; minimizing does not
replace the full HUD position. Minimal (3), Standard (6), Full (8) and Custom
density options are separate from Gaming/Thermal/Pressure/Core presets.
CPU policy IDs 0–7 have current/ceiling/restriction readings, not assumed
cluster names. Unavailable policies remain unknown. Battery time is an
instantaneous qualified remaining-charge/current estimate, never a promise
of remaining gameplay. Optional shadow, locked preview and collapsed
custom metrics are available.

Experimental Canvas readouts replace only the locked metric block, not
the Compose host, controls, graph, safety alerts or independent unlock chip.
Reused paints and cached text placement avoid repeated measurement during
draws. Diagnostics report CPU-side draw-dispatch counters/time for each path,
not GPU time or a performance benchmark. Default remains Compose; compare
equal-duration controlled runs on Odin with PSS, CPU time and recorder timing.
No new permissions, database changes or sampler.

## Peanuts Native integration / Build 30

Analyze → External report accepts user-selected Peanuts session-report v1 JSON (64 KiB, 120 history points maximum) or the existing Xendroid ZIP. Peanuts A/B shows reported scalar values and qualified descriptive deltas; mixed-source review shows distinct FPS versus guest-interval evidence without converting or ranking. Imported reports are transient, unauthenticated, not merged into device runs, and not live FPS. The retained FPS history uses point order, not invented timestamps. See docs/PEANUTS_REFERENCE.md.

CPU policy charts use existing stored current/ceiling/hardware clocks, without a new sampler or SQLite migration. History snapshots are reused until a real sample changes and not materialized for the minimized HUD. Diagnostics additionally report readable GPU max_gpuclk and Heimdall-only RSS categories. No new Android permissions.

## Product

- **LIVE:** start/stop-and-save one foreground recording; real-time evidence and
  HUD launch. Recording, notification and Quick Settings share one recorder.
  The native **ADD HUD QUICK TILE** action helps install the independent HUD
  control in Android Quick Settings.
- **HUD:** one configurable, WindowManager-hosted Compose overlay with up to
  eight measurements, adjustable font/opacity/width, independent position
  pinning and icon-only touch lock. Its separate unlock control remains
  reachable in touch-through mode. The HUD is not another data collector.
- **ANALYZE:** DUKO results-first presentation, evidence coverage, medians,
  P95, extrema and timestamps; connected source-qualified CPU/GPU charts,
  synchronized inspection cursor, range controls, 1×–8× chart zoom/pan,
  CPU core/policy behavior, residency, thermal trends, PSI and event timeline.
- **EXTERNAL RUN REPORT:** Optional on-device import of user-selected Xendroid+
  run-report ZIPs in Analyze; reports verified histogram-bin bounds only,
  without joining recordings or claiming an authenticated FPS source.
- **RUNS & COMPARE:** SQLite-backed sessions, original evidence export,
  optional elapsed-time 2–6-run CPU/GPU overlays, qualified A/B and multi-run
  comparisons and offline DUKO comparison reports.
- **TOOLS:** read-only diagnostics (including prior Android process exits
  and app memory evidence), user-declared test conditions, optional
  ClusterTune read-only status and HUD Studio.

Unknown, missing or denied measurements remain **—**, never invented zero.
Correlation does not prove a specific throttling cause. Thermal trends are not
the same as official Android thermal headroom.

**Odin QA additions:** the minimized edge dock, one-tap recovery after process
loss, and recorder-safe idle HUD service cleanup are included in this QA
candidate. They still require physical Odin/Eden acceptance testing.

## Current sampling and analytics update

New sessions offer Precision (1s), Balanced (3s, default) and Lightweight (5s).
The interval remains fixed through START/STOP and is recorded in existing SQLite
metadata; historical 2s recordings are unchanged. HUD freshness and continuity
allow the active five-second cadence without treating normal ticks as outages.
Thermal-headroom API limits and all other source-specific restrictions remain.
Results display actual saved cadence and two synchronized load/temperature
charts side by side when width permits. No synthetic resolution or live FPS.

A/B results include separate cyan/violet session cards, signed B−A absolute
and relative changes, paired metric bars and optional elapsed-time traces.
On wide displays the matrix is adjacent to a two-lane CPU/GPU load and temperature chart panel with a shared elapsed-time cursor; narrower displays stack them. Original cadence differences are disclosed. The two selected windows are read only on demand. No frame alignment or
causal winner inference. HUD defaults to Ribbon on new profiles, uses
category colors or white values, and offers an optional bounded CPU graph
(default off). Existing profile settings remain readable.

## Horizon audit QA (Build 29)

This candidate removes the redundant A/B foundation scans by extracting
bounded chart data during the original two sequential analyses. Exact
statistics retain primitive doubles and use the same percentile definitions.
Analysis checks cancellation during cursor scans and between metric summaries.
Battery-terminal discharge statistics participate in qualified A/B and
multi-run comparison. Hidden overlays do not prepare render snapshots;
visible overlay preferences are cached and changes coalesced. Android
touch-through uses the system's maximum obscuring opacity minus a margin
(the unlock chip remains touchable). Live sample updates no longer invalidate
non-Live screens. Command acknowledgement timers are cancelled on acknowledgement.
Custom A/B window fields are reachable. Original recordings and permissions
are unchanged. Run the existing local QA script; build and device validation
are mandatory before claiming measured performance improvements.

## Horizon interface refinement (Build 28)

The active V2 interface uses compact icon navigation, per-destination
saveable UI state, consistent charcoal surfaces and cyan/violet/amber
semantic colors. Live has accessible 1/3/5s selection cards and expanded
device readouts. Runs uses a lazy archive with search/filter of loaded runs.
Compare prioritizes results after a comparison and retains editable run
selection, separate A/B colors and selected-run metadata. Tools separates
diagnostics, ClusterTune and HUD Studio. HUD Studio is directly reachable
from Live, uses the production renderer on a full-width dark/bright preview,
groups metrics by category and places permission/overlay controls first.
The preview is simulated and never starts a service or samples sensors.

The Android instrumentation tests track the updated navigation and preview.
Comparison traces load automatically when a requested A/B result is displayed;
no extra sampling is performed. Charts scale to visible observed extrema and
flat signals use a nonzero display axis. Live and detailed-statistics grids
adapt to available width. Visual acceptance and build execution remain
local-device gates.

## HUD profiles and expanded evidence

The production HUD offers individual CPU cores 0–7, CPU and memory PSI
(10-second averages), battery voltage, Android thermal status, recording time
and saved-sample count in addition to the prior metrics. All use existing
recorded samples; unsupported values stay unknown. Four predefined metric
sets (Gaming, Thermal, Pressure, Eight cores) and three persistent appearance
slots are available. Loading a profile preserves touch-lock and window
coordinates. Metric labels and CPU history are optional; zero panel opacity
is supported. Slots are local-only and do not alter recording settings.

Single-run results include a source-qualified statistics panel with min,
arithmetic mean, median, P95, max, extrema timestamps and coverage; expanded
mode includes time-weighted mean, standard deviation and valid sample count.
Imported Xendroid A/B interval shares now use paired cyan/violet bars and
percentage-point deltas. Imported evidence remains separate from device runs.

## v0.9.7 local integration QA

- Consolidates the v0.9.6 feature stack onto one Mac QA branch, preserving
  the older application branch and its history.
- Fixes the previously failing AndroidX owner lookup imports in the HUD
  lifecycle instrumentation and adds independent-attachment regression coverage.
- Guards synchronous HUD preparation, content setup, activation and detached
  cleanup failures; preserves failed WindowManager detach ownership and records
  forensic breadcrumbs. This does not claim all asynchronous Compose errors
  or Android low-memory exits can be prevented.
- Local wrapper and QA gates replace automatic CI. Device tests and public
  distribution clearance remain outstanding.

## v0.9.6 runtime-aware QA

- Setup offers Eden, Eden Nightly, Eden Duo, Peanuts Native, native Android, ARMSX2, ARMSX3, Xendroid Plus and the existing emulator catalog. No automatic app detection or new permissions.
- Compare qualifies mixed-runtime device measurements without inferring an FPS or gameplay winner. Existing stored labels and sessions remain compatible.
- See [cross-runtime telemetry plan](docs/V096_RUNTIME_TELEMETRY.md).

## v0.9.6 thermal evidence QA

- Thermal analytics reads existing timestamped Android headroom and status, summarizes normalized distance to severe pressure and counts simultaneous observed CPU policy restrictions. No new polling or schema.
- Missing numeric headroom remains unknown; Android status provides qualitative fallback only. No causal game throttling or FPS inference.
- See [advanced telemetry source review](docs/V096_THERMAL_AND_FPS.md).

## v0.9.5 lightweight QA

- Historical v0.9.5 offered Standard (2s) and Lightweight (3s); superseded for new sessions by 1/3/5s above. All START controls use the same local next-session preference.
- Cadence is locked per session and written atomically to the existing SQLite interval field. DUKO analysis reads that field. Lightweight reduces nominal read/write frequency by one-third, not measured CPU/RAM by one-third.
- Less frequent sampling can miss brief changes. Use Precision for higher-resolution analysis.

## v0.9.5 stability QA

- Preserve the normal 2-second cadence; skip consumed deadlines and wait a full interval after an overrun instead of issuing catch-up reads.
- Disabled HUD does not build graph snapshots or evaluate alerts; window-detachment ownership remains intact.
- Diagnostics add managed heap and Android's device memory-pressure flags on demand, not in the sensor loop.
- See [Odin stability acceptance](docs/V095_STABILITY_QA.md). Hardware impact is not yet certified.

## v0.9.4 analysis and HUD refinements

- **CPU bottleneck inspector** independently shows aggregate utilization, the
  most-leading sampled core, highest observed individual-core peak and
  recorded policy caps. A busy core is not proof of game-thread causation.
- **Two linked chart lanes** allow choosing real sensors with separate unit
  scales and one elapsed-time inspection cursor.
- **Session context timeline** distinguishes user-declared game, driver, fan
  and ClusterTune test setup from genuinely timestamped CPU-policy events.
- **Optional busy-core HUD metric** uses the existing per-core CPU sample;
  it is not enabled by default and adds no polling.
- **FPS remains unavailable without a verified game-frame source.** Older
  VTools/Scene root shell, SurfaceFlinger and vendor display FPS counters
  cannot establish true Eden guest game FPS. See
  [VTools source review](docs/VTOOLS_MONITORING_REVIEW.md).

## Build and verification — local Mac workflow

Requires JDK 17, Android SDK Platform 36, Build Tools 36.0.0, Python 3.9+
and internet on first dependency download. The checked-in official Gradle
8.11.1 wrapper selects and verifies the distribution automatically; no
system Gradle installation is required.

```bash
bash scripts/build_odin_qa.sh
# On a dedicated Android API 35 test emulator only:
./gradlew :app:connectedDebugAndroidTest --no-daemon
./gradlew :app:connectedAndroidTest -PheimdallAndroidTestBuildType=leanDebug --no-daemon
```

The QA helper runs engine tests, builds debug and optimized APKs,
compiles both instrumentation variants, verifies permissions/ABI and
package identity, then writes and verifies the exact source SHA-256 manifest.
Compiling tests is not the same as executing them. Keep instrumentation on
a dedicated emulator/test device, not a device containing valuable recordings.
The GitHub workflow on this QA branch is manual-dispatch only; no automatic
push or PR builds. Historical branches are retained, not used for development.

The optimized local APK is
`app/build/outputs/apk/leanDebug/app-leanDebug.apk`.
Do not promote to public release until all physical and licensing gates clear.

## Repeated Odin QA installation from a Mac

For repeated test builds **without losing SQLite recordings**, prefer building
locally using one persistent debug certificate over downloading separately
signed CI APKs. Install Java 17, Android SDK 36 and Python 3.9+. The pinned Gradle wrapper is included. In a clean checkout of this development branch run:

```bash
bash scripts/build_odin_qa.sh
# Optional: install to one connected Android device without removing app data
bash scripts/build_odin_qa.sh --install
```

The script verifies the Git worktree is clean, sets the actual source SHA in
the APK Build ID, runs engine tests, both instrumentation compilation checks and the minified `leanDebug` build,
writes and verifies a SHA-256 manifest, and **never uninstalls** the app.
Android's default local debug keystore remains in `~/.android/debug.keystore`
between builds. Do not delete it if you want to update the same package and
retain saved sessions. The first install must also be signed with that key.
If Android rejects an update due to a signing mismatch, use your existing
app's in-app export/backup path instead of deleting its data.

CI artifacts are useful for first installs and source checks, but they are
signed independently in ephemeral GitHub runners. Use their exact-source
checksum manifest and match the build SHA printed in Heimdall Tools.

## Current documentation

- [Odin 2 Portal hardware acceptance](docs/BIFROST_V2_ODIN_ACCEPTANCE.md)
- [Source provenance and open license review](docs/SOURCE_PROVENANCE.md)
- [System architecture](docs/ARCHITECTURE.md)
- [Bifrost V2 architecture](docs/BIFROST_V2_CLEAN_SLATE_ARCHITECTURE.md)
- [Master product blueprint](docs/BIFROST_V2_MASTER_PRODUCT_BLUEPRINT.md)
- [Design language](docs/BIFROST_V2_VISUAL_LANGUAGE.md)
- [Delivery roadmap / original design history](docs/BIFROST_V2_DELIVERY_ROADMAP.md)
- [DUKO foundations](docs/DUKO_FOUNDATION.md)
- [DUKO M1.8 analysis specification](docs/M1_8_DUKO_BCD.md)
- [DUKO insights, range analysis, multi-run and overhead notes](docs/M2_2_K_OVERHEAD_AND_RC_GATES.md)
- [Historical Phase 1 Odin safety/acceptance checklist](docs/PHASE1_V086_ODIN_PRETEST.md)

Prior v0.2–v0.8 milestone-specific notes were pruned from the **active
source tree**. They remain recoverable in the repository's Git commit history
at or before `a0a38d53120b90d2ccf1d656c5f9c0c69c5320ed`; no telemetry, engine, database, test or export source
files were removed by the documentation cleanup.

**Open release gates:** physical Odin/Eden recording and HUD input tests,
stable in-place update signing, and the Compose HUD source-provenance review.
Private use alone does not resolve source license obligations.

Copyright © 2026 Aleksandar Dukovski. All rights reserved, subject to
upstream licensing obligations and the source review above.

### Obsidian shared viewport refinement

The single-run charts now retain the same zoomed viewport while the cursor moves inside it. A cursor outside the visible range pans the shared viewport only as far as necessary; explicit pan controls are available beside the common zoom selector. The analysis tabs remain visible, changing sections returns the body to its start, and alternate trace strokes distinguish signals without color alone. Live detailed load bars are optional. No database or recording engine changes.

Obsidian HUD Studio also includes a user-triggered bright-game preset (85% panel opacity, white values, shadow) that retains the selected metrics, layout and lock state. Continuous chart paths preserve dashed strokes across adjacent observed segments; missing intervals remain unconnected.

### Obsidian final quality pass

Tools has persistent navigation and a Display page for opt-in immersive fullscreen (off by default; edge swipe reveals Android system bars). Runs are newest-first with explicit timestamps and terminal states. Custom run, sampling and analysis controls expose a visible controller-focus ring. Single-run and A/B paths cache geometry by recorded evidence, viewport, axis and measured plot size; cursor-only repaints reuse paths. No change to recorder, overlay permission, database or saved measurements. Actual frame-time/CPU benefit and hardware visual acceptance remain local QA gates.
