# Copyright, license and third-party notices

## Heimdall-authored code
Copyright (c) 2026 Aleksandar Dukovski.

The project's original source is being made available under **GNU AGPL
version 3 only** (SPDX: AGPL-3.0-only), in the root `LICENSE`. This grant
applies to code the Heimdall copyright holder is authorized to license.
It does not purport to change third-party copyright or license obligations.

## Xendroid Plus (adapted source)
Project: https://github.com/phforner0/Xendroid-Plus
Copyright: Xendroid+ authors and contributors.
License: GNU Affero General Public License version 3 (AGPL-3.0).
Source revision: 8b1919d36a2634759d829342f1524678c5e1c1fc
Source file: app/src/main/java/xendroid/compose/sessions/RunPerformance.kt

Heimdall's `engine/.../duko/DukoFrameTimeHistogram.kt` adapts its
per-frame histogram percentile traversal; local validation, output
contract and tests were added. The upstream copyright and source URL
are retained in its header and `docs/SOURCE_PROVENANCE.md`.
No Xendroid runtime or HUD component is incorporated.

## PULSE (OPEN COMPATIBILITY ISSUE — NO RELEASE CLEARANCE)
Project: https://github.com/keiretrogaming/pulse
License distributed upstream: GNU General Public License version 2.
Earlier Heimdall `ComposeHudHost.kt` was documented as closely
structurally similar to PULSE `OverlayViewHost.kt`. A separate AndroidX
attachment-scope implementation now replaces that version, pending an
independent provenance review of the full HUD code.
The original provenance remains unsettled; this AGPL proposal
**does not relicense PULSE code**. Do not distribute a combined AGPL
APK until this is reviewed and resolved; GPLv2-only and AGPLv3
cannot simply be combined without an additional applicable grant.

## Other references/dependencies
ClusterTune (MIT): https://github.com/AurelioB/ClusterTune — a
read-only provider contract is consulted; preserve relevant MIT notices
for any future source inclusion.
VTools (GPL-3.0): https://github.com/ramabondanp/vtools_en —
monitoring concepts were studied; no VTools source is imported.
Third-party Android and Kotlin libraries are governed by their
own respective license texts. Audit them in the release inventory.

See `docs/OPEN_SOURCE_COMPLIANCE.md` before issuing any public binary.

## Gradle Wrapper (build tooling, not bundled in the Android APK)
Source: https://github.com/gradle/gradle/tree/v8.11.1
Copyright: Gradle original authors; Apache License 2.0 and upstream component notices.
Unmodified gradlew, gradlew.bat and gradle-wrapper.jar from the official v8.11.1 tag;
upstream license and notices: `gradle/wrapper/UPSTREAM-LICENSE.txt`.
Release checksum reference: https://gradle.org/release-checksums/.

## Sentinel / Horizon identity
Original Heimdall-specific vector interpretation of the approved Horizon winged guardian concept (option 05); no third-party icon pack or font incorporated in the mark.

## Peanuts Native reference

The session-report v1 consumer and presentation are independently implemented against the documented format and the observed producer behavior. Reference: igawa6/peanuts-native commit a5ff1590ba4fad0fc6ee1cd441515acfa7c36e8c, peanuts-docs/development/SESSION-REPORT.md, Session.java and GameStats.java. No upstream source copied in this batch. The separate pre-existing licensing release blockers remain.
