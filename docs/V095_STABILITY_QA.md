# v0.9.5 stability QA (build 22)

## Scope
No new service, root, FPS source, sampling schema, permissions, background poller or destructive migration. Normal cadence remains 2 s. Build 23 adds an explicit 3-second Lightweight choice, captured once per START and stored with the session. Standard remains 2 seconds. DUKO uses the stored cadence for continuity and statistics. The existing recording-only mode (HUD disabled) remains available. HUD's fixed 4-second alert freshness/gap policy and 5-second graph-gap policy remain conservative; delayed observations can reset alerts or leave gaps rather than treating missing time as evidence. Lightweight is lower-resolution, not a safety monitor.

- Slow successful ticks: count consumed deadlines including exact boundaries; rebase to one interval after completion instead of burst catch-up. Do not synthesize missing rows.
- Explicit HUD OFF: skip history copies, alerts, profile parsing and rendering while retaining the latest recorder status. On re-enable, history restarts from current evidence. Failed detach still retains WindowManager ownership and retries.
- Cancellation during interrupted-row inspection propagates rather than becoming an incorrect storage error or recovery verdict.
- Diagnostics: app managed heap used/limit, system available RAM, Android low-memory threshold and flag. These are point-in-time observations, not proof of an LMK. Existing process PSS, native heap, CPU and exit reasons remain.

## Regression and physical acceptance
1. Exact-head engine, Android, R8 and API35 recorder quality gates; integrated push gates before promoting an APK.
2. On the base Odin 2 Portal, use the same Eden title/scene, driver, resolution, fan and performance mode. Warm up first; repeat 10-minute runs with Heimdall OFF, recording-only, and recording+HUD; alternate order. Use external/game-native verified FPS only if available.
3. Save diagnostics before and after each run. Inspect PSS/managed/native heap, tick P95, maximum latency, missed deadlines, app exit reason, available RAM and low-memory flag. Repeat after a 30–60 minute run.
4. Toggle HUD off/on from Quick Settings during active recording, lock/unlock touch, switch apps, verify exactly one overlay and that recording ID/sample count continue. Test STOP and save from Quick Settings and notification.
5. Interrupt the process in a controlled test; reopen or inspect via existing recovery flow. Verify original session remains available and missing periods are not fabricated. Repeated start/stop should not duplicate rows or orphan windows.
6. Repeat recording-only and HUD-on runs with Lightweight selected, verify 3-second cadence and saved rows, compare to Standard. Review actual device results before setting numerical CPU/RAM budgets. Do not infer game FPS or claim zero overhead from CI.

CI passing is necessary, not a physical-device performance certification.
