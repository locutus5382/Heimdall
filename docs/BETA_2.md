# Heimdall 1.0.0-beta.2 • Build 69

[Open the user guide](USER_GUIDE.md)

## Changes since Beta 1

- First-run setup, a starter ribbon and quicker access to frame settings from Live.
- Record, HUD and Bookmark tiles. Touch feedback settles after short taps. Navigation fades the whole outline together.
- The latest saved run appears above the next recording controls.
- Presented FPS only reads existing counters. This may reduce availability on devices that previously relied on Heimdall to start counters. Automatic still gives active ClusterTune priority.
- Compare two MangoHud CSV summaries in Tools. This is an offline import, separate from Android recording.

## Before distributing an APK

This is a source candidate. Keep the Beta 1 tag intact. Verify the [release checklist](OPEN_SOURCE_COMPLIANCE.md), review HUD provenance and build from a clean checkout. Use the same verified signing identity as the installed app for updates. Never uninstall to force an update if recordings matter.

Test a fresh install and an upgrade. Check first launch, fast taps, controller navigation, all three tiles, permission denial, interrupted sessions, and a saved run. Repeat Eden → PULSE → Eden with FPS off and with active ClusterTune. Verify that other monitors continue, gaps are honest and no second recording starts. Test valid and malformed CSVs. Compare memory and sampling overhead with the HUD hidden and visible. Keep test APKs separate from distribution builds.
