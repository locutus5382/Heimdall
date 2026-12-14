# Peanuts Native technical reference

Reviewed upstream commit a5ff1590ba4fad0fc6ee1cd441515acfa7c36e8c.
- Session report v1: https://github.com/igawa6/peanuts-native/blob/a5ff1590ba4fad0fc6ee1cd441515acfa7c36e8c/peanuts-docs/development/SESSION-REPORT.md
- Source: android/app/src/main/java/dev/peanuts/ingame/Session.java, ui/GameStats.java, overlay/Hud.java, overlay/SocZones.java and dev/nxnative/android/Overlay.java.
- Producer derives new frame counts by overlap matching; whole-session low1 histogram saturates at 100ms, history retains at most four hours then exports at most 120 points, and settings are reported strings. Do not equate FPS with Xendroid guest frames, infer P99 from reported 1% low, reconstruct time, assume a shared workload or attach imported points to device telemetry.
- Provider is non-exported with URI grants for sharing. User chooses a file through SAF. No direct access to private data or live polling. A cooperative future bridge needs explicit consent, sequence IDs, frame semantics (guest/presented/generated), monotonic timestamps, bounds and gap counts.
- Upstream README says GPL-3.0-or-later; root LICENSE includes MIT terms and Android NOTICE describes mixed provenance. Independently implemented format consumer; no upstream code copied.
- Native in-game bitmap rendering cannot be transplanted into an independent Android overlay. Use bounded caches and existing recorder stream instead; alternate Canvas renderer requires separate measured validation.
- Device-wide memory/own-process RSS diagnostics only. Third-party process/GPU allocation access and reliable battery runtime estimation remain future investigations.
