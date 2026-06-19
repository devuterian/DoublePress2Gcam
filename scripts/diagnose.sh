#!/usr/bin/env bash
set -euo pipefail

SERIAL="${1:-}"
TARGET_PACKAGE="${2:-com.ss.android.ugc.aweme}"

ADB=(adb)
if [[ -n "$SERIAL" ]]; then
  ADB+=( -s "$SERIAL" )
fi

section() {
  printf '\n== %s ==\n' "$1"
}

section "devices"
adb devices -l

section "build props"
for prop in \
  ro.build.version.release \
  ro.build.version.sdk \
  ro.build.display.id \
  ro.product.manufacturer \
  ro.product.model \
  ro.rom.version; do
  printf '%s=' "$prop"
  "${ADB[@]}" shell getprop "$prop"
done

section "oplus/oneplus props"
"${ADB[@]}" shell getprop | grep -iE "oplus|oneplus|oxygen|color" || true

section "double power camera settings"
"${ADB[@]}" shell settings get secure double_tap_power_button_gesture_enabled || true
"${ADB[@]}" shell settings get system double_tap_power_button_gesture_enabled || true
"${ADB[@]}" shell settings get secure camera_double_tap_power_gesture_disabled || true
"${ADB[@]}" shell settings get system double_tab_launch_component || true
"${ADB[@]}" shell settings list secure | grep -iE "camera|power|double" || true
"${ADB[@]}" shell settings list system | grep -iE "camera|power|double" || true
"${ADB[@]}" shell settings list global | grep -iE "camera|power|double" || true

section "gesture/window/input services"
"${ADB[@]}" shell dumpsys activity service GestureLauncherService || true
"${ADB[@]}" shell dumpsys window policy | grep -iE "GestureLauncher|PhoneWindowManager|power|camera|keyguard|double|oplus|oneplus|Strategy" || true
"${ADB[@]}" shell dumpsys input | grep -iE "power|camera|gesture|double|key" || true

section "focused/resumed"
"${ADB[@]}" shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" || true
"${ADB[@]}" shell dumpsys activity activities | grep -E "mResumedActivity|ResumedActivity|topResumedActivity" || true

section "camera handlers"
"${ADB[@]}" shell cmd package query-activities --brief -a android.media.action.STILL_IMAGE_CAMERA_SECURE || true
"${ADB[@]}" shell cmd package query-activities --brief -a android.media.action.STILL_IMAGE_CAMERA || true

section "target package $TARGET_PACKAGE"
"${ADB[@]}" shell cmd package resolve-activity --brief "$TARGET_PACKAGE" || true
"${ADB[@]}" shell cmd package resolve-activity --brief -a android.media.action.STILL_IMAGE_CAMERA_SECURE -p "$TARGET_PACKAGE" || true
"${ADB[@]}" shell cmd package resolve-activity --brief -a android.media.action.STILL_IMAGE_CAMERA -p "$TARGET_PACKAGE" || true
"${ADB[@]}" shell dumpsys package "$TARGET_PACKAGE" | grep -iE "Package \\[|versionName|versionCode|Activity Resolver Table|android.intent.action.MAIN|android.media.action.STILL_IMAGE_CAMERA|android.media.action.STILL_IMAGE_CAMERA_SECURE|com.android.camera|showWhenLocked|turnScreenOn" || true

section "default oplus camera"
"${ADB[@]}" shell cmd package resolve-activity --brief com.oplus.camera || true
"${ADB[@]}" shell dumpsys package com.oplus.camera | grep -iE "Package \\[|versionName|versionCode|android.media.action.STILL_IMAGE_CAMERA|android.media.action.STILL_IMAGE_CAMERA_SECURE|com.oplus.camera/.Camera|CameraImageActivity" || true
