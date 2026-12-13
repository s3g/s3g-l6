# Development

The project deliberately avoids Gradle and third-party runtime dependencies.
The APK build uses the Android SDK command-line tools directly, following the
approach proven on the original SM-T700 s3g ROUT application.

## Commands

```sh
./scripts/test.sh
./scripts/build.sh
```

Set `ANDROID_SDK_ROOT` or `ANDROID_HOME` if the SDK is not in the standard
location. Set `JAVA_HOME` to a JDK 17 installation when needed.

`scripts/test.sh` compiles only the platform-independent control core and MIDI
stream parser. `scripts/build.sh` compiles the complete Android app, aligns the
APK, signs it with a local debug key, and verifies the result.

## Hardware validation

Before publishing a build, test with the exact APK and physical L6:

- direct SM-T700 OTG enumeration and reconnect after cable removal;
- input and output port 2 selection rather than the MIDI I/O or Editor ports;
- L6 hardware encoder changes moving the matching tablet controls;
- tablet changes moving the L6 encoder rings without feedback loops;
- touch takeover while automation or an LFO is active;
- scene interpolation and crossfade traffic at conservative update rates;
- AUX link behavior, including unlinking without a jump;
- background/foreground and sleep/wake recovery.

Do not infer hardware acceptance from a successful APK build.
