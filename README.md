# Movement Plan

Rafi's personal Android app for the daily loop: log weight, mark a fast, train, and walk. v2.0.0 is a native app (Kotlin, Jetpack Compose, Room, Glance). It installs over v1.0.6 in place and starts with an empty log.

- `applicationId` `com.rafi.movementplan`
- `minSdk` / `targetSdk` 36 (Android 16)
- `compileSdk` 37.1
- `versionName` 2.0.0 (`versionCode` 8)
- English only. Fully offline. No account.

## Screens

Four tabs: Today, Train, Track, and Plan. Settings opens from the gear. The first launch asks for height, an optional weight, and a weekly walk target.

Weight and height are stored in metric. The units setting only changes what you see. The walk target is a fixed setting, 90 minutes unless you change it during setup or in Settings. Each week stores a snapshot of that target. Streaks and the automatic walk ramp wait until v2.1. Backup to a file is shown but stays off until v2.1.

## Widget

The 4×1 Today widget is the v1 card (Log, Fast, Train, Walk), hosted by Glance so it still follows the phone's light and dark mode. Walk shows `{minutes}/{target} min`. Tapping a ring opens Track, Today, Train, or Plan. The widget reads Room, not the old WebView snapshot.

## Build

```bash
./gradlew testDebugUnitTest assembleRelease
```

Release is minified with R8 and resource shrinking, and signed with the committed keystore `keystore/debug.keystore` (alias `androiddebugkey`, store and key password `android`) using JAR v1 plus APK Signature Scheme v2 and v3. Debug uses the same key and is not minified. Output: `app/build/outputs/apk/release/MovementPlan-release.apk`.

JDK 21. The first launch deletes leftover v1 WebView files and the `movement_plan_widget` snapshot once, without starting a WebView. It does not import the v1 weight log. The Today widget provider class is still `com.rafi.movementplan.TodayWidgetProvider`, so an update keeps a widget that is already on the home screen.
