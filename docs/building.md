# Building and testing

## What you need

- JDK 17
- Android SDK with platform 35 (Android Studio installs both)
- A phone with Android 12 or newer

## Build and install

```
./gradlew assembleDebug
```

On Windows, use `.\gradlew.bat`. If Gradle can't find the SDK, open the folder once in Android Studio, or add `sdk.dir=<path to the SDK>` to `local.properties`.

The app is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it over USB:

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also copy the file to the phone and open it there. Android will ask you to allow installs from that app.

Builds from different computers are signed with different keys. To switch between your own build and the one in Releases, you have to uninstall first, which clears the sign-in, settings and efficiency log.

## Build a release

```
./gradlew testDebugUnitTest assembleRelease
```

The app is written to `app/build/outputs/apk/release/app-release.apk`. It is signed with your computer's debug key (`debug.keystore` in the `.android` folder of your home folder). Keep a private backup of that file: without it, you can't publish updates that install over earlier versions. Never commit it.

For each release:

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run the tests and build from a clean checkout.
3. Create a GitHub release tagged `v<version>`, attach the APK, and put its SHA-256 in the notes.

## Test

```
./gradlew testDebugUnitTest
```

This checks decoding, merging and the efficiency sums. It also opens every screen with made-up data and saves pictures to `app/build/screenshots`, so look through those after changing a screen.

Tests never contact MG's servers: all connections are sent to a closed port. They don't need a phone, but the first run downloads the Android test files.

Real commands can only be tested on a car. Each has a test button in Diagnostics, and those send the real command.

## Use your own car picture and icon

To use your own, put files with the same names under `app/src/debug/res`, which git ignores:

| File | What it is |
| --- | --- |
| `drawable-nodpi/car_im6_side.png` | Side view, facing left, transparent background, 800 x 285 |
| `drawable/ic_launcher_foreground.xml` | App icon, as a 108 x 108 vector |

Debug builds use these in place of the ones in `app/src/main/res`.

## Contributing

Never commit account details, tokens, VINs, registrations, locations or unedited Diagnostics reports.
