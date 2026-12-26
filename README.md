# Lantern

**Install APKs on your Android phone with Wireless debugging and ADB.**

Lantern helps you install APK files without plugging into a computer. Pair once with Android’s Wireless debugging, choose an APK, and install it from your phone.

## Download

Get **Lantern 1.0.0** from the [GitHub release](https://github.com/Lasar105ch/Lantern/releases/tag/v1.0.0). Download the APK asset and install it on your Android phone.

## Features

- Guided Wireless debugging setup
- Pairing code entry from an Android notification
- Automatic discovery of ADB pairing and install ports
- APK selection through Android’s file picker
- ADB-based APK installation
- Material 3 expressive-inspired interface with the Lantern app icon

## Requirements

- Android 11 or newer for Wireless debugging
- Wi-Fi enabled while pairing and installing
- Android Studio to build from source

The app’s minimum install version is Android 8.0 (API 26), but Wireless debugging pairing is available on Android 11 and newer.

## Pair and install

1. Open Lantern and select **Pair your phone**.
2. Tap **Start pairing** and allow Lantern to send notifications.
3. In Developer options, turn on **Wireless debugging**.
4. Open **Wireless debugging** and tap **Pair device with pairing code**.
5. When the pairing service is found, enter Android’s six-digit code in Lantern’s notification.
6. Return to Lantern, choose an APK, and tap **Install APK**.

Lantern discovers the current ADB ports automatically. Android may show its own confirmation during installation.

## Enable Developer options

If Developer options are hidden, open **Settings → About phone** and tap **Build number** seven times. The location and labels can vary by device maker.

## Build from source

Open the project in Android Studio and sync Gradle, or build from a terminal:

**Windows**

```powershell
.\gradlew.bat :app:assembleDebug
```

**macOS / Linux**

```bash
./gradlew :app:assembleDebug
```

The debug APK is created at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

For the signed release build, configure a local `signing.properties` file (kept out of Git) and run:

```powershell
.\gradlew.bat :app:assembleRelease
```

The release APK is created at `app/build/outputs/apk/release/app-release.apk`.

## Troubleshooting

- **No pairing notification:** allow notifications for Lantern, keep Wi-Fi on, and open a fresh **Pair device with pairing code** dialog.
- **Pairing fails:** make sure the six-digit code is current. It expires when the Android pairing dialog closes.
- **Install connection not found:** keep Wireless debugging enabled and reopen Lantern so it can rediscover the ADB endpoint.
- **Quick reply is missing:** expand the Lantern notification. Some Android skins may require notification replies to be enabled in system settings.
- **Developer options are missing:** tap **Build number** seven times in the About phone settings.

## About

Created by **@Lazartech_** to make APK installation easier and support user choice on Android.

Learn more about the Keep Android Open campaign at [keepandroidopen.org](https://keepandroidopen.org/).

## Safety

Only install APKs from sources you trust. Wireless debugging gives Lantern an ADB connection to your device; turn it off in Android settings when you no longer need it.

