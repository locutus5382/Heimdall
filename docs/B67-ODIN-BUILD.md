# Heimdall B67 · Mac build and Odin checks

## Prepare the checkout

The Mac needs JDK 17, Android SDK Platform 36 and Build Tools 36.0.0. The commands create a fresh checkout under Desktop/Heimdall. Your earlier checkouts and Android recordings stay in place.

```bash
mkdir -p "$HOME/Desktop/Heimdall"
cd "$HOME/Desktop/Heimdall" &&
git clone --branch feature/b67-stabilization --single-branch https://github.com/locutus5382/Heimdall.git Heimdall-B67
```

Extract the reviewed plugin into `~/Desktop/Heimdall/Heimdall-B67/fps-transport-plugin/`. Its module build file should be immediately inside that folder. Avoid an extra nested `fps-transport-plugin/` directory. The plugin needs to implement the existing B57 interface and own its service registration and shrink rules.

## Build both modules

```bash
(
  set -e
  cd "$HOME/Desktop/Heimdall/Heimdall-B67"
  export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
  export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
  if [[ ! -f fps-transport-plugin/build.gradle.kts && ! -f fps-transport-plugin/build.gradle ]]; then
    printf '%s\n' 'Cannot find the FPS plugin module. Check the extraction path.'
    exit 1
  fi
  ./gradlew :engine:test :app:testDebugUnitTest :app:assembleLeanDebug
  open app/build/outputs/apk/leanDebug/
)
```

The APK is `app/build/outputs/apk/leanDebug/app-leanDebug.apk`. This command builds with the local plugin without requiring a Git commit of that plugin. To validate a clean standard checkout, use `bash scripts/build_odin_qa.sh` before adding the plugin. Build on the Mac that already has the prior debug signing key so the Odin can update in place. If Android rejects the update signature, keep the installed copy and locate the matching key.

## Device checks

- Open Tools → Frame monitoring. Check discovery, opt in to the transport and enable Show FPS in HUD. Record in Eden, visit PULSE, then return to Eden. Look for an honest gap and recovery in the same HUD slot. Save and inspect the recorded package and gaps. With active ClusterTune Auto Tune, confirm the applicable source or pause message.
- Add a notification bookmark while recording. Stop from the tile. Confirm the marker appears in Analyze and the Live summary shows the saved run. Try the old notification after starting a new run. An old bookmark must never affect the new session.
- Check an interrupted run and a run with FPS disabled. Confirm the summary only displays measurements with evidence. Compare as A opens the existing comparison picker, where you can choose B and export the PDF.
- Verify the dark HUD and white PDF separately. A uses a solid trace. B uses a dashed trace. Check both on the handheld and verify the exported PDF at normal page scale.
- Run the same gameplay scene with the HUD hidden, minimized and expanded, using Tools → Diagnostics → Memory & CPU. Record actual overhead, recording stability and FPS recovery before promoting the build.
