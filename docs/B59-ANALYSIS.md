# Heimdall B59 · analysis and Runs QA

Build 59 is a source candidate for Android validation. Use JDK 17, Android SDK 36
and Build Tools 36.0.0. From a clean checkout run
`bash scripts/build_odin_qa.sh` and `./gradlew :app:assembleReleaseQa`.
Use the existing signing key when updating an Odin with saved recordings.

## Reading the graphs

- Live keeps up to one minute of visible sensor samples. The expanded metric
  lists minimum, arithmetic mean and maximum for that visible history.
- Analyze uses the recorded sensor window on Android's monotonic clock. The
  session start used for recording FPS can precede the first sensor sample.
  A presented FPS interval spanning either boundary is excluded. Its mean
  uses total frames divided by observed seconds. Coverage uses the selected
  range as denominator. ClusterTune has a poll mean and no inferred duration.
- Select Min or Max to inspect the poll timestamp. The chart draws bounded
  bucket averages. Exact poll extrema can be outside the displayed averages.
  These rates do not establish guest frame-time percentiles or 1% lows.
- Each change of app, backend or source starts a new segment. The A/B overlay
  requires a single segment per selected window and the same measurement type.
  Verify workload, scene, backend and configuration independently. No winner
  is inferred. Progress mode aligns fractions of each window.
- Peanuts Native and Xendroid+ links remain whole-session imports.
  Technical report FPS is opt-in and covers full runs, even if sensor charts
  use a selected range. Mixed runs have no combined FPS line or average.

## Acceptance checks

1. Open a B58 recording. With live FPS disabled, confirm that saved FPS and
   external links remain readable. Test a hardware-only run as well.
2. In Results choose a narrow range. Drag the cursor across FPS and utilization.
   Expand a chart, pinch or select 2×, 4× and 8×, pan, then close. Confirm
   the same selected timestamp on the other charts. Check portrait, landscape,
   large text, D-pad focus and Back.
3. In Runs, favorite a recording, group by game and filter by runtime and
   mode. Search and Select visible apply to the currently loaded list.
   Select two runs in order and choose Compare A/B. Verify A and B identities.
4. Choose different lengths and check both elapsed and progress modes.
   Verify that an interval with missing observations stays empty. Compare a
   ClusterTune run against presented FPS. Separate source summaries must remain.
5. Export a sensor ZIP, cancel the picker, then export again. Check each CSV
   opens independently. The ZIP contains hardware samples only. It is not a
   restorable backup, and excludes linked files, tags, names and FPS history.
6. Use disposable runs to check Cancel and confirmed deletion. Verify the
   selected completed runs disappear, unrelated sessions survive, and
   original external files remain. Active recording rows cannot be deleted.
7. Export Quick, Full and Technical reports. Check the preview and the
   PDF/PNG at normal zoom and in grayscale, including a long name, a partial
   FPS run and a run with no FPS. Toggle linked summaries and polls off and
   confirm the optional details disappear.

The transport interfaces are unchanged. This branch includes no vendor module.
Historical histogram storage and guest frame-time percentiles remain outside
the validated dataset. Device performance and overlay stability require Odin QA.
