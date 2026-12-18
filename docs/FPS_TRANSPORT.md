# Optional FPS transport

Keep the public TimestatsTransport and TimestatsTransportFactory signatures stable.
The app works without a plugin. Only place a reviewed Android library in
`fps-transport-plugin/`. Its presence includes its Gradle build logic and
packages the dependency in every app variant, including release. The directory
is ignored by Git. Use a clean checkout for standard builds.

## Provider contract

The library depends on :engine. Supply one public, no-argument implementation of
`com.heimdall.fps.transport.TimestatsTransportFactory`. Register its fully qualified
class name as a single line in
`src/main/resources/META-INF/services/com.heimdall.fps.transport.TimestatsTransportFactory`.
The plugin owns consumer shrink rules, metadata and its tests. No shared file edits.

Application startup discovers the first factory. Missing or invalid service metadata
leaves the transport disconnected. Both construction and create(platformContext: Any)
run on the main thread and must do no I/O or resource acquisition. The argument
is the Android Application. Return a fresh transport for each session. The FPS
toggle and an active recording or preview gate creation. ClusterTune takes precedence.

## Deadlines

| Provider stage | Shared budget | Operations in order |
|---|---:|---|
| Start | 3000 ms | isAvailable, start |
| Read | 1500 ms | foreground, -dump, foreground, parsing |
| Close | 1000 ms | stop, including partial starts |

These are cooperative deadlines. Propagate cancellation, bound blocking work and
keep stop idempotent. Return raw stdout on success and failures separately.
The cumulative counters require consecutive snapshots. Only request `-dump`. Never enable, disable or reset shared counters, including during recovery. Clearing
invalidates that calculation. No histogram format is assumed by this contract.

## Verification

Run the following in a clean checkout and again with a reviewed test plugin.

```sh
./gradlew :engine:test :app:assembleDebug :app:assembleLeanDebug :app:assembleReleaseQa
```

With a plugin also run its own tests. In each APK check cold startup, disabled
monitoring, preview, recording, stop and restart. Verify the fixture is discovered
in minified builds and that missing data leaves gaps. Test cancellation during
startup and reads. Confirm the next session starts after cleanup.
