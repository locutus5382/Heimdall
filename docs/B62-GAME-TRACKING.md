# Heimdall B62 · Game tracking and timed runs

## Start a test on macOS

Use a fresh directory, JDK 17, Android SDK 36 and Build Tools 36.0.0. Keep the existing debug signing key to update the app.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall"
git clone --branch feature/b62-game-tracking --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B62
cd Heimdall-B62
bash scripts/build_odin_qa.sh
```

Check build 62 in Tools. The standard checkout includes the read-only ClusterTune integration. Presented FPS requires a compatible external source. No provider is bundled by this change.

## Eden → PULSE → Eden

1. Open Tools → Frame monitoring. Enable monitoring, Show FPS in HUD and Save FPS with runs. Select Follow recorded game. Auto picks the first eligible measured package per recording and skips Heimdall, PULSE and common system interfaces. It cannot classify every Android app. Enter the exact game package and tap Apply to pin it across recordings. Auto clears that preference.
2. On Live, set the timer to five minutes. It stays selected for subsequent runs until switched off. Live shows the configured FPS source. It does not open a telemetry session to test availability while idle.
3. Start recording with the game in the foreground. Check the header, then add a bookmark from the metric drawer. Test both Native Canvas and Compose on separate runs.
4. Switch to PULSE for at least ten seconds. Return to moving gameplay. Confirm the recording ID stays the same and the readout recovers after fresh samples. No PULSE reading should enter the pinned game's trace. Follow foreground instead accepts changing app sources.
5. Check HUD Studio → Appearance → Minimized HUD. Test Timer, Timer + FPS and FPS only. Hiding FPS falls back to the timer. Hiding the entire HUD leaves recording active.
6. Let the timer expire. In Analyze → Results expand Timeline. Check manual bookmarks and game departure and return markers. Stop another timed run early and start a new one. The previous deadline must have no effect.

## Interpreting readings

| Header | Meaning |
| --- | --- |
| 59.9 FPS · Display | Measured presented rate |
| 59.9 FPS · CT | ClusterTune report for its tuned package |
| FPS … | Initial sample or acquisition |
| FPS ↻ | Waiting for the target game |
| FPS — | No usable sample |
| FPS ! | Source unavailable, timeout or paused |

The same session keeps its automatic target across FPS retries. A new recording chooses again. Explicit target changes reset tracking. A confirmed switch needs matching foreground observations around a presented sample. Short switches between polls can be missed. ClusterTune alone cannot verify foreground changes. A telemetry gap does not prove an interruption.

Automatic markers require saving and recorded-game mode. They record observation times, omit unrelated package names and share the existing 200-marker limit with bookmarks. The timer covers the entire recording, including interruptions. Device telemetry remains continuous. This build adds timeline annotations only. Gameplay-only filtering is planned separately.
