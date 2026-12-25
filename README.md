# Morphy

[![CI](https://github.com/SanjaiPG/Morphy/actions/workflows/ci.yml/badge.svg)](https://github.com/SanjaiPG/Morphy/actions/workflows/ci.yml)

**Your photos on the home screen, changing with calm animations.**

Morphy is a free Android widget. Pick an album, choose an animation, and add it to your home screen.

<p align="center">
  <img src="docs/animations.webp" width="720" alt="The Dissolve, Tiles and Blinds animations changing between sample pictures">
</p>

<p align="center">
  <img src="docs/home.png" width="240" alt="The main screen with a live preview of the widget">
  <img src="docs/filters.png" width="240" alt="Choosing a photo filter">
  <img src="docs/frames.png" width="240" alt="Choosing a frame">
</p>

<p align="center"><sub>Shown with Morphy's built-in sample pictures.</sub></p>

[Features](#features) · [Install on your phone](#install-on-your-phone) · [Add the widget](#add-the-widget) · [Problems](#problems) · [Privacy](#privacy) · [Build](#build)

## Features

- **Photos your way:** pick single photos, or follow a whole album so new photos appear by themselves.
- **Ten looks:** Still, Dissolve, Tiles, Blinds, Drift, Breathe, Veil, Tide, Patchwork and Glide.
- **Frames and filters:** four frames and seven filters, previewed live.
- **Your pace:** animated widgets change every 4, 8 or 20 seconds. Still changes every 15 minutes to once a day.
- **Separate widgets:** each one keeps its own photos and look.
- **Tap to control:** the left and right edges change the photo, and the middle opens the editor.

## Install on your phone

You need Android 8.0 or newer. Morphy isn't on Google Play, so you install it from a file.

1. On your phone, open the [latest release](https://github.com/SanjaiPG/Morphy/releases/latest).
2. Under **Assets**, tap the file ending in `.apk` to download it.
3. Open the downloaded file from the notification or your **Downloads** folder.
4. If Android says it can't install unknown apps, tap **Settings**, turn on **Allow from this source**, and go back.
5. Tap **Install**, then **Open**.

Google Play Protect may warn that it doesn't know the app, because it didn't come from the Play Store.

**To update,** install the newer APK the same way. Your widgets and settings stay.

### Install from a computer

Use this if there is no release yet, or if you want to change the code.

1. On your phone, open **Settings → About phone** and tap **Build number** seven times. On Samsung phones it's under **Software information**.
2. In **Developer options**, turn on **USB debugging**.
3. Connect the phone by USB and allow the computer when the phone asks.
4. Open this project in Android Studio, choose your phone at the top, and press **Run**. Or run `sh ./gradlew installDebug`.

## Add the widget

1. Open Morphy and tap **Sample scenes** at the top. Allow photo access, then choose an album. To pick single photos instead, tap the button beside it.
2. Swipe through the animations at the bottom, and set the filter, frame and timing on the right.
3. Tap **Add to home** and confirm.
4. Hold the widget on your home screen to move or resize it.

After that, tap the **left or right edge** of the widget to change the photo, and the **middle** to edit it.

## Problems

| Problem | What to do |
| --- | --- |
| Samsung phone blocks the install | Turn off **Settings → Security and privacy → Auto Blocker**, install Morphy, then turn it back on |
| "App not installed" | An older copy may be signed with a different key. Uninstall it and try again. You'll need to add your widgets again |
| "No photos to show" | Tap the widget and choose an album, and check that Morphy may see your photos |
| **Add to home** does nothing | Some launchers don't support it. Hold an empty spot on the home screen, tap **Widgets**, and drag Morphy out |
| Still changes late | Android decides the exact time to save battery, so it can be later than the time you chose |

## Privacy

Morphy has no internet permission, so your photos stay on your phone. It has no ads, accounts or tracking.
Photo access is used only to show the photos and albums you choose.

## Build

You need Android Studio with Android SDK 37 and JDK 21. Open the folder in Android Studio, or run:

```sh
sh ./gradlew assembleDebug                  # build
sh ./gradlew testDebugUnitTest lintDebug    # check
```

On Windows, use `gradlew.bat` instead of `sh ./gradlew`.

## Code

| Folder | What it does |
| --- | --- |
| `ui/` | App screens and the widget editor, in Jetpack Compose |
| `widget/` | The home-screen widget: updates, taps, animations and memory limits |
| `render/` | Draws photos with their frame and filter |
| `data/` | Reads the gallery and saves settings |
| `domain/model/` | Effects, frames, filters and settings |

To add an animation, add it to `TransitionEffect`, describe it in `widget/Motion.kt`, and add its `res/anim` and `res/layout` files.

## Release

Create a signing key once and keep a backup. If you lose it, people can't update the app without uninstalling it first.

```sh
keytool -genkeypair -v -keystore release.jks -alias morphy -keyalg RSA -keysize 4096 -validity 10000
```

**On your computer:** create `keystore.properties` in the project folder. Git ignores it, along with `.jks` files.

```properties
storeFile=release.jks
storePassword=...
keyAlias=morphy
keyPassword=...
```

Then run `sh ./gradlew assembleRelease`. Without a key, the release APK is built unsigned.

**On GitHub:** under Settings → Secrets and variables → Actions, add `KEYSTORE_BASE64` (the `.jks` file encoded as base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. For each release, raise `versionCode` and `versionName` in `app/build.gradle.kts`, commit, and push a matching tag such as `v1.0`. GitHub then builds the signed APK and publishes it.

## License

[MIT](LICENSE)
