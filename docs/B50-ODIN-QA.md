# Heimdall B50 · Odin 2 Portal

Version 0.9.30-bifrost-qa. Build with JDK 17, Android SDK 36 and Build Tools 36.0.0. Run the standalone Mac script or use bash scripts/build_odin_qa.sh from a clean checkout. Use the same debug key as earlier builds to retain local data.

## Recording and overhead

1. Confirm build 50 and its Git revision in Tools. Check a previous recording and saved HUD profile after updating.
2. In Tools → Diagnostics, enable Memory & CPU. The opt-in sampler measures the entire Heimdall process while the recorder is running and the Activity is in the background. It does not identify which game is running.
3. Warm up a repeatable scene. Record at the same sample interval for at least three minutes per mode. Compare HUD hidden, docked, locked Compose and locked Canvas using the same fields, graph and brightness. Repeat in reverse order. Copy the diagnostics after each run. The latest sampled run replaces the previous summary.
4. The first PSS reading follows 10 seconds in a stable mode. Subsequent readings are 30 seconds apart. CPU percentage uses process CPU time per elapsed second, with 100% equal to one busy core. PSS is sampled in MiB. Short peaks between readings can be missed. The diagnostics screen's on-demand reading includes the foreground UI.
5. Check recording continuity, missing readings, missed deadlines and process exits alongside memory. Repeat the scene with diagnostics disabled. Record differences before changing the default renderer.
6. Move and lock the HUD near each edge, rotate and switch between ribbon, grid and dock. Confirm touch-through, unlock, record, stop and profile restore. Reopen Analyze with a selected interval, A/B with matched windows and multi-run traces after backgrounding. Confirm range ownership and file-picker cancellation.

## Imported FPS

Select a run in Analyze → External. Verify the title and duration. Link a Peanuts Native JSON or Xendroid+ ZIP for each run. Relink summaries from B46/B47 once to save typed FPS fields. Unlink removes both fields and summary.

Open Compare → Imported FPS. Peanuts reports provide averages and reported 1% lows. Xendroid+ provides median guest FPS from a histogram of seconds. The 240+ bin is censored. Differences require matching sources and verified matching title IDs in the files, usable durations and a permitted comparison. Check missing fields, different games, incomplete Xendroid+ runs and a mixed pair. Changing the analysis range must leave these external session values unchanged. The imports are user-supplied and cannot prove that two sessions used the same scene.

PULSE and Eden have launch and tag actions. ClusterTune's target remains a setting. This build has no verified live game FPS feed and adds no privileged service.

## Report acceptance

Compare two unequal runs. Check CPU and GPU load, temperature, clock and whole-device battery draw. Confirm that chart breaks remain blank, shorter runs end early and unavailable endpoints show a dash. First and last values are chart bucket readings. They do not prove thermal throttling.

Check Quick, Full and Technical exports with preview, PDF and stacked PNG. Verify all pages are white, both series remain distinguishable in grayscale, and blocked changes stay blocked. Include linked summaries and setup tags only in the Technical report, then export again with both switches off and verify their removal. Reopen the result in a separate viewer. Test long run names and missing sensors as well.
