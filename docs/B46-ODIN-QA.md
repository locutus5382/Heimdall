# Heimdall B46 · Odin QA

Build 46 includes the B41 palette and the subsequent HUD, comparison, print and companion changes. This is a device-test build. The engine is still the sensor authority. The HUD controls choose displayed readings and leave recording cadence and storage alone.

## Device checks

1. Install over B41 using the same debug key. Confirm existing runs, custom metrics and saved slots 1–3 remain usable. Check the build revision under Tools.
2. In Live → HUD Studio select Thin ribbon. Compare Fit and 1:1, then enable the overlay, lock it and verify game touches pass through. The single-row path requires compact lock, adequate width, no graph, no alert and the Compose renderer. A narrow display uses more rows. Check unlock after rotating and moving to each corner.
3. Save a profile, rename and copy to an empty slot. Change metrics at capacity, replace a slot and restore the original preset. The grid/table show up to 12 items and the ribbon up to 16. Use the Order editor to put important fields first.
4. Record the same repeatable scene twice with different durations. Compare full windows, then choose Match durations. The longer window keeps its start and drops its tail. Check the shaded tail in elapsed view. Progress view changes only chart coordinates. Use Expand charts on wide screens.
5. In Compare → Export, check the page preview and export Quick, Full and Technical PDFs. Print in grayscale. Verify that blocked changes remain blocked and that actual gaps in the traces stay blank. The technical report can optionally include settings labels and linked summaries. Avoid sharing private labels. A/B charts are based on the recorded windows even when the screen shows relative progress.
6. In Tools verify ClusterTune and grant access in that app if prompted. Turn on start snapshots, record and inspect Analyze. Repeat with access revoked. A target FPS is only a target. Snapshot capture is disabled by default, with a bounded wait at start and no recording loop.
7. Select a saved run and open Analyze → External. Import the corresponding Peanuts JSON or Xendroid+ ZIP. Check duration and game before explicitly linking the summary. Reopen Analyze, verify the linked summary, and unlink it. No attempt is made to align independent timestamps.
8. Check PULSE and Eden launch actions for installed editions. The standard and nightly package IDs are used. Tagging updates the recording draft and respects its one-session setting. It does not detect or alter tuning.
9. On the base Odin, repeat the same scene after warm-up with Heimdall off, recording only, ribbon and extended grid. Compare available RAM, temperature, power and game-side frame stability over 30 minutes. Test background/foreground transitions, screen off/on, low-memory recovery and long-run exports.

## Integration references reviewed

| Project | Source revision | Implemented boundary |
| --- | --- | --- |
| [ClusterTune](https://github.com/AurelioB/ClusterTune) | eaa4f55 | Read-only state.get, optional start snapshot, Auto Tune target |
| [PULSE](https://github.com/keiretrogaming/pulse) | dca19d9 | Launch and tags. Its SurfaceFlinger present cadence is distinct from guest FPS. |
| [Peanuts Native](https://github.com/igawa6/peanuts-native) | a5ff159 | JSON v1 average, reported 1% low and history. Only a summary is linked. |
| [Xendroid+](https://github.com/phforner0/Xendroid-Plus) | 33a6acb | ZIP v1 with per-frame histogram. Optional guest median comes from the rounded one-second FPS histogram, with 240+ as the open bin. |
| [Eden](https://github.com/eden-emulator/mirror) | 66dd750 | Launch and tags. Internal JNI statistics are not a verified cross-app feed. |

No privileged shell, accessibility, Internet or broad package visibility permissions have been added. There is no live guest-FPS bridge in this build. External summaries and start metadata are local preferences keyed by run ID and start timestamp. They are separate from SQLite sensor data.
