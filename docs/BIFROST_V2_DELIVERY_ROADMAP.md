# Heimdall 2.0 — Delivery roadmap and acceptance gates

**Roadmap dated 30 November 2026**  
**Design baseline:** Four Heimdall high-fidelity visual concepts (Live Observatory, expanded racing HUD, expanded adventure HUD, DUKO Deep Analysis), four user-supplied inspiration examples, and independently reviewed PULSE v2.0.3 concepts.  
**Engineering baseline:** [BIFROST_V2_MASTER_PRODUCT_BLUEPRINT.md](BIFROST_V2_MASTER_PRODUCT_BLUEPRINT.md), branch \`redesign/bifrost-2-clean-slate\`, draft PR #62, source commit \`ebee524a48dba8ffc2dadc18d76943cc8838f8f0\`. Latest exact-commit Android app/engine build passed but API 35 recorder-round-trip instrumentation failed. **This roadmap is a plan, not evidence that features work.**

## North star

Create the most useful **read-only, offline Android handheld performance diagnostic and analysis app** we can build within ordinary app permissions. Prioritize the **Odin 2 Portal** before claiming support for other devices. Preserve and improve the validated recording and DUKO engines; rebuild the entire interaction/presentation experience around them.

A high-quality product requires all three: **truthful telemetry**, **visible, comprehensible analytics**, and **polished UI/HUD that does not obstruct games or destabilize recording**.

## Rules that cannot regress

1. **Preserve** the native recorder, one foreground service, Quick Settings, session recovery, SQLite v8 and original raw evidence; no forced clearing of prior recordings, no new sampling engine, no hardcoded Odin policy or battery capacity.
2. **Preserve** the DUKO mathematical engine, evidence gates, A/B and multi-run comparison calculations and source-qualified timeline logic. New chart code is presentation only.
3. **Do not copy PULSE GPLv2/ClusterTune source by default.** Adopt general ideas by independent implementation; any source-level reuse requires explicit license review, attribution and approval.
4. **Do not use privileged PServer/SurfaceFlinger data as an assumed ordinary-app API.** No FPS, no frames-dropped, no 1%-low FPS, no AutoTDP, CPU/GPU governor writes or hardware fan controls. No fake Pause or Screenshot buttons. Current recorder has START and STOP/SAVE.
5. **Correct the high-fidelity concepts before implementation:** do not overlay °C/W on a percent Y axis, label PSI as pressure-stall percent (not “9.8 psi” as a unit), treat DUKO “stable performance/efficient/no throttling” as claims requiring explicit supporting evidence, and display power only if supported by valid battery-electrical readings.
6. **Device screens and HUD are different form factors.** The large, detailed HUD imagery is an EXPANDED, optional reference. Default in-game HUD must be tiny, readable, easy to hide, game-input-safe, and measured against real Odin gameplay.
7. Every release gate includes **pixel-level screen review and functional instrumentation**, not just an APK build. The test-proven v0.8.7 and earlier baseline branches remain untouched.

## Delivery sequence (gated milestones, no speculative dates)

| Order | Milestone | Production deliverables | Gate to move forward |
|---|---|---|---|
| **R0** | **Stabilize + design freeze** | Correct remaining real Activity-to-Service-to-SQLite test, lock 5-screen IA, define precise design tokens/dp metrics/graph grammar; build realistic image-to-UI acceptance checklist | Exact-head standard + lean Android CI, 100% recorder/engine regression, validated responsive screenshots at Odin aspect ratio |
| **R1** | **Visual foundation + LIVE / RUNS** | Premium charcoal/cyan/amber Compose kit, responsive navigation, real recording status and telemetry cards, bounded live chart, saved-run library, one-tap DUKO | LIVE usable without nested scrolling, STOP never hidden, works in landscape/portrait/large text, actual screenshots match reference hierarchy |
| **R2** | **Complete DUKO Analytics** | Unified session/range state, interactive real-trace chart, KPI min/max timing, source and confidence inspector; fully functioning Overview, Cores, Clocks/Caps, Thermal/Power, PSI/RAM, Minutes/Phases, Events/Markers, Insights | All eight views inspectable from one run, source calculations unchanged, selected range recomputes correctly, no zero-filled gaps, long-run UI bounded |
| **R3** | **Complete workflows / reports** | Next-test profile editor, driver/ClusterTune/fan declarations, metadata/marker management, A/B and 2–6 comparison flows, original CSV and existing comparison TXT/CSV/PDF/PNG, diagnostics and controller input | Exported artifacts match selected IDs/ranges, delta validity and caveats visible, user journeys work with NO inert controls |
| **R4** | **HUD 2.0 + HUD Studio** | Three independent small premium HUD layouts, exact Studio=overlay render model, one WindowManager owner, touch lock + 48dp unlock chip, drag/snap/clamp, foreground hide, safety alerts | Real bright/dark gameplay captures visually accepted; game controls not blocked; zero duplicate/orphan overlays across repeated crashes/rotation/restart |
| **R5** | **PULSE-inspired efficiency + reliability** | Device capability/source cards, local crash breadcrumbs, shareable diagnostic snapshot, telemetry batching audit, chart virtualisation, battery/thermal/PSI validity, lean/R8 and long-run memory tests | Measured recorder and HUD CPU/PSS/battery overhead versus HUD-off baseline, no anomalous data loss, adverse sensor cases safe |
| **R6** | **Odin Beta → RC1 acceptance** | Installable signed beta, preserved-data upgrade, production UX polish, tests with Mario Kart/Hades and other games, documented limitations, release notes | Exact-head all CI green plus real Odin full acceptance matrix; user approves visuals, controls, analysis and overlay before RC1 |

**Dependency rule:** R1–R3 should make the app genuinely useful even with HUD intentionally disabled. R4 only begins after the screens and export workflows are reliable. R5 optimization should be benchmark-driven rather than a speculative rewrite. RC1 is not a timestamp: it is a quality gate.

## Visual specification — design system

Target a premium *diagnostic workstation* feeling rather than a generic app or marketing illustration:

| Token | Suggested value | Rule |
|---|---|---|
| Background | #0B0C10 | charcoal near-black, not navy |
| Navigation | #101319 | slim dark rail |
| Panel | #171B22 | layered opaque or mostly opaque card |
| Raised/control panel | #222833 | softly differentiated surface |
| Hairline divider | #282E37 | subtle, not bright card outlines everywhere |
| Text | #F5F7FA; muted #A2ADBB; tertiary #788797 | large tabular numerals, restrained uppercase labels |
| Primary cyan | #66D5ED | primary controls, CPU signal, selected tab |
| Amber | #F1B262 | GPU / secondary highlight / true caution |
| Teal | #55CDB8 | healthy/ready state |
| Coral | #FF7382 | REC or verified warning |
| Optional series | muted purple | second chart signal where it genuinely improves separation |
| Corner radius | cards 12–18dp; controls 8–12dp; micro-pills 22dp+ | consistent hierarchy |
| Touch target | >=48dp | visually small but reliably tappable |
| Motion | 120–160ms tactile controls; HUD graph static between real sample updates | no continuous shimmer/glow, no Compose animation over gameplay |

**Five screen destinations remain Live, Analyze, Runs, Compare and Tools.** “Reports” is an action/workspace inside Compare, not a sixth duplicated destination. Diagnostics and HUD Studio live under Tools. No separate full Settings screen unless concrete settings become complex enough to justify it.

**Reference match requires:** actual compiled Compose/Cavas screenshots of realistic data, comparison to image concepts, legibility on dark/bright backgrounds, consistent card radii, alignment and type scale, no text clipping and no invisible analytics buried in accordions. Do not mistake generated concept art for implemented app UI.

## R0 — stabilize and freeze (must be first)

**Engineering tasks**
- Reproduce and diagnose the exact failing API35 \`RecordingRoundTripTest.dashboardStartsPersistsStopsAndFinalizesExactlyOneSession\` timeout (source commit \`ebee524a\`). Do not merely increase the timeout until the status/service/DB transition is examined. Fix app defect if confirmed; fix test expectations only if the source contract is correct.
- Test lifecycle during explicit START, STOP, Service recreation, tile state and persistence; record whether terminal state is emitted and when.
- Preserve clean standalone \`ui/v2\` package, remove old shell imports from active routes; do not delete engine tests or migrate data.
- Define screenshot fixtures with **known real/missing** sensors and long numeric labels. Capture actual Android runtime screenshots with Odin-like logical density and large font scale.
- CI: engine, standard debug Android compile and instrumentation, lean/R8 compile and instrumentation from the **exact same SHA**. No “green” for cancelled/stale heads.

**Exit criterion:** green pipeline and a truly working recorder path in the new shell. Preserve previous test APK outside redesign branch.

## R1 — new production LIVE and RUNS

**LIVE:** slim landscape rail, understated top device/status strip, compact recorder card and primary START/STOP; six verifiable metrics, two read-only utilization bars, honest sensor-source states, bounded sample-history sparkline only when it exists, next-run context summary and latest completed run shortcut. Live updates use RecorderStatusHub; no Compose-owned telemetry polling. Device markers and event warnings are clearly distinguished from generic health labels.

**RUNS:** compact list with recording ID, date, length, sample count, interruption status, context and evidence quality; indexed pagination, selected-run memory; single tap opens Analyze. Row overflow: exported original CSV, mark/edit declarations, compare as baseline, delete with confirmation.

**Acceptance:** landscape controls all visible at standard/enlarged font; navigation by touch/controller; 200+ session list scrolling stays responsive; source values never silently show 0 when unavailable; no reliance on expensive roots or surface snapshots.

## R2 — DUKO becomes the main product

Use the existing DukoSessionAnalyzer/Reports exactly as defined in the Master Blueprint.

| Section | Required visual result | Calculation and safeguards |
|---|---|---|
| Overview | 4 KPI cards, main multi-trace chart, source quality, min/max markers and succinct findings | original timestamps, median/P95, sample/time mean, coverage |
| CPU Cores | per-core heatmap, busiest-core distribution, core/cluster selection | per-core time evidence, core peak timestamps; not process-level game CPU |
| CPU/GPU Clocks | policy and GPU frequency tracks, residency histogram, observed cap-event strip | actual policy IDs/discovered limits; cap cause UNKNOWN |
| Thermal & Energy | separate thermal/°C and power/W charts, warming slope, mWh/Wh/min | only validated temperature and battery electrical intervals |
| PSI & RAM | percent-pressure charts + RAM availability; no fake “psi” units | system-wide PSI avg10; permission-source statuses |
| One-minute & Phases | horizontally browsable 60s windows, partial flag, metrics table and workload segments | exact indexed range; no fabricated stable label |
| Events & Markers | time-aligned event ribbon, filters, marker CRUD and scroll-to-evidence | marker table separate from raw rows; capped lists disclosed |
| Insights | short deterministic DUKO conclusions, evidence/limitation panels and suggested windows | NO model-generated causality, driver ranking, guaranteed FPS/no-throttling claims |

**Global interaction:** select Full, Middle80, Last50, Suggested or dual-handle Custom window; APPLY recalculates original data via background analysis and invalidates stale results. Crosshair snaps to an actual observation. Different units get separate plots/axes. Event markers overlay actual times. Long-run tables virtualize and make limits visible.

**Exit:** every view accessible in <=2 taps after opening run; same selected range and context in all tabs and exports; no "analysis exists but user can't see it" recurrence. Regression against saved Odin CSV/golden source fixtures.

## R3 — workflows, comparative analysis and reports

**Profile Studio:** game, emulator, graphics driver (user supplied label), performance/fan profile, ClusterTune enabled/disabled/unknown and tuner profile, notes; future session snapshot and source provenance. Never pretend to alter performance level from Heimdall.

**Comparison:** distinct baseline/candidate and 2–6 run picker; independent supported window presets, distinct game/driver/fan context shown, evidence-qualified A/B delta B–A, missing-data blocks, comparable-count guarded multi-run directions, synchronized comparison charts with matched units.

**Exports:** full and selected raw CSV; comparison TXT/CSV; comparative Option-B PDF/PNG via Android SAF. Frozen selection during chooser, cancellation leaves no write. Single-run PDF remains deferred.

**Diagnostics and input:** device-source availability/permissions and on-demand inspection; controller focus navigation, large-font layout; apps without overlay permission remain fully useful.

**Exit:** complete four full real-device journeys (Start→Game→Stop→Analysis→CSV; A/B→PDF; 3–6 run→PNG; missing sensors→unknown) without placeholder navigation.

## R4 — actual in-game HUD designs, not wireframes

**Three production HUD presentations** based on the high-fidelity generated concepts but adapted for game usability:

| HUD | Real default state | Proposed envelope on Odin* | Display behavior |
|---|---|---|---|
| **Micro Capsule** | **Default** | ~250–290 × 48–56dp | REC/time, 2 selected readings (CPU%, GPU% by default), micro warning stripe |
| **Telemetry Ribbon** | Alternative compact | ~350–450 × 55–72dp | REC/time, CPU%, GPU%, optional battery temp, policy clock, tiny real sparkline |
| **Observatory Glass Card** | **Explicitly expanded only** | subject to max 25–30% game width and safe gameplay area | 2×2 evidence cards, small time series, qualified warning, advanced controls hidden when locked |

*dp sizes are **design targets**; real Odin screenshot and density validation must determine final bounds. The two generated cinematic HUD concepts are aspirational detailed views, **not acceptable default footprint**.

**Runtime HUD:** native single Canvas view, immutable \`HudRenderState\`, no expensive blur/background copying, cached typography/paths, update only on original recorder sample. One WindowManager owner with verified detach; show/hide in response to app visibility. Move/snap/clamp, 48dp separate unlock chip, locked main view NOT_TOUCHABLE, no duplicate HUDs. Separate permission/foreground/recovery state machine. Thermal and CPU/GPU load warnings reuse existing qualified domain alert engine, no fake 60 FPS field.

**Studio:** the very same render primitives preview each actual design at multiple scales against included synthetic gameplay backgrounds explicitly tagged DEMO. Actions select metrics/order, opacity, scale, corner, touch lock, restore defaults, apply. No promises until coordinator acknowledges real attachment.

**Exit:** pixel-reviewed actual HUD over bright Mario Kart, dark Hades and busy HUD scene; 3 styles legible; UI absent in Heimdall foreground, touch-safe game control, no duplicated HUD after 100 attach/move/lock/release/relaunch cycles (with fault injection). Quick Settings/notification STOP unaffected.

## R5 — diagnostics, resource efficiency, portability

Adopt independently the strongest **PULSE concepts**, but do not turn Heimdall into a tuner.

- **Controller focus:** D-pad + bumper section navigation when app has focus; don't intercept game controls.
- **Layout tests:** fixed Odin-like width/height, min and large font scale, 100+ sessions, long labels and missing sensors, screenshot golden comparisons.
- **Applied truth:** show a user-declared driver/ClusterTune preset separately from observed policy ceiling and confidence. Do not claim verified tuner presence.
- **Telemetry batching:** profile current sysfs/proc battery and policy read cost; cache topology, batch logically grouped reads only if results/permissions remain correct; compare before/after overhead.
- **Crash breadcrumbs:** fixed-size in-memory lifecycle ring with optional local postmortem snapshot, redact paths/user specifics as needed; no logging each sensor sample.
- **Exportable diagnostics:** one-tap local TXT snapshot with app/firmware version, sensor availability, SQL integrity, HUD lifecycle events and overhead.
- **Memory/performance:** virtualized charts/tables; no root; no per-frame Compose invalidations. Compare median/p95 tick time, app CPU window usage, memory PSS, dropped 2s sampling deadlines, energy delta, with HUD OFF/ON on the same test workload. Do not promise a numerical overhead target without measured device baseline.
- **Portability:** discovery of cpu policy topology, GPU driver family, battery capacity where verified, thermal sources and permission gates. Odin 2 Portal is the first validated target; extend after measured devices rather than hardcoded guesses.

**Exit:** measurement table shows off/on overhead and no meaningful recorder reliability regression, long sessions with no memory increase trend or missed/duplicated source rows.

## R6 — physical Odin beta to RC1

1. Separate **source-level release gates** (standard and lean/R8 exact-sha CI, analyzer tests, instrumentation) from **physical acceptance** on the actual Odin hardware.
2. Install using an APK signature compatible with the existing data if possible; if not, document backup/upgrade handling and **never require clearing the user's original recordings as the recommended method**.
3. Gameplay smoke tests: Mario Kart 8 Deluxe, Hades, NFS Hot Pursuit and Metroid Prime Remastered where installed; dark/bright scenes, menus, controller navigation, charging/unplugged battery, fan and different user-declared settings.
4. Record a 5-minute baseline and an extended session, compare original CSV with DUKO values and visual graph; verify original immutable sample counts and monotonic timestamps.
5. Test foreground/background transitions, screen rotation, game crash, overlay permission revocation, system low-memory kill and delayed STOP; assert single active recorder and single HUD.
6. Review layout against the **actual supplied premium UI images**, but remove concept-only claims and false controls; approve both appearance and legibility.
7. RC1 is justified only when all critical/high-severity functional failures are closed, the user accepts dashboard/DUKO/HUD visuals and workflow, and repeatable diagnostic data are validated.

## Explicit release packaging

- \`v0.9.x-bifrost-alpha\`: R0–R3 screen-only and data-workflow builds, old HUD still disabled.
- \`v0.9.x-hud2-beta\`: R4–R5 integrated HUD and actual-device performance review.
- \`v1.0.0-RC1\`: after R6 acceptance. Do not name a build RC1 based on automated build success alone.
- Keep the approved older baseline available as a rollback/fallback; development PR stays draft until acceptance.

## Scope decisions / approval defaults

- The **Heimdall mark** and main app match premium, non-busy charcoal/cyan mockups. No AI avatar or DUKO chatbot is needed for numerical insight; deterministic, evidence-cited DUKO conclusions remain authoritative.
- **No extra settings-heavy UX:** profile configuration and source diagnostics under Tools; quick access to currently relevant controls near their associated screen.
- **No constant notification/alert spam:** safety alert colors are conservative and source-qualified.
- **No “feature completion percentages”** without completed acceptance criteria.
- **Do not copy copyrighted images/code from PULSE.** Rebuild the visuals with our original components; any GPLv2 source reuse must be reviewed first.

## Immediate next development batch

**R0.1:** diagnose and fix the single failing real Android recorder round-trip test on PR #62, then confirm exact-head green standard/lean CI without hiding the real Service or sample-persistence problem.

**R0.2:** implement UI design-system primitives and screenshot/fit harness for the proposed landscape and font sizes. Produce **actual app screenshots**, not more illustrative AI concepts.

**R1.1:** deliver a coherent Live screen and Runs archive, visually review it before continuing to R2. The DUKO engine is not modified.

**Approval checkpoint:** user sees actual app captures alongside the previously created concepts before the development proceeds into the full DUKO interface.
