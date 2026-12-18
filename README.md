# Heimdall

[Beta 3 user guide](docs/USER_GUIDE.md) · [Changes and testing](docs/BETA_3.md)

**Record a game, find a slowdown and compare two setups on your Android handheld.**

Heimdall shows live performance readings over a game and saves them for review. You can use it to answer questions like *Does a lower power profile still hold the same frame rate?* or *What changed when the game started stuttering after ten minutes?*

Heimdall works offline without an account. It was designed for the **AYN Odin 2 Portal** in landscape and requires **Android 12 or later**. Available sensors and frame data vary by device and firmware. The standard build needs no root access.

## Record your first run

1. Open **Live**. Choose a game profile if you want to reuse the same settings later.
2. For an on-screen display, allow Heimdall to appear over other apps. Choose readings in **HUD Studio**. You can also record with the overlay hidden.
3. Add Heimdall's recording and HUD tiles to Android Quick Settings. Open your game and use the recording tile when you reach the scene you want to measure.
4. If you notice a slowdown, add a bookmark from the recording notification. Stop the recording after the scene.
5. Open **Runs**, select the recording and go to **Analyze**. Find your bookmark and move the cursor across the graphs to inspect CPU, GPU, temperature and power readings at the same moment.

## Compare two setups

Play the same scene twice, changing one setting between runs. Keep the starting temperature and test duration similar. In **Compare**, choose a baseline for A and the second recording for B. Trim loading screens and warm-up time from both runs.

Look at the curves as well as the averages. A short dip can disappear in a whole-run average. In the comparison PDF, follow the solid line for A and the dashed line for B.

## Understand FPS readings

Open **Tools → Frame monitoring** to enable collection and check the active source. **Show FPS in HUD** controls visibility separately. Turning off collection preserves earlier recordings and imports.

- **Presented FPS** describes frames presented on Android. The optional transport can read existing display counters. ClusterTune is a separate live source. The standard checkout excludes the optional firmware plugin.
- **Guest FPS** comes from an emulator report. A game and the Android display can run at different rates, so Heimdall keeps the two measurements separate.
- **FPS —** means there is no reliable current reading. With **Follow recorded game** enabled, switching apps can leave a gap. Return to the game and let the foreground layer stabilize. Check Frame monitoring if the gap persists.

You can link a **Peanuts Native JSON** report or an original **Xendroid+ Share run report ZIP** to a recording. Peanuts Native v1 lacks a reliable time anchor. Xendroid+ can show overlap when both recordings have valid start and end times and their clocks agree. Imported summaries still cover the whole report, even when you select a shorter range in Heimdall.

## Manage and share runs

In **Runs**, use **Reorder** to drag recordings into place. **Archive** keeps runs available for analysis and lets you restore them later. **Cleanup** also finds short recordings, so review the selection before deleting. **Deletion is permanent.**

In **Tools → Exports**, choose preferred folders for data and reports. Android asks you to confirm each save. Share a PDF for a comparison or export CSV data for a spreadsheet. CSV and ZIP exports do not contain a complete backup of the app. Review game names and session details before sharing.

## Build from source

Use JDK 17, Android SDK Platform 36 and Build Tools 36.0.0. Set ANDROID_HOME to your Android SDK directory.

```sh
git clone https://github.com/locutus5382/Heimdall.git
cd Heimdall
./gradlew :engine:test :app:testDebugUnitTest :app:assembleLeanDebug
```

The test APK is written to `app/build/outputs/apk/leanDebug/app-leanDebug.apk`. Developers can review the [optional FPS transport contract](docs/FPS_TRANSPORT.md).

## Authorship and license

Aleksandar Dukovski develops Heimdall as an independent Android app. Heimdall has its own recorder, HUD and analysis engine. **Heimdall runs without PULSE.** PULSE informed earlier design work. The current source review found no copied PULSE implementation.

Heimdall uses the [GNU AGPL version 3 only](LICENSE). One frame-time percentile calculation adapts Xendroid+ work. See the [credits](NOTICE.md), [source review](docs/SOURCE_PROVENANCE.md) and [release checklist](docs/OPEN_SOURCE_COMPLIANCE.md).
