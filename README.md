# CarsonFlash

A premium Android flashlight app built with Kotlin and Jetpack Compose.

## Features

- Rear camera LED flashlight control.
- Hardware brightness adjustment on supported Android 13+ devices.
- Screen-light mode with cool, warm, ice, and soft color tones.
- Premium dark interface designed for phones.

## Requirements

- Android Studio with Android SDK 36.
- JDK 17.
- Android 8.0 (API 26) or newer.

## Build

1. Open this repository in Android Studio.
2. Allow Gradle to sync and install any requested Android SDK components.
3. Run the `app` configuration on a physical Android device.

A physical device with a camera flash is required for LED flashlight testing. Screen-light mode works without a camera flash.

## Permissions

CarsonFlash requests the Android `CAMERA` permission because Android requires it for camera torch control. The app does not capture photos or record video.

## License

This project is distributed under the **Carson Public License (CPL) 3.0, Draft Version 0.3**. See [LICENSE](LICENSE) for the complete terms.

Copyright (c) 2026 Carson Poole.
