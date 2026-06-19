# OOS16 GCam Redirect v2

Java-only LSPosed module for OxygenOS 16 / Android 16 that redirects the OnePlus double-power camera launch to a configured GCam variant.

This module does not unlock the device, bypass PIN/pattern/password, or grant system privileges to the target app. It only replaces the system camera launch Intent after OxygenOS has already decided to open the camera from a double power press.

## Tested Environment

- Device family: OnePlus devices running OxygenOS 16 / Android 16
- Android: `16`, SDK `36`
- Default camera: `com.oplus.camera`
- Secure default camera handler: `com.oplus.camera/.Camera`
- GCam variant package: `com.ss.android.ugc.aweme`
- Secure Activity: `com.android.camera.SecureCameraActivity`
- Normal Activity: `com.android.camera.CameraImageActivity`

Do not scope the GCam package in LSPosed by default. On tested OxygenOS 16 builds, scoping `com.ss.android.ugc.aweme` can prevent the app from opening.

## Hook Strategy

1. SystemUI sets a short-lived camera launch marker from `onCameraLaunchDetected` and related methods.
2. `ActivityStarter.execute()` is the primary redirect point in `system_server`.
3. `ActivityStartController` and `ActivityTaskManagerService` are secondary Intent replacement hooks.
4. `ContextImpl.startActivity*` is a guarded fallback only.
5. Raw `KEYCODE_POWER` handling is intentionally excluded.
6. While locked, recent secure GCam sessions allow known GCam camera Activity restarts to keep showing above keyguard.

Redirect happens only when all of these are true:

- action is exactly `android.media.action.STILL_IMAGE_CAMERA_SECURE` or `android.media.action.STILL_IMAGE_CAMERA`
- package/component is exactly `com.oplus.camera`
- launch source is `com.android.systemui` or inside the recent double-power camera marker window
- target GCam package is installed

On failure, the original `com.oplus.camera` launch is preserved.

## Locked GCam Self-Heal

Some AGC builds restart or switch to a normal camera Activity when changing lenses. During a recent lockscreen redirect session, this module watches `com.ss.android.ugc.aweme` Activity starts from `system_server` and rewrites non-secure target launches back to:

```text
com.google.android.apps.camera.legacy.app.activity.main.CameraActivity
```

The module no longer rewrites that restart back to `SecureCameraActivity`, because AGC can exit when its lens-switch restart is forced back into the secure alias. Instead, it lets the original GCam camera Activity launch proceed and forces `ActivityRecord.canShowWhenLocked()` / `containsShowWhenLockedWindow()` to true only for known GCam camera Activity classes during the recent secure-session window.

This still does not hook the GCam process or scope the GCam package in LSPosed.

## Build

```bash
./gradlew :app:assembleDebug
bash scripts/verify-dex.sh app/build/outputs/apk/debug/app-debug.apk
```

## Install And Activate

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. Enable the module in LSPosed.
2. Scope only:
   - `system`
   - `android` if shown in LSPosed
   - `com.android.systemui`
3. Do not scope `com.ss.android.ugc.aweme`.
4. Reboot.

## Diagnostics

```bash
bash scripts/diagnose.sh <ADB_SERIAL> com.ss.android.ugc.aweme
bash scripts/logcat-double-power.sh <ADB_SERIAL> double-power-logcat.txt
```

Manual checks:

```bash
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell getprop ro.build.display.id
adb shell settings list secure | grep -iE "camera|power|double"
adb shell settings list system | grep -iE "camera|power|double"
adb shell dumpsys window policy
adb shell dumpsys input
adb shell dumpsys activity activities
adb shell cmd package query-activities --brief -a android.media.action.STILL_IMAGE_CAMERA_SECURE
adb shell cmd package resolve-activity --brief -a android.media.action.STILL_IMAGE_CAMERA_SECURE -p com.ss.android.ugc.aweme
adb logcat -c
adb logcat -v threadtime | grep -iE "OOS16CamRedirect|PhoneWindowManager|GestureLauncher|ActivityTaskManager|ActivityStarter|STILL_IMAGE_CAMERA|com.oplus.camera|com.ss.android.ugc.aweme|Keyguard"
```

## Success Criteria

- `OOS16CamRedirect: bootstrap loaded` appears for `system`/`android` and `com.android.systemui`
- single power press does not launch GCam
- double power press replaces `com.oplus.camera` with `com.ss.android.ugc.aweme/com.android.camera.SecureCameraActivity`
- lens switching on the lockscreen logs `observed target camera launch` and `force canShowWhenLocked` without returning to keyguard
- lockscreen shows secure camera UI without unlocking the device
- failure keeps the original OnePlus camera launch

## Safe Mode

Disable redirect logic without uninstalling:

```bash
adb shell su -c 'touch /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

Re-enable:

```bash
adb shell su -c 'rm /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

## Test Matrix

- screen on + unlocked
- screen on + locked
- screen off + locked
- single power press
- long press power menu
- emergency SOS gesture if enabled on the device
