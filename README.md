# Movement Plan

Rafi's personal Android app for the daily loop: log weight, mark a fast, train, and walk. v2.2.0 is a native app (Kotlin, Jetpack Compose, Room, Glance, Filament). It installs over v1.0.6, v2.0.0, and v2.1.0 in place. A first install starts with an empty log.

- `applicationId` `com.rafi.movementplan`
- `minSdk` / `targetSdk` 36 (Android 16)
- `compileSdk` 37.1
- `versionName` 2.2.0 (`versionCode` 10)
- English only. Fully offline. No account.

## Screens

Four tabs: Today, Train, Track, and Plan. Settings opens from the gear. The first launch asks for height, an optional weight, and a weekly walk target.

Weight and height are stored in metric. The units setting only changes what you see. The walk target starts at 90 minutes and can step up by 15 after two genuinely consecutive weeks at or above that week's stored target, up to 150. A skipped week breaks the run. It does not lower itself. Settings can override the current week and can turn auto step-up off. Each ring shows its own streak. Settings can back up and restore a JSON file the user keeps.

Seated Core exercises open an inline 3D player (one viewport at a time) that plays the v1 motion pack on a smooth mannequin. Resistance, Digestion, and Walk stay on the static list.

## Widget

The 4×1 Today widget is the v1 card (Log, Fast, Train, Walk) and fills its home-screen slot. Glance hosts it so it still follows the phone's light and dark mode. Walk shows `{minutes}/{target} min`. Tapping a ring opens Track, Today, Train, or Plan. The widget reads Room, not the old WebView snapshot.

## Build

```bash
./gradlew testDebugUnitTest assembleRelease
```

Release is minified with R8 and resource shrinking, and signed with the committed keystore `keystore/debug.keystore` (alias `androiddebugkey`, store and key password `android`) using JAR v1 plus APK Signature Scheme v2 and v3. Debug uses the same key and is not minified. Output: `app/build/outputs/apk/release/MovementPlan-release.apk`.

JDK 21. The first launch deletes leftover v1 WebView files and the `movement_plan_widget` snapshot once, without starting a WebView. It does not import the v1 weight log. The Today widget provider class is still `com.rafi.movementplan.TodayWidgetProvider`, so an update keeps a widget that is already on the home screen.
