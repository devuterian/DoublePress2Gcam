<div align="center">

# 📷 GCam Power Tap

### An LSPosed module that opens GCam instead of the OnePlus camera on double power press

[한국어](README.md) | **English** | [日本語](README.ja.md)

</div>

GCam Power Tap is an Xposed / LSPosed module for OnePlus / OxygenOS devices. When the power button is pressed twice, it redirects the `com.oplus.camera` launch to an installed GCam app.

The hook is scoped to `system`, `android`, and `com.android.systemui`. GCam itself should usually stay out of the LSPosed scope. Adding it can make camera startup less reliable.

## Features

- Redirects the double-power camera shortcut from the OnePlus camera to GCam.
- Uses the secure camera Activity first when the device is locked.
- Uses the normal camera Activity first when the device is unlocked.
- Lets you scan installed GCam candidates and choose one from the app UI.
- Falls back to auto-detection if the saved app is missing or unavailable.
- Caches locked/unlocked GCam resolution results for 10 minutes.
- Adjusts `showWhenLocked` checks to reduce cases where GCam cannot stay visible on the lock screen.
- Leaves the original behavior alone when the emergency disable file exists.

## Compatibility

- Rooted Android device
- LSPosed or a compatible Xposed environment
- Android 10 or newer: `minSdk = 29`
- Built around OxygenOS 16 / Android 16 on a OnePlus device

The stock camera target is `com.oplus.camera`. This README does not claim support for other vendors' stock camera apps. The code is written around the OnePlus path.

## GCam Choice

Open the app to see installed GCam candidates.

1. Open the `GCam Power Tap` app.
2. Pick the GCam app you want to use.
3. Tap `Save choice`.
4. Tap `Use auto-detect` if you want to clear the saved choice.

Auto-detection checks known GCam package names first, then looks through installed camera intent handlers whose package name or app label looks like a GCam variant.

## LSPosed Scope

Recommended scope:

- `system`
- `android`
- `com.android.systemui`

Do not add GCam packages by default. This module does not hook GCam. It changes the system camera launch Intent so it points to GCam.

## Install

1. Install the release APK.
2. Enable `GCam Power Tap` in LSPosed.
3. Set the scope to the entries above.
4. Reboot the device.
5. Open the app and choose the GCam you want.
6. Press the power button twice quickly to test it.

With ADB:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Build

You need Android Gradle Plugin, JDK 17, and Android SDK. This project is a Java-based Android app.

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

The release APK is written here:

```text
app/build/outputs/apk/release/app-release.apk
```

To verify that the APK has a single dex file:

```sh
bash scripts/verify-dex.sh app/build/outputs/apk/release/app-release.apk
```

## Diagnostics

To inspect device state and camera handlers:

```sh
bash scripts/diagnose.sh
```

Pass an ADB serial as the first argument when needed:

```sh
bash scripts/diagnose.sh <ADB_SERIAL>
```

To capture double-power logs:

```sh
bash scripts/logcat-double-power.sh <ADB_SERIAL> double-power-logcat.txt
```

## Emergency Stop

If something behaves badly, create this file and reboot. The hook will stop changing the original behavior.

```sh
adb shell su -c 'touch /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

Remove the file and reboot to enable the module again.

```sh
adb shell su -c 'rm /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

## Package

- Application ID: `org.oos16camredirect.module`
- Namespace: `org.oos16camredirect`
- App name: `GCam Power Tap`
- Xposed entry point: `org.oos16camredirect.BootstrapHook`
- Minimum Xposed version: `93`
- Version name: `0.2.0`
- Version code: `2`

## Notes

**This module hooks system processes and SystemUI.** Behavior can vary by device, ROM, and LSPosed setup. Know the emergency stop path before installing it.

This module is not meant to change single power press, long press, or emergency SOS behavior. It only redirects the stock camera launch Intent when that launch is recognized.

## License

I could not find a `LICENSE` file in this repository. The license still needs to be confirmed.
