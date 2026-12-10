# Runtime-neutral telemetry: Eden, Peanuts Native and Android

## Runtime context
The user selects the runtime and version in Setup. Peanuts Native is a native translation/compatibility runtime, not a conventional emulator; native Android games are supported by the same device sampler. Existing free-text emulator column is reused as a runtime label; no schema migration, app inventory, root or access to another app's private data. All labels remain user-declared. Other runtimes remain selectable. Two- and multi-run reports qualify cross-runtime hardware comparisons rather than asserting equal workload or declaring a game performance winner.

## Source research (2026-12-10)
- https://peanuts-native.dev/faq — native execution/translation.
- https://github.com/igawa6/peanuts-native/blob/main/android/README.md — documented in-process nxhost_fps(out,n) used by GameActivity: game FPS, presented FPS, frame time, frame generation state, images per game frame and GPU time; log emits [vk] fps summaries every 15 seconds. The game's own process can measure RSS. The in-game overlay draws into presented images to avoid the cost of a separate changing compositor layer.
- https://github.com/igawa6/peanuts-native/blob/main/android/TESTING.md — testing/logging details.
These are promising source-specific facilities, not a documented cross-app Heimdall API. A user-exported log might later support offline aggregate FPS import after checking exact versioned syntax, timestamps, frame-generation semantics and session association. No import or live capture implemented in build 25; no source files copied.

## Future source contract
Keep device sensors independent from game telemetry. Distinguish original game frames, presented/generated frames, GPU busy time, and actual frame intervals. Keep source identity, runtime version, units, monotonic timestamp/session alignment, provenance and missing-data flags. Aggregate FPS samples cannot produce a genuine 1% low or per-frame percentile. No automatic access to another app's sandbox, accessibility scraping, intrusive overlay capture or display-refresh-as-FPS fallback. Prefer a cooperating opt-in runtime API or explicitly selected exported evidence.

## Odin acceptance
For the same owned game, compare Eden vs Peanuts Native on the same repeatable scene, resolution, refresh rate, game FPS cap, driver, performance/fan and power settings, mods and warmup. Record frame-generation/upscaling state and whether shaders are cold or warm in notes. Start with frame generation off in both runtimes, repeat alternating order; compare measured device temperature, available memory, system CPU/GPU, policy caps and battery-terminal power. Device telemetry alone cannot establish equal performance or per-game RAM. Test with both runtimes' own overlays off then on separately from Heimdall HUD; avoid treating compositor costs as game costs. Confirm interrupted recovery and standard/lightweight mode. No physical results yet.
