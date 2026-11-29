# Movement Plan

Android app for the treadmill, strength, and digestion planner. The UI is `app/src/main/assets/movement_plan.html`, shown in a WebView (`com.rafi.movementplan`).

- minSdk 26
- targetSdk 36
- compileSdk 37
- versionName 1.0.5 (versionCode 6)

Daylight UI with Home, Train, Track, and Plan. Settings stores height (default 179 cm) and an optional goal weight on the device. The weight log stays on the device and starts empty. Until the first entry, Home shows 135 kg at 179 cm (BMI 42.1). Goal lines stay hidden until a goal is set.

A 4×1 Today widget shows Log, Fast, Train, and Walk. Walk minutes are the same figure as the Weekly walking target card: each ticked walk day counts 30 minutes, capped at 150. Colors and sizes live in `res/values/dimens.xml`, `res/values/colors.xml`, and `res/values-night/colors.xml`.

The page keeps the weight log and settings where they already are (`movementPlan.weights.v1`, `movementPlan.settings.v1`). The weekly checklist is `movementPlan.checklist.v1` (`weekStart` is the Monday of the local week, `days` are weekday numbers). Fasted today is `movementPlan.fast.v1` (`date`, `on`). On load and whenever those widget inputs change, the page calls `MovementPlan.updateToday(json)` with `date`, `logDone`, `fastDone`, `trainDone`, `walkMin`, and `walkTargetMin`. The host stores that snapshot and redraws the widget. A snapshot from another local date is shown as not done.

## Build

Open the project in Android Studio, or from this directory:

```bash
./gradlew assembleDebug
```

The debug APK is signed with the committed project keystore `keystore/debug.keystore` (alias `androiddebugkey`, store and key password `android`) using JAR v1 plus APK Signature Scheme v2 and v3, so a copy that has been emailed or downloaded still installs. Debug builds use that file instead of `~/.android/debug.keystore`.

Output: `app/build/outputs/apk/debug/app-debug.apk`
