# Heimdall B58 · 0.9.40 Bifröst QA

## Source selection

The standard build ships without an external transport. Live monitoring defaults off.
Use **Tools → Frame monitoring**. Live, HUD and storage switches are independent.
Existing recordings and linked Peanuts Native or Xendroid+ reports remain visible.
Technical PDF export retains its own opt-in for traces and package names.

| Situation | Automatic | ClusterTune | Presented FPS |
|---|---|---|---|
| Active Auto Tune, measured rate | Report tuned app | Report tuned app | Pause |
| Active Auto Tune, no valid rate | Wait | Wait | Pause |
| Visible provider, unknown or denied state | Wait | Wait | Wait |
| Inactive or undetected ClusterTune | Use permitted transport if available | Wait | Use permitted transport |
| No plugin or no consent | ClusterTune only | ClusterTune only | Unavailable |

ClusterTune can ask for authorization. After granting access, use Retry.
The API identifies a tuned package. It does not independently confirm foreground identity
or reading age. The guard checks before starting and again between polls. It cannot
provide exclusive ownership of system counters. A late change between checks or
a provider performing cleanup can still affect counters. Avoid changing Auto Tune
during a presented FPS recording. Check diagnostics for source transitions.

The frozen [B57 transport contract](B57-FPS-PLUGIN.md) still applies. Source checks
are separate from the provider deadlines. No transport availability request runs
on the UI thread. The consent switch gates transport use at runtime. It cannot
isolate optional Gradle build logic or provider class loading. Use a clean checkout
for standard builds. The optional module is ignored by Git and absent from the source
revision hash. Record its own version separately when testing a local build.

## Interpreting a recording

- Surface interval mean uses total frames divided by observed duration. Coverage
  counts valid intervals against the recorded session duration. Gaps remain missing.
- ClusterTune displays a poll mean. The time of a poll is not the time of a guest frame.
- Analyze separates successive app, source or backend segments. No combined mean
  is exported for mixed recordings. Imported aggregates stay at full-run scope.
- Live Diagnostics can show display interval histogram bin labels only when
  consecutive snapshots agree with the entire frame delta. P99 needs 100 observations.
  These provisional bins are not persisted. No guest 1% lows are inferred.
- Live offers sensor intervals of 500 ms to 5 s in half-second steps. Balanced
  defaults to 1 s on a fresh install. Existing saved intervals remain in effect.
  FPS polls have a separate two-second delay after work completes.

## Mac and Odin acceptance

Use JDK 17, Android SDK 36 and build tools 36.0.0. From the clean project root
run `bash scripts/build_odin_qa.sh`. Also verify the release QA variant with
`./gradlew :app:assembleReleaseQa`. Use the same signing key as prior QA builds.

1. Open a B57 recording and a saved HUD profile after updating. With monitoring
   off, check that current readings disappear and historical reports remain.
2. On the clean build confirm no optional transport switch. Test denied access,
   inactive Auto Tune and valid Auto Tune. Check that the selected package matches
   the intended game before comparing results.
3. In a separate reviewed provider build, verify default-off consent, source
   selection, foreground changes, repeated stop/start and loss of availability.
   A failed FPS session must leave hardware recording usable.
4. Launch Eden first and start from the tile. Repeat with Peanuts Native.
   Check the six- and eight-reading presets, locked Canvas and Compose, rotation,
   touch-through, restore, minimized timer and notification stop.
5. Exercise HUD-only and save-only FPS settings. Compare a linked report with
   a single presented stream. Confirm no combined guest/display rate and no
   FPS report content without export consent.
6. Run a 30–60 minute endurance recording. Compare the same scene with monitoring
   disabled and enabled. Record missed deadlines, process PSS, external process
   costs and gaps. Verify interrupted recovery and a subsequent clean restart.
