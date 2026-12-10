# Heimdall: lessons from VTools/Scene, without source reuse

Source reviewed: [ramabondanp/vtools_en](https://github.com/ramabondanp/vtools_en),
branch `master`, 10 December 2026. **That repository is GPL-3.0
licensed.** This implementation is original and imports **no VTools source
code, layouts, graphics, scripts, classes, packages or binary assets**.

## HUD and graph ideas independently applied

- `FloatFpsWatch.kt` gives one principal reading strong typographic emphasis,
  with smaller CPU/GPU context and a session recording indicator. Heimdall
  retains its existing **up to eight user-configurable HUD slots** with touch
  lock and minimized edge dock. Added **Busiest CPU core** as an optional
  current-sample slot rather than replacing real aggregate CPU load, as
  VTools sometimes does when its assumed big-core load exceeds a threshold.
- `FpsDataView.kt` plots a primary history with selectable secondary
  temperature, utilization or battery curves. Heimdall's linked inspector
  uses **two independently scaled measured lanes** with the existing shared
  monotonic time cursor. This avoids comparing MHz and °C on a false axis.
- `FpsWatchStore.java` associates performance history and a named session.
  Heimdall already has SQLite sessions and persisted run-context labels.
  The new context timeline distinguishes **user-declared setup** at the
  actual session beginning from **device-observed CPU policy cap events**
  at recorded elapsed timestamps. It does not invent mid-run mode switches.

## Why VTools FPS cannot be adopted directly

VTools `SurfaceFlingerFpsUtils2.kt` tries a privileged `gfxinfo` route,
`/sys/kernel/fpsgo/fstb/fpsgo_status`, and the private Android
`service call SurfaceFlinger 1013` shell interface. The floating HUD
`FloatFpsWatch.kt` uses that reader on a separate one-second timer.
The upstream code can substitute `1f` (1 FPS) when it cannot read the
source, and some modes do not identify the game process reliably.

These paths **do not establish verified Eden game FPS on a non-root
Odin 2 Portal**. A screen's refresh rate, app UI frame timing,
SurfaceFlinger layer composition and actual emulator game FPS are not
interchangeable measurements. Android FrameMetrics for Heimdall's own
window would measure Heimdall, not Eden. Do not copy upstream shell/privilege
logic or start a parallel live sampling loop.

## Future FPS evidence contract (not claimed as implemented)

Only enable FPS in the HUD/recorder if a source can provide all of:

1. Verified identification of Eden's *actual game frame* source, rather than
   display compositor or Heimdall UI frames.
2. Monotonic timestamped readings, valid 0–reasonable FPS range, explicit
   unknown for gaps/errors, no fabricated 0/1 fallback.
3. Clear source/provenance and per-session game/driver annotation, plus
   permission and overhead testing on the real device.
4. Read-only, non-root, offline capture that does not alter emulator
   performance or require shell access outside the app sandbox.
5. Tests demonstrating source attribution across game switches, foreground
   changes, pause/resume, process death and variable refresh rate.

If Eden exports a documented FPS trace or accepts a trusted local
instrumentation integration in the future, implement a **separate
source-qualified adapter**, then extend the immutable DUKO observation
schema with clear sensor provenance. Until then the UI should say
**FPS unavailable**, not pretend CPU/GPU utilization predicts FPS.

## Non-goals

No root, BusyBox, Magisk, hidden SurfaceFlinger transactions, global
AccessibilityService, governor modifications, thermal protections bypasses,
charging modifications, VTools GPLv3 code incorporation or invented game FPS.
