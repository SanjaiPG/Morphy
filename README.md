# Morphy

[![CI](https://github.com/SanjaiPG/Morphy/actions/workflows/ci.yml/badge.svg)](https://github.com/SanjaiPG/Morphy/actions/workflows/ci.yml)

An Android home-screen widget that shows your photos and changes them with calm animations.

## Features

- **Photos your way:** pick single photos, or follow a whole album so new photos appear by themselves.
- **Ten looks:** Still, Dissolve, Tiles, Blinds, Drift, Breathe, Veil, Tide, Patchwork and Glide.
- **Frames and filters:** four frames and seven filters, previewed live.
- **Your pace:** animated widgets change every 4, 8 or 20 seconds. Still changes every 15 minutes to once a day.
- **Separate widgets:** each one keeps its own photos and look.
- **Tap to control:** the left and right edges change the photo, and the middle opens the editor.

## Privacy

Morphy has no internet permission, so your photos stay on your phone. It has no ads, accounts or tracking.
Photo access is used only to show the photos and albums you choose.

## Install

Download the APK from [Releases](https://github.com/SanjaiPG/Morphy/releases) and open it on a phone with Android 8.0 or newer.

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
