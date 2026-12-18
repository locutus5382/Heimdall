# Heimdall source and release checklist

Heimdall is licensed under [GNU AGPL version 3 only](../LICENSE).
[NOTICE.md](../NOTICE.md) records authorship, adaptations and references.

## HUD review, 19 December 2026

The [source comparison](SOURCE_PROVENANCE.md) found no copied PULSE
implementation in the current HUD. The earlier host was replaced.
The old host warning is retired for the reviewed source revisions.
The checks below still apply to each APK.

## Xendroid adaptation
- Origin: https://github.com/phforner0/Xendroid-Plus
- Revision: `8b1919d36a2634759d829342f1524678c5e1c1fc`
- Source: `app/src/main/java/xendroid/compose/sessions/RunPerformance.kt`
- Copied/adapted math: histogram cumulative-percentile traversal only;
  kept AGPL license, copyright notice, source path and revision.
- Heimdall file: `engine/src/main/kotlin/com/locutus5382/heimdall/engine/duko/DukoFrameTimeHistogram.kt`
- Automated regression tests cover sparse, invalid, overflow and tail bins.
- Explicit user-selected offline Xendroid histogram import is implemented; no live cross-app FPS ingestion is implemented or claimed.

## Checks for each release

- [ ] Audit every dependency, bundled binary, source contribution, icon and font.
- [ ] Keep unmodified AGPLv3 text and all required upstream attributions.
- [ ] Attach the **corresponding complete source** and the precise Git commit
      for each externally distributed APK/build, including build scripts.
- [ ] Include copyright/license notices in distribution and accessible
      app documentation; preserve modifications notices and permissions.
- [ ] Ensure no proprietary or incompatible source was copied into the build.
- [ ] Verify CI, app signing, Android 35 recorder tests and physical Odin
      runtime/memory impact; none of those constitute legal review.
