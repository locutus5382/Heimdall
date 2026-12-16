# Heimdall B63 · Gameplay review

Use **Analyze → Results → Gameplay review** for one local recording. For two runs, compare the selected windows and open **Gameplay A/B** above the comparison table. This review reads completed recordings on demand. It leaves the recorder, original evidence and existing DUKO PDF unchanged.

## Reading the numbers

- **Gameplay only** includes complete presented-frame intervals for one package and backend. If the run contains several, the initial choice has the most recorded interval time in the selected window. Check the package before interpreting it. Menus in the same game can also produce frames. ClusterTune polls and imported guest rates cannot establish gameplay intervals.
- **All device samples** includes device telemetry during switches and idle periods. It works even without FPS. The FPS row and efficiency calculation always use the selected app's measured frames.
- **Skip start** removes 0, 30, 60 or 120 seconds from the beginning of each selected range. A/B trims the longer range to the shorter duration before removing warm-up time. This matches elapsed time only. Pick matching scenes in the parent screens first.
- Each sensor mean is time weighted. An interval needs valid readings at both ends, with no more than twice the sampling cadence between them. Gameplay view also requires the entire sensor interval to fall inside continuous measured frame coverage. FPS coverage uses the trimmed window as denominator. Device rows in Gameplay only use the measured gameplay duration as denominator.
- A high-load observation needs at least 114 seconds with both endpoints at or above 95% within 120 continuous seconds. The busiest core may change. The trend compares the first and last minute of a window at least two minutes long. Each minute needs 45 seconds of measured frames. Neither calculation identifies a throttling cause.
- Efficiency divides the presented frame count by integrated battery discharge energy on the same intervals. Each frame interval must have complete power coverage, unplugged status, explicit discharge status and valid electrical readings. Results require 10 seconds of overlap. The B vs A percentage requires at least 30 seconds and 75% of each trimmed window, matching source, declared workload, runtime, cadence and compatible comparison context. Whole-device battery discharge includes other apps and the display.
- The cursor reads time-weighted chart bins. Trace times are offsets from the selected range's start including skipped time. The high-load onset uses the trimmed window's start. Summary CSV includes run IDs, scope, trim, duration, coverage and readings. Missing numbers are blank. It omits package names and user notes.

## Mac build

Use JDK 17, Android SDK 36 and Build Tools 36.0.0. Use the existing signing key to keep access to older recordings.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall"
git clone --branch feature/b63-gameplay-analysis --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B63
cd Heimdall-B63
python3 -m unittest discover -s scripts -p 'test_*.py'
bash scripts/build_odin_qa.sh
```

## Odin acceptance

1. Open a saved run with presented intervals and an Eden → PULSE → Eden transition. Select Eden. Check for gaps during PULSE. Compare device coverage in both modes. Very short switches between polls may be missed.
2. On a run without presented intervals, verify the explanation and switch to All device samples. Check missing power during charging.
3. Select two unequal custom ranges. Trim 30 seconds and check both durations. Drag a chart and verify the time moves on all traces. Compare matched frames/J only for equivalent scenes.
4. Save the summary CSV. Confirm the scope, session IDs, missing cells and power coverage. Cancel a second export and reopen the review. Check that the normal report and selected ranges are unchanged.
