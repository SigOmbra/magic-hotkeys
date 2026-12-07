# Magic Hotkeys

Magic Hotkeys helps artists use their tablets more effectively by turning a compatible Android phone into a customizable Bluetooth keyboard pad. It is not limited to drawing software: use it with video editors and any other app that accepts keyboard shortcuts.

## Screenshots

### Control pad and Quick Setup

<img src="screenshots/control-pad-quick-setup.jpg" alt="Magic Hotkeys control pad with Quick Setup appearance controls" width="900">

### Control pad settings

<img src="screenshots/control-pad-settings.jpg" alt="Magic Hotkeys control pad and layout settings" width="900">

### Full-screen control pad

<img src="screenshots/fullscreen-control-pad.jpg" alt="Magic Hotkeys control pad in full-screen mode" width="900">

## Version 1.0.0

The ready-to-install Android APK is in [`release/Magic-Hotkeys-1.0.0.apk`](release/Magic-Hotkeys-1.0.0.apk). This is a debug APK for direct installation, not a Play Store release.

### Install and pair

1. Download the APK to an Android phone and install it. If prompted, allow your browser or file manager to install apps from this source.
2. Open Magic Hotkeys, enable Bluetooth, and tap **Connect tablet**. Allow the Nearby devices permission.
3. On the tablet, open Bluetooth settings and pair with **Magic Hotkeys**.
4. Return to the app. When it shows **Connected**, tap a shortcut button to send it.

The phone must support Android's Bluetooth HID Device profile. The app requests Android 9 or newer. Some phones do not support acting as a Bluetooth keyboard, even if they have Bluetooth.

## Features

- Create named shortcut buttons with modifier keys, or ordered key sequences.
- Use shortcuts in drawing, video editing, and other keyboard-driven apps.
- Arrange and resize buttons on a 12-column layout.
- Change accent, background, and text colors, font, button size, and orientation in Quick Setup.
- Use full-screen mode for a larger control pad. Editing is disabled while full-screen mode is active.
- Save settings on the phone and import or export JSON backups.
- Use the screen around the camera cutout in immersive mode on Android.

## Run the browser preview

Install dependencies, then start the Quasar preview:

```bash
npm install
npm run dev
```

The browser preview supports the interface and profile editing. Bluetooth keyboard output requires the Android app.

## Build the Android APK

Requirements: Node.js 22.12 or newer, Java, and the Android SDK configured for Gradle.

```bash
npm run android:apk
```

The debug APK is written to:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

## iOS

The current Bluetooth keyboard feature is Android-only. Apple does not allow iOS apps to publish the Bluetooth HID-over-GATT keyboard service needed to act as a Bluetooth keyboard for another device. An iOS edition would need a different connection method or external hardware.

