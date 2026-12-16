# Heimdall B65 · Run library

## Mac build

Use JDK 17, Android SDK 36 and Build Tools 36.0.0. The standard branch excludes the optional firmware plugin. Use the same debug key and keep existing recordings.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall" &&
git clone --branch feature/b65-run-library --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B65 &&
cd Heimdall-B65 &&
bash scripts/build_odin_qa.sh
```

## Odin checks

- Open Runs with more than 100 recordings. The library requests all finalized summaries on entry. Sensor samples remain on disk. Check navigation to an older run and compare two selected runs. The separate multi-run comparison still lists the latest 100.
- Filter by Cleanup. Expect interruptions, zero samples and durations under 30 seconds. Short valid runs can qualify. Select all applies to all matches, including rows below the fold. Review the count. Test permanent deletion only on disposable runs. Confirm Cancel keeps them and recording in progress stays protected.
- Archive a selection, relaunch and restore it from Archive. Archive is local organization in Runs. It preserves recordings, uses the same storage and leaves them available to analytics. Exported CSV files contain sensor data and do not back up the entire database.
- Turn on Reorder, hold and drag a row, scroll near the edge and release at the blue insertion line. Test with filters and archived rows. Reopen to check persistence. Toggle Reorder off to return to date or duration sorting.
- In Tools → Exports choose separate folders for CSV/ZIP and PDF/PNG/text. Android confirms each save. The initial directory is a hint to the system picker. A provider can ignore it. No persistent folder access is required.
- Check the run ID, name and duration above Analyze tabs. Verify the landscape Live setup and Tools navigation with the keyboard open.

## Import evidence

[Peanuts Native v1](https://github.com/igawa6/peanuts-native/blob/main/peanuts-docs/development/SESSION-REPORT.md) supplies duration and at most 120 retained points. The report can compress multiple observations into one minimum. Its file name or write date cannot anchor those values precisely.

[Xendroid+](https://github.com/phforner0/Xendroid-Plus/blob/main/app/src/main/java/xendroid/compose/sessions/SessionRunStore.kt) stores wall-clock milliseconds. Import the original Share run report ZIP. Compare the selected completed Heimdall run with report A's launch-to-end interval. The overlap is the time between the later start and the earlier end, floored at zero. Missing or invalid bounds or an interrupted Heimdall recording produce unknown overlap. Creation time is never used. The clocks must agree and elapsed overlap alone cannot prove matching gameplay.

The imported FPS histograms remain whole-session statistics even for partial overlap or a trimmed Heimdall range. No synchronized guest curve is synthesized. Reimport and replace a previously saved summary to include the new timing label. Check both the linked summary and the A/B PDF.
