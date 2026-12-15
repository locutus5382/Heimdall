# Heimdall 1.0.0-rc1 · Native HUD test guide

Build 60 is a source candidate for the Odin 2 Portal. The native renderer still needs a device comparison before changing the default.

## Build on macOS

Use a clean Git clone with JDK 17, SDK 36, Build Tools 36.0.0 and your existing debug signing key to keep access to older recordings.

```bash
git clone --branch feature/b60-native-hud --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B60
cd Heimdall-B60
bash scripts/build_odin_qa.sh
```

The script runs the engine and app unit tests, builds debug and leanDebug, compiles instrumentation APKs and checks the package identity. The installable QA build is at `app/build/outputs/apk/leanDebug/app-leanDebug.apk`. Use `bash scripts/build_odin_qa.sh --install` with a connected test device to build and install. Confirm build 60 and its revision in Tools.

## Choose a renderer

Open **HUD Studio → Appearance → Gameplay renderer**. Leave Heimdall to see the selected renderer on the next overlay attachment. The Studio preview always uses Compose. The renderer choice applies across profiles.

| Choice | Gameplay overlay |
| --- | --- |
| Automatic | Compose during RC testing, including any existing locked readout preference |
| Native Canvas | Android View with Canvas metrics and CPU graph, standard Android controls and a scrollable metric list |
| Compose | Previous Compose overlay. Turn off locked Canvas readouts for a pure Compose baseline. Enabling them produces the hybrid mode. |

The native HUD uses the existing recorder, visibility and permission checks, window positioning, touch pass-through and independent unlock control. It consumes snapshots and eligible live FPS. It adds no sensor polling. While recording in the dock, a one-second timer updates the indicator. Docking clears the HUD graph buffer. Expanding builds a fresh history. The saved run continues throughout.

## Acceptance checks

1. Open a previous recording and saved profile. Start with **Compact · 6**, then **Extended · 8**. Check Grid, Table and Ribbon in both orientations. Try minimum and maximum text size, opacity, shadow and labels. Verify missing readings show a dash.
2. Launch from Live and from the Quick Settings tile over Eden. Drag by the status or readings. Open the menu, toggle metrics, pin and unpin. Use Studio for reordering, presets and display options. Verify the header keeps REC or STOP available.
3. Start recording. Lock touches, interact with the game through the panel and use the separate unlock chip. Minimize with the arrow, drag the timer to the opposite edge, tap to restore and hide the HUD. Bring it back and stop. Check that one continuous recording was saved.
4. Switch between the game and Heimdall several times, change renderer during a recording and revoke overlay permission. Check for duplicate windows, stale timers and recording gaps. Return to Compose if native rendering fails.
5. Check the CPU graph with missing samples. With FPS off, expect no live FPS. When available, verify the CT or Display label. Disable FPS, stop and restart. The old reading must disappear. Keep the optional transport separate for the baseline.
6. Repeat in Peanuts Native. Review [B58 monitoring](B58-MONITORING.md) and [B59 analysis](B59-ANALYSIS.md) before release.

## Compare overhead

Enable **Tools → Diagnostics → Memory & CPU**. Use the same game scene, settings, brightness, cooling, metrics, cadence and FPS source. Warm up first. Record at least three minutes per condition and repeat in reverse order. Copy the summary before another recording replaces it.

| Condition | PSS in MiB | Process CPU | Recording gaps or input issues |
| --- | --- | --- | --- |
| Hidden | | | |
| Locked · Compose | | | |
| Locked · Hybrid | | | |
| Locked · Native | | | |
| Dock · Native | | | |

The sampler measures the Heimdall process after 10 seconds in a stable background mode and every 30 seconds afterward. Separate processes are outside this figure. Repeat with the CPU graph enabled. Keep Automatic on Compose until repeated tests demonstrate a benefit and the control, recording and visibility checks pass.
