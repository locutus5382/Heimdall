# Heimdall B66 · Polar Flare Ice

## Build on macOS

Use JDK 17, Android SDK 36 and Build Tools 36.0.0 with the existing QA signing key. Keep earlier working copies. The standard checkout excludes the separate firmware plugin.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall" &&
git clone --branch feature/b66-polar-flare --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B66 &&
cd Heimdall-B66 &&
bash scripts/build_odin_qa.sh
```

The expected output is `app/build/outputs/apk/leanDebug/app-leanDebug.apk`. Preserve the existing installation if Android rejects the signature.

## Acceptance checks

1. Switch between tabs using touch and the shoulders. The blue edge travels once without an underline. Check controller focus remains visible. Try reduced animation settings. Open a recording and watch the live tiles. The navigation animation should stay idle during sensor updates.
2. Open **Tools → Measurement guide** offline. Search for P95, RAM and FPS. Open a chapter, then clear the field. In **Frame monitoring**, tap the info icon and open All measurements. Close the drawer and check the original scroll position. Confirm the FPS switch is unchanged.
3. In **Runs**, use a wide window (at least 790 dp of content). Tap a row and inspect its duration, sample count and state. Open Analyze. On smaller screens the row opens Analyze directly. Enter Reorder and drag across the edge of the list. Choose Done. Confirm Custom stays selected on return, including after relaunch. Check archive and multi-selection with disposable runs.
4. **Analyze** shows a recording rail from 770 dp of content. Toggle it with the run ID. Narrow windows use a horizontal picker. Change the recording before changing the range. Open a load or temperature graph. Tap its title to show the mean, peaks and P95 controls. P95 comes from analysis of the selected time range. It stays fixed when zooming. Verify values against Statistics for that same range.
5. Expand an Analyze trace with a shared cursor. Scrub with one finger. Pinch to zoom and slide two fingers horizontally to pan. Inspect a gap. The readout should show a dash when no nearby sample exists. Check the cursor after leaving full screen.
6. In **Compare → A/B**, load the charts, select Full screen and switch between elapsed and progress. Check the solid ice and dashed gold strokes, the shared time readout and the cursor after closing. Progress does not synchronize different game scenes.
7. Compare UI responsiveness and background PSS against B65 on the same scene. Test compact windows and enlarged system text. No Android performance or device pass is implied by the offline suite.
