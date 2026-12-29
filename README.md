<div align="center">

# OpenFuel

**An offline calorie and macro diary for Android**

[Download v1.2 APK](https://github.com/sarvesh04-st/OpenFuel/releases/download/v1.2/OpenFuel-1.2.apk) · [Release notes](CHANGELOG.md) · [User guide](docs/guide.md)

Android 8.0+ · Kotlin · Jetpack Compose

</div>

OpenFuel starts with an empty diary. Enter the nutrition values from a label once, save the food, and reuse it in meals or recipes. Compare training and rest days, track your targets and see how much of each average comes from complete records.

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

Download **OpenFuel-1.2.apk** from the [v1.2 release](https://github.com/sarvesh04-st/OpenFuel/releases/tag/v1.2) and open it on an Android 8.0 or newer device. The package is `dev.openfuel`, version code 13.

**Updating from 1.1.1?** Export your diary first and keep a copy off the phone. JSON backups exclude photos. For progress photos, also save a verified archive through **Settings → Backup centre**. Install over the existing app. If Android reports a signing conflict, keep the existing installation and its data intact. Version 1.2 writes diary format 6, which older versions cannot open.

<details>
<summary>APK checksum (SHA-256)</summary>

```text
2B69BEBBD98D47CD994B2B80CFDA09B9568917F4E1B2A486F179190924F7E1DE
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

- All 157 automated tests passed. Android lint reported 0 errors, 32 warnings and 3 hints.
- An Android 9 emulator upgraded a populated v1.1.1 diary to v1.2 in place. Entries, settings, snapshots and a private test photo survived the first save and restart.
- Physical-device checks remain open for performance, widgets, lock and unlock, reminder delivery, scheduled folder backups and Health Connect. The emulator showed slow frames during switch animations.

## Privacy

The diary stays in app-private storage. Optional Health Connect integration reads weight after you grant permission. Exported JSON files and reports are unencrypted. A folder provider you choose may sync files outside the device. Uninstalling OpenFuel removes its local data, so keep a separate backup.

Space Grotesk is distributed under the [SIL Open Font License](app/src/main/assets/SpaceGrotesk-OFL.txt).
