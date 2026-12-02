# Bifrost V2 — Odin 2 Portal hardware acceptance

**Status: NOT TESTED on physical Odin hardware.** This document describes the
current Bifrost V2 / Compose HUD alpha, not the historical Canvas HUD
acceptance matrix. Android 35 emulator CI verifies basic functionality, but
cannot validate Odin-specific overlays, sensors, power use or game touch input.

## 0. Build identity and preservation — mandatory

Use only a **fully green PUSH-event Android Actions run for the exact merged
commit** of `design/product-reset-v1`; do not use a pull-request workflow
artifact (its `GITHUB_SHA` can be a synthetic merge SHA, even if its own
checksum verifies). Do not test a different PR head as if it were the
integrated APK. Prefer artifact `HEIMDALL-v0.9.2-product-reset-alpha-lean-debug`.
The artifact ZIP must contain BOTH the APK and its
`heimdall-apk-sha256.txt` manifest.

Record:

- Full 40-digit `source_commit` and 64-digit `apk_sha256` from the manifest
- The **Tools → BUILD ID** revision displayed by that installed APK
- Android firmware, Odin 2 Portal hardware, orientation and display scale
- Game, driver/emulator, performance mode, fan and ClusterTune state
- Initial battery percentage and reported battery temperature, if available
- Prior completed Heimdall sessions: count and most recent ID, before install

Verify checksum offline using:

```bash
python3 scripts/verify_rc1_apk.py \
  path/to/app-leanDebug.apk \
  path/to/heimdall-apk-sha256.txt \
  --commit FULL_40_CHARACTER_GIT_SHA
```

The version name alone is not proof of source identity. The APK's Tools BUILD
ID must match the first 12 characters of the manifest source commit.
GitHub Actions' temporary debug signing key can vary between runs. On a
certificate/signature mismatch **STOP**; do not uninstall, clear storage or
reset the database to force the installation. Keep a safe export of any
valuable recordings before deliberate failure-injection tests.

The independent package is `com.locutus5382.heimdall`, not the original
CoreMetrics application ID. Installing it does not migrate another package's
private SQLite records. Never uninstall CoreMetrics as part of this test.

## 1. Recorder, controls and archive — P0

| Case | Action | Expected evidence |
|---|---|---|
| R-01 | LIVE → START, record at least 3 samples, STOP & SAVE | Exactly one finished session; recorded sample count matches saved rows |
| R-02 | Start another recording with the Quick Settings tile; stop it with the tile | One authoritative session; tile, LIVE and notification agree |
| R-03 | Quickly tap the tile twice while idle; repeat during STOP | No duplicate active recorder, no second unfinished session, no lost STOP |
| R-04 | Open a game, foreground/background Heimdall, then return | Session ID and recording continue; no phantom START |
| R-05 | Rotate and change UI scale while recording | Controls reachable, recording continues and saved state is unchanged |
| R-06 | Reopen the app after saving | RUNS shows the same IDs and counts; ANALYZE opens selected finished run |
| R-07 | Test recording without overlay permission | LIVE/Quick Settings/notification and DUKO still work |
| R-08 | Launch Eden first, then START from Quick Settings; play for 5 minutes; STOP & SAVE from QS | One persistent session; recording continues with Eden foreground; no duplicate sampler or crash |
| R-09 | While Eden is recording, use HUD Quick Settings tile to disable the HUD | Sampling continues under the original session ID; samples increase; STOP remains available |
| R-10 | If a crash/interruption occurs, reopen Heimdall and export Tools → RUN DIAGNOSTICS → EXPORT TXT | Previous process exit reason and local crash trace available when recorded; unfinished SQLite evidence preserved, never overwritten |

**Abort on any P0 failure:** lost/overwritten raw rows, inaccessible STOP,
two active recorders, crashes that corrupt recording state, or an unexpected
schema migration. Do not try process killing or database erasure to "fix" a
failure; save diagnostics and the original session evidence.

## 2. Compose HUD, placement and real game input — P0/P1

| Case | Action | Expected evidence |
|---|---|---|
| H-01 | LIVE → HUD SETTINGS (HUD Studio); switch GRID 2×4, VERTICAL, RIBBON 2×4 | The preview and real overlay share eight-metric layout, selected readings, and styling |
| H-02 | Adjust text from 75–155%, opacity from 18–95%, and width presets 85–125% | Controls affect the real overlay; all eight slots remain legible and onscreen |
| H-03 | Select, remove, and reorder up to eight metric slots; attempt a ninth metric | Only chosen, ordered readings appear; the ninth is rejected explicitly instead of silently clipped |
| H-04 | Enable from LIVE or the independent HUD Quick Settings tile, then switch to Eden | One HUD appears; it hides over Heimdall itself; no second sampler |
| H-05 | START from READY HUD and try rapid repeated taps | One recording; no duplicate START; REC/elapsed status follows source data |
| H-06 | STOP from HUD; also verify Quick Settings/notification STOP | Durable saved run; every control reflects the same recorder |
| H-07 | Drag HUD with small/large movements; edge-snap, PIN and UNPIN | Smooth movement; final coordinates remain inside visible display |
| H-08 | Set TOUCH-THROUGH; interact with the underlying game; use 48dp unlock chip | Game receives touches and unlock chip is always reachable |
| H-09 | Rotate, background, disable HUD or revoke permission | No orphan unlock chip, duplicate overlay or stuck touches; recorder unaffected |
| H-10 | Open Studio at portrait/narrow width; change metrics, styles and lock | Controls wrap and remain visible without hidden horizontal scrolling |
| H-11 | Return from Android overlay-permission Settings to LIVE | Permission state updates immediately, with no second grant tap or stale warning |
| H-12 | While the HUD is armed, revoke overlay permission then use LIVE and the HUD tile to DISARM | DISARM remains possible; tile never restores an incorrectly armed preference; recorder data unaffected |

Optional CPU/GPU/temperature telemetry may be denied by the vendor kernel.
A legitimate unavailable reading must display **—**, never invented 0 or an
inferred FPS. Save screenshots of the HUD over the game in both locked and
unlocked states. If touch-through blocks a game action or STOP is unavailable,
stop the test and disable the HUD from Heimdall.

## 3. DUKO evidence and offline exports — P1

| Case | Action | Expected evidence |
|---|---|---|
| A-01 | ANALYZE a 5+ minute run | Actual median, P95, min/max and timestamped peaks where coverage allows |
| A-02 | Inspect one-minute windows, per-core distribution and CPU policy residency | Real observation times, unknown-time accounting and clear missing-permission cues |
| A-03 | Check PSI, thermal/clock observations, frequency caps and unified EVENTS | Source-qualified events; no unsupported causal throttling or FPS statements |
| A-04 | Select a range with sparse data and export original-range CSV | Gaps stay gaps; only recorded rows and selected timestamps are exported |
| A-05 | Mark game scene or driver/fan/ClusterTune condition as user-declared | Declaration is not misrepresented as automatically verified |
| A-06 | Compare two comparable recordings; then 3+ runs | DUKO comparison, baseline, evidence quality and context warnings appear |
| A-07 | Export comparison TXT/CSV/PDF/PNG | Readable reports, correct source sessions and no fabricated single-run DUKO report |
| A-08 | Repeat one operation in airplane mode | No login, network dependency or extra collection service |
| A-09 | Move the ANALYZE time slider across a run with known gaps and observed spikes | Thin connected lines reflect actual contiguous samples; scrub cursor shows nearest observed timestamp/value, not fabricated interpolation over missing evidence |

Compare the visible min/max timestamps with the exported raw source rows.
Do not interpret clock changes or battery current as game-specific FPS or
game-only power consumption. Unsupported values must remain unknown.

## 4. Device performance and stability — P1

**Eden-first priority scenario:** start Eden with Heimdall initially stopped, enable
recording via the recorder Quick Settings tile, optionally arm or disarm the
separate HUD tile, run a repeatable scene, then STOP & SAVE. Preserve the
recording ID, Diagnostics TXT, test condition labels and relevant screenshots.
A successful API 35 emulator run does not demonstrate that the Odin vendor
allows the necessary background foreground-Service promotion or overlay
WindowManager transitions under Eden. If an Android permission/FGS denial
appears, record its precise exception and the exit reason; never infer that
a missing sample means a sensor read zero.



Perform the same short scene with **recorder OFF + HUD OFF**, **recorder ON +
HUD OFF**, and **recorder ON + HUD ON** under as-similar-as-possible conditions.
Log device temperature, fan mode, recorder overhead diagnostics, process
memory, sampling lateness and perceived responsiveness. CI cannot certify
an acceptable overhead threshold for a specific Odin configuration.

After short tests, complete a **20–30-minute** recording when safe. Confirm
no cumulative rendering jitter, overlay accumulation, Service disappearance,
runaway process memory or loss of sampling. Inspect latest saved sample-count
integrity, note unavailable diagnostics, and preserve complete evidence.

## 5. Reporting and release decision

For each case, record **PASS / FAIL / BLOCKED / NOT TESTED**. Record the
build SHA, selected source session ID, precise reproduction steps, game
scenario, sanitized screenshot, report/diagnostic export and any visible error.
Do not promote NOT TESTED or BLOCKED to PASS on the basis of emulator CI.

- **P0 blocks the test build:** recorder evidence loss or replacement,
  duplicate recorder, unusable touch lock/unlock, inaccessible STOP.
- **P1 blocks RC1:** reproducible crashes, unsafe or badly positioned HUD,
  inaccurate DUKO evidence, broken export, or unacceptable measured overhead.
- **P2 follow-up:** isolated cosmetic alignment or unavailable OEM sensors
  explicitly represented as unavailable.

**RC1 is not automatic.** Before declaring it, require a fully green
combined exact-head CI run, physical Odin P0/P1 completion, a stable signing
and upgrade strategy that preserves the user's database, and a resolved
source-provenance/license review for the Compose HUD host
([source register](SOURCE_PROVENANCE.md)). Private testing does not close
that licensing review.

The historical v0.8.6 Canvas HUD plan remains archived at
[PHASE1_V086_ODIN_PRETEST.md](PHASE1_V086_ODIN_PRETEST.md).
