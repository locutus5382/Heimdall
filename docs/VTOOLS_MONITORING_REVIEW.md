# VTools / Scene source review — Heimdall analysis and HUD

Reviewed source: https://github.com/ramabondanp/vtools_en
License: GPL-3.0; ideas only, **no imported VTools code or graphics**.
This note records observed source behavior, not a validation of VTools accuracy
on AYN Odin 2 Portal. VTools README requires root + BusyBox and warns that
hardware controls may affect device startup.

## Borrowed concepts, independently implemented

- `CpuLoadUtils.java` reads per-core `/proc/stat`; Heimdall already has
  read-only `CpuStatParser`. An optional configurable HUD metric now displays
  the *highest valid sampled core* alongside aggregate CPU load. Those are two
  different statistics and must never be swapped.
- `FloatFpsWatch.kt` renders a small floating status monitor and offers
  recording controls; Heimdall retains its single recorder, WindowManager
  overlay, Quick Settings control and minimized edge dock. Keep the HUD
  recording indicator, elapsed time, up to 8 actual metrics and distinct
  TOUCH LOCK/PIN controls without adding another telemetry sampler.
- `FpsDataView.kt` provides session graphs with switchable temperature,
  utilization and capacity dimensions. Heimdall's linked two-lane view uses
  *separate Y axes and units* but ONE time cursor, and retains source gaps.
- `FpsWatchStore.java` stores session metadata and samples. Heimdall already
  stores SQLite sessions and session-wide user-declared game, driver, fan,
  performance and ClusterTune context. The new timeline renders context
  separately from timestamped, measured CPU policy-cap transitions.

## FPS is not yet a trustworthy Heimdall signal

The VTools FPS pipeline consists of source-specific fallbacks:

1. `GfxInfoFpsUtils.kt` calls root shell `dumpsys gfxinfo <package>
   framestats`. These frames are the Android UI rendering pipeline of an
   app, not necessarily native/game frames rendered within Eden's guest GPU.
   The helper also calls `dumpsys gfxinfo <package> reset`, a mutation of
   system diagnostic state.
2. `FpsUtils.kt` reads vendor display `measured_fps` nodes
   (`sde-crtc-0`, `fb0`) or FPSGO. Display scanout/refresh is not evidence
   of emulator-produced frames; paths may be absent or access-restricted.
3. `SurfaceFlingerFpsUtils2.kt` uses private `service call SurfaceFlinger
   1013`, an unstable, undocumented binder transaction without a
   process/window/game identity guarantee.
4. `FpsUtils.kt` returns **1f** when an FPS reading is unavailable, and
   coerces some reported 0 values to 1. Heimdall must NEVER reproduce this.
5. The VTools overlay uses a one-second Timer, separate shell FPS requests,
   CPU/frequency probes and writes history inside `updateInfo()`; on an
   8-GiB handheld this is not acceptable as an additional independent
   recorder alongside Eden.

Consequently, do not add `FPS` to Heimdall's recorded columns/HUD as a
plausible-looking estimate based on refresh rate, GPU load or SurfaceFlinger.
Do not request root/Accessibility access just to produce an FPS readout.

## Evidence contract required before adding FPS recording

A future FPS provider must supply, for each record: game or process identity,
specific renderer/frame definition, monotonically timed frame events or
validated interval counts, collection API/permission, sampling interval,
origin/provenance, freshness/error status and independent replayable tests.
Prefer a public, supported source or explicitly user-supplied data export.
`null`/UNAVAILABLE is the only acceptable output when those conditions
cannot be established. Never conflate Android composition FPS, display Hz,
Eden's own on-screen frame counter or guest game frames.

An Eden-owned, consented export of timestamped **game** frame metrics
would be worth investigating separately. It must not depend on screenshot
OCR or a permanently running shell sampler in the HUD.

## Release gate

- Check power/CPU overhead with Eden running on the base Odin 2 Portal.
- Verify 6–8 HUD metrics remain legible and do not obstruct game input.
- Check peak-core values against the same captured per-core sample, never
  game-thread attribution.
- No VTools GPLv3 source or graphics are imported by this patch. The
  proposed AGPL-3.0 project license does not itself settle source provenance:
  resolve the potentially GPLv2-only PULSE-derived HUD host before distribution.
