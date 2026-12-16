# Heimdall B64 · Odin 2 Portal release candidate

## Mac build

Use JDK 17, Python 3.9+, Android SDK Platform 36 and Build Tools 36.0.0. Keep the existing debug signing key. Use a fresh directory for this standard build. It excludes the external FPS transport.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall" &&
git clone --branch feature/b64-game-profiles --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B64 &&
cd Heimdall-B64 &&
bash scripts/build_odin_qa.sh
```

The script requires a clean Git checkout. It checks the wrapper and runs the QA build and verification. The expected file is `app/build/outputs/apk/leanDebug/app-leanDebug.apk`. To build and update a connected Odin, use `bash scripts/build_odin_qa.sh --install` from the clone. If Android rejects the signature, stop and locate the matching key. Preserve app data and the earlier build.

## Test a reusable setup

1. Confirm earlier runs still open. In **Runs → ••• → Copy to game profile**, select a run with a known setup. Set a unique name, game and runtime. Change a note and save. Check the original run has its old notes.
2. Open **Live → Game profiles**. Attach the current HUD when editing the profile. Save, change HUD appearance and lock state, then choose **Use once**. Check the appearance returns and the current lock, renderer, position and FPS permissions stay unchanged. These labels record test conditions without changing device clocks, fan or emulator settings.
3. Start and stop two recordings. Only the first should inherit the one-time setup. The attached HUD stays applied. Try **Keep using** and restart Heimdall. Confirm the next setup persists. Check applying profiles is disabled while recording.
4. Choose **Runs → Game profiles → Game history**. Check the title, elapsed total and count with FPS against matching loaded runs (up to 100). Matching ignores case and surrounding spaces. Choose **All games** to remove the game filter.
5. Delete the profile. Check the recordings and current setup survive. Clear the setup separately to stop using it.

## Measure overhead and check recovery

- Enable **Tools → Diagnostics → Memory & CPU**. Keep Heimdall in the background with the same game scene. Record at least 45 seconds each with HUD hidden, minimized and expanded in one run. Allow longer if samples are missing. Confirm the run ID and at least two samples per mode. Compare average process PSS against hidden. Other activity in Heimdall can affect this difference. Repeat in reverse order and turn the probe off afterwards.
- With a working FPS source, enable **Show FPS in HUD** and follow the recorded game. Switch Eden → PULSE → Eden during recording. Expect a fixed slot, a dash during gaps and fresh Eden readings on return. Check history for gaps and unrelated frames. Record the source, app versions, time to recover and diagnostics if this fails. Without a source, verify the empty state and other sensors.
- Review a long recording with missing intervals under **Analyze → Results → Gameplay review**. Check the timeline, A/B comparison and export. Background and reopen the review. Verify the chart reloads and values match. Check a recording without FPS as well.

Record APK hash, build ID, firmware, source and results before release. Run the Android profile tests on a test device. The offline checks alone do not validate Compose, R8, installation or real hardware behavior.
