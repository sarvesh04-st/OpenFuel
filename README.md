<div align="center">

# MacroFitt

**An offline calorie and macro diary for Android**

[Download v1.2.1 APK](https://github.com/sarvesh04-st/OpenFuel/raw/refs/heads/main/downloads/MacroFitt-1.2.1.apk) · [Release notes](CHANGELOG.md) · [User guide](docs/guide.md)

Android 8.0+ · Kotlin · Jetpack Compose

</div>

MacroFitt starts with an empty diary. Enter the nutrition values from a label once, save the food, and reuse it in meals or recipes. Compare training and rest days, track your targets and see how much of each average comes from complete records.

| Daily diary | Trends and comparisons | Recipe builder | Gym and tracking |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/diary.png" width="215" alt="Daily calorie ring, macro targets and meals"> | <img src="docs/screenshots/analytics.png" width="215" alt="Thirty-day calorie trends compared with the previous month"> | <img src="docs/screenshots/recipe.png" width="215" alt="Overnight oats recipe with calories per bowl"> | <img src="docs/screenshots/gym.png" width="215" alt="Optional gym trackers and daily goals"> |

*Screenshots use sample data.*

## What you can do

- **Log food your way.** Enter calories directly or estimate them from macros. Save portions per serving or per 100 g, build recipes, plan meals and undo edits.
- **Track what matters.** Choose optional micronutrients, water, weight, caffeine, supplements and workout meal tags. Hiding a tracker keeps its history.
- **Compare your progress.** Review daily intake, weekly budgets, meal contributions and weight trends. Use the completed-day filter or export summaries as CSV, PDF or PNG.
- **Keep control of your diary.** The app has no account requirement or internet permission. You choose where to export backups and whether to include photos or password protection.

## Install or update

Download [**MacroFitt-1.2.1.apk**](https://github.com/sarvesh04-st/OpenFuel/raw/refs/heads/main/downloads/MacroFitt-1.2.1.apk) and open it on Android 8.0 or newer. Version code 14 keeps the original Android package `dev.openfuel` and signing identity.

**Updating from OpenFuel?** Export your diary and keep a copy off the phone. For progress photos, save a verified archive through **Settings → Backup centre**. Install MacroFitt over the existing app. Your diary, saved foods and preferences stay in place. If Android reports a signing conflict, keep your current installation and its data intact.

<details>
<summary>APK checksum (SHA-256)</summary>

```text
DD7E380BAB8839C306066CDDD875CACC76AE2F330138AE9D0D65FCF523AD58DC
```

</details>

## Build from source

Open the project in Android Studio or use the included Gradle wrapper. The verified build used OpenJDK 25, Gradle 9.3.1, Android SDK 36.1 and Build Tools 36.0.0. Configure the SDK in Android Studio or set `ANDROID_HOME`.

```sh
./gradlew :app:assemblePersonal :app:testDebugUnitTest :app:lintDebug
```

On Windows, run `.\build.ps1 -Check` in PowerShell. The APK is written to `app/build/outputs/apk/personal/app-personal.apk`.

Local builds use your own Android debug key by default. The download uses the original project signing identity. A local build signed with a different key cannot update the published APK in place. Use an emulator or the separate `dev.openfuel.probe` variant for testing.

## Verification

- All 158 automated tests passed. Android lint reported 0 errors, 31 warnings and 3 hints.
- An Android 9 emulator upgraded a populated OpenFuel v1.2 installation to MacroFitt v1.2.1. The diary, appearance settings, three snapshots and private test photo were unchanged after restart.
- Physical-device checks remain open for performance, widgets, lock and unlock, reminder delivery, scheduled folder backups and Health Connect. The emulator showed slow frames during switch animations.

## Privacy

The diary stays in app-private storage. Optional Health Connect integration reads weight after you grant permission. Exported JSON files and reports are unencrypted. A folder provider you choose may sync files outside the device. Uninstalling MacroFitt removes its local data, so keep a separate backup.

Space Grotesk is distributed under the [SIL Open Font License](app/src/main/assets/SpaceGrotesk-OFL.txt).
