# SwipeGallery

Android gallery cleaner built with Kotlin and Jetpack Compose. Review photos and videos one by one: swipe left to queue for deletion, swipe right to keep.

## Features

- **Photos & videos**: supports both images and muted auto-playing videos (with unmute toggle and fullscreen playback).
- **Tinder-style swipe deck**: 1:1 drag with pivot rotation, velocity flicks, preloaded thumbnails, and one-handed action buttons.
- **Undo history**: revert up to 100 recent swipes, even across album filters.
- **Album filter**: focus on a specific folder (Camera, WhatsApp, Screenshots, etc.) or review all photos.
- **Open in Gallery**: jump directly to the system gallery app for the current photo from the three-dots menu (or fullscreen view).
- **Exact resume**: saves reviewed photos, pending trash queue, selected album, undo history, and current position locally so closing the app never loses your spot.
- **Batch Android Trash**: moves queued photos to the Android Trash in a single system prompt via `MediaStore.createTrashRequest` (recoverable for 30 days).
- **In-app updater**: checks GitHub Releases on launch (and on demand) and downloads + installs newer APKs directly.

## Requirements

- Android 11 (API 30) or newer

## Download

Grab the latest APK from [GitHub Releases](https://github.com/Il-Mazu/SwipeGallery/releases/latest) and install it on your device.

> Note: in-app updates require the new APK to be signed with the same certificate as the installed one.

## Build from source

```bash
./gradlew testDebugUnitTest assembleDebug
```

Install on a connected device via ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## License

[MIT](LICENSE)
