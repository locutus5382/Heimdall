# Heimdall open-source licensing and release gate (10 December 2026)

## Decision
Heimdall-authored portions are intended for public free-of-charge
distribution under **AGPL-3.0-only**; root `LICENSE` contains the unmodified
full license. Free-of-charge is not an exception to license terms.
This change does **not** make the current APK distribution-ready.

## License compatibility blocker — must be resolved before APK release
`docs/SOURCE_PROVENANCE.md` identified `ComposeHudHost.kt` as closely
structurally similar to PULSE `OverlayViewHost.kt`; upstream PULSE
distributes its project under GPL version 2. GPLv2-only is not
automatically compatible with AGPL version 3. Merely renaming or lightly
rewriting a possibly derived class does not cure source provenance.

A structurally separate, attachment-scoped AndroidX lifecycle owner has now been
implemented in `ComposeHudHost.kt` with dedicated instrumentation tests. This is
a **candidate replacement**, not a legal determination: compare its provenance
and remaining HUD references to PULSE, and run emulator/Odin lifecycle tests.

Required choice before **any combined APK distribution**:
1. Establish that the relevant PULSE code is legitimately available
   under an AGPLv3-compatible grant, with evidence of that grant; **or**
2. Replace any protectable PULSE-derived implementation with a genuinely
   independently designed and reviewed alternative, tested on physical Odin
   hardware for lifecycle, overlay and service recovery.

**Do not** merge/release on the assumption that the first option exists.
The current repo's public source visibility and GitHub CI status do not
provide license clearance. The copyright grant in root `LICENSE` applies
only to material whose authors can grant it. Obtain a legal review if
source provenance remains unclear.

## Xendroid adaptation
- Origin: https://github.com/phforner0/Xendroid-Plus
- Revision: `8b1919d36a2634759d829342f1524678c5e1c1fc`
- Source: `app/src/main/java/xendroid/compose/sessions/RunPerformance.kt`
- Copied/adapted math: histogram cumulative-percentile traversal only;
  kept AGPL license, copyright notice, source path and revision.
- Heimdall file: `engine/src/main/kotlin/com/locutus5382/heimdall/engine/duko/DukoFrameTimeHistogram.kt`
- Automated regression tests cover sparse, invalid, overflow and tail bins.
- Explicit user-selected offline Xendroid histogram import is implemented; no live cross-app FPS ingestion is implemented or claimed.

## Other distribution checklist
- [ ] Independently review the new AndroidX attachment-scoped HUD host and
      remaining HUD sources for PULSE provenance; document the clearance basis.
- [ ] Resolve PULSE provenance and confirm code/asset license compatibility.
- [ ] Audit every dependency, bundled binary, source contribution, icon and font.
- [ ] Keep unmodified AGPLv3 text and all required upstream attributions.
- [ ] Attach the **corresponding complete source** and the precise Git commit
      for each externally distributed APK/build, including build scripts.
- [ ] Include copyright/license notices in distribution and accessible
      app documentation; preserve modifications notices and permissions.
- [ ] Ensure no proprietary or incompatible source was copied into the build.
- [ ] Verify CI, app signing, Android 35 recorder tests and physical Odin
      runtime/memory impact; none of those constitute legal review.
- [ ] Do not change Alex² Music, Skolo or any other application's license.

Current status: **source-level AGPL transition, adapted analysis component,
and candidate AndroidX HUD host replacement proposed; NOT cleared for public
APK distribution**.
