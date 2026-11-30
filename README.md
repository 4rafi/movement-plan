# Movement Plan

Rafi's personal Android app for the daily loop: log weight, mark a fast, train, and walk. v2.0.0 is a native app (Kotlin, Jetpack Compose, Room, Glance). It installs over v1.0.6 in place and starts with an empty log.

- `applicationId` `com.rafi.movementplan`
- `minSdk` / `targetSdk` 36 (Android 16)
- `compileSdk` 37.1
- `versionName` 2.0.0 (`versionCode` 8)
- English only. Fully offline. No account.

## Screens

Four tabs: Today, Train, Track, and Plan. Settings opens from the gear. The first launch asks for height, an optional weight, and a weekly walk target.

Weight and height are stored in metric. The units setting only changes what you see. The walk target is stored per week, starting at 90 minutes, and can step up by 15 after two weeks at or above that week's target, up to 150. It does not lower itself. Settings can override it. Backup to a file is shown but stays off until v2.1.

## Widget

The 4×1 Today widget is the v1 card (Log, Fast, Train, Walk), hosted by Glance so it still follows the phone's light and dark mode. Walk shows `{minutes}/{target} min`. Tapping a ring opens Track, Today, Train, or Plan. The widget reads Room, not the old WebView snapshot.

## Build

```bash
./gradlew assembleDebug testDebugUnitTest
```

The debug APK is signed with the committed keystore `keystore/debug.keystore` (alias `androiddebugkey`, store and key password `android`) using JAR v1 plus APK Signature Scheme v2 and v3. Release uses the same key and is not minified. Output: `app/build/outputs/apk/debug/MovementPlan-debug.apk`.

JDK 21. The first launch clears leftover v1 WebView data and the `movement_plan_widget` snapshot once. It does not import the v1 weight log.

A debug launch can load the Layout 1 example numbers for screenshots:

```bash
adb shell am start -n com.rafi.movementplan/.MainActivity --ez com.rafi.movementplan.extra.SEED_DEMO true
```

That extra is ignored on release builds and is not part of normal use.
