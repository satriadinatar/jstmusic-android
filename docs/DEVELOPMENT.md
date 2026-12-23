# Development

## Prerequisites

- JDK 25 (`JAVA_HOME`)
- Android SDK in `~/Android/Sdk`: `platform-tools`, `platforms;android-37.2`, `build-tools;36.0.0`
- For device tests: `emulator` and `system-images;android-36;google_apis;x86_64`, with access to `/dev/kvm`

Gradle comes from the wrapper, whose distribution checksum is pinned. Point it at the SDK in `local.properties`
(not committed):

```properties
sdk.dir=/home/you/Android/Sdk
```

## Checks

```bash
./gradlew test lint assembleDebug     # what CI runs
./gradlew :core:innertube:test        # one module
```

Warnings fail the build, in Kotlin and in lint.

## Device tests

```bash
~/Android/Sdk/emulator/emulator -avd jst_api36 -no-window -no-audio -no-boot-anim &
~/Android/Sdk/platform-tools/adb wait-for-device
./gradlew :playback:assembleDebugAndroidTest
adb install -r -t playback/build/outputs/apk/androidTest/debug/playback-debug-androidTest.apk
adb shell am instrument -w \
  com.satriadinatar.jstmusic.playback.test/com.satriadinatar.jstmusic.playback.PlaybackTestRunner
```

The build is sized for a 14 GB machine. Do not run Android Studio, the emulator and several Gradle builds at once.

## Security rules for contributors

- Never commit cookies, tokens, account data, signed stream URLs or keystores, including inside test fixtures.
- Never add an HTTP logging interceptor, and never put URLs or headers in exception messages.
- Builds that are shared must not contain anyone's account or cookies.
