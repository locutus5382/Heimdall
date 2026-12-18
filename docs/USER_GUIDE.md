# Heimdall • Beta 3 • Arctic Horizon

Heimdall records how your handheld behaves while you play. Start with one question, such as “Does my quieter fan setting cause slowdowns after ten minutes?” A useful first recording needs no FPS setup.

## Quick setup

On **Live**, choose the emulator, driver and tuning tool you use. Each menu includes **Custom** for a name or version of your own. The choice becomes a label for future recordings. It cannot install a driver, enable ClusterTune or start PULSE. The FPS source is controlled separately.

- **Add game** is optional. Leave it empty for a label such as **Eden · TurnipZ v0.5.0 · Stock**. Clear the title in its menu to leave it out again.
- **Recent setups** reuses the visible tags from a completed recording. Use **Game profiles** for more details such as performance, fan and HUD settings.
- Choosing another emulator recalls the last driver you picked for it in Quick setup. Check that the summary above the recording button matches your test. Clear a tag when unsure.
- Search Runs by driver or tuning label even after renaming a run. Archived or older runs keep their original metadata.

## Choose a HUD

Open **Live → HUD Studio**. Use **Ribbon** across the top or **Vertical ribbon** at the side. **Compass card** puts values in pairs and highlights your first selected metric. **Grid** retains the adaptive layout. A narrow or large-text screen may reduce the column count.

Choose your metrics and order, then adjust opacity and size. Minimize to the dock to preserve space. Lock the HUD to let game touches pass through and use the separate unlock control to restore editing. The optional CPU graph is independent of FPS. No FPS trace is required.

## First run on an Odin 2 Portal

1. Open Heimdall in landscape. Choose **Go to Live** to keep your current settings. You can reopen **Setup** later.
2. For an overlay, grant **Display over other apps** when prompted and choose **Show HUD**. **Apply starter ribbon** replaces the visible metrics and layout. Skip it to keep your custom HUD.
3. In **Live → Quick Settings**, request the tiles you want. If Android does not offer a prompt, pull down twice, tap the pencil, then drag the Heimdall tiles into the active area. Allow notifications for recording controls.
4. Open your game and reach a repeatable scene. Pull down Quick Settings and tap **Heimdall Record** once. Check the recording notification and return to your game.
5. Play through the scene. When you notice a slowdown, tap **Bookmark** from the notification or tile. A bookmark marks the time of your tap, so inspect the preceding seconds too. Opening the notification shade may itself affect the reading.
6. Tap **Record** again to stop and save. Return to **Live → Analyze** on the saved card. If the card is gone, open **Runs** and choose the recording.

### Which control should I use?

| Control | Tap | What to expect |
|---|---|---|
| Record | Start or stop and save | The active tile shows a stop icon. If a previous run was interrupted, review it first. |
| HUD | Show or hide the overlay | Hiding it leaves recording active. The overlay may hide while Heimdall is in front. |
| Bookmark | Mark this instant | Available only while recording. A stale tap cannot mark a later recording. |

On Android builds that forward tile preferences, long-press Record for Live or HUD for HUD Studio. If Android omits the tile identity, use Live. Inside the app, L1 and R1 change tabs, X opens Runs, Y opens HUD Studio and B goes back.

## Choose a frame source

Tap **FPS** under **Start recording**, or open **Tools → Frame monitoring**. Collection, saving and overlay visibility are separate. To see FPS in a game, enable monitoring and **Show FPS in HUD**, show the expanded HUD and start a recording. To review it later, leave **Save FPS with runs** on.

| Situation | Recommendation |
|---|---|
| Using ClusterTune Auto Tune | Choose **Automatic** or **ClusterTune** and grant the requested read access. An active but pending source can leave a gap. |
| Playing with PULSE | For the least overlap, let one app display FPS. Leave Heimdall FPS off if you only need device measurements. |
| Using a reviewed optional transport | Presented FPS reads counters already running. A standard build does not ship that transport. |
| No compatible source | Keep recording CPU, GPU, power and temperatures. Import an emulator report afterward if available. |

**FPS —** means the current value cannot be verified. With **Follow recorded game** enabled, return to the same moving game scene after switching apps. Heimdall needs two compatible snapshots. If the gap persists, inspect **Frame monitoring → Diagnostics**. A counter reset, unavailable access or ambiguous layer can leave a gap. Repeated retries cannot enable missing system counters.

ClusterTune reports a rate for its tuned app. The age of that reading is unknown. Presented FPS measures display-layer activity. Emulator FPS describes a different stage. Never average these together.

## Understand a slowdown

In **Analyze**, check the run ID and duration before moving the cursor. Find the bookmark and compare activity, clock speeds, power and temperatures before and after the dip. A temperature rise alone cannot establish why a slowdown happened. Use **Tools → Measurement guide** for metric definitions.

To test a change, record the same scene twice with a similar starting temperature. Change one setting. Choose **Compare as A** on the first result and select the second run as B. Trim comparable loading periods. In the PDF, A is solid and B is dashed. Inspect the curves as well as the averages.

## Bring in external measurements

- **Peanuts Native and Xendroid+** — Select a saved recording in **Analyze → External**. Use a Peanuts Native v1 JSON or the original Xendroid+ Share run report ZIP. Peanuts reports lack precise timing. Xendroid+ can indicate clock overlap, but both summaries still describe the whole imported report.
- **PC emulation** — Choose **PC emulation** in a game profile. If your environment exports a [MangoHud CSV](https://github.com/flightlessmango/MangoHud#fps-logging), open **Tools → PC logs** and import A and B. Use comma-separated logs with fps and frametime columns, decimal points and the same sampling interval. Choose the main log, not a benchmark summary. The reader accepts up to 8 million characters. It shows the arithmetic mean, minimum, maximum and count of logged FPS observations. Each row has equal weight. Only the two summaries are retained. Clear removes the selected summary without touching its file. There is no live PC bridge, timeline alignment or PDF inclusion for these logs.

## Organize and export

Use **Runs → Cleanup** to review interrupted, empty or short runs. Short runs can be valid. Archive keeps them on the device and is reversible. Delete is permanent. Enable **Reorder**, hold and drag a row, then release at the insertion line. In **Tools → Exports**, choose preferred destinations for measurements and reports. Android confirms each save. CSV exports are not full backups.

When reporting an issue, include the build ID from Tools, device, game, active frame source and exact sequence of actions. Review screenshots and exports for game names or other details you prefer to keep private.
