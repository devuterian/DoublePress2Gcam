#!/usr/bin/env bash
set -euo pipefail

SERIAL="${1:-}"
OUT="${2:-double-power-logcat.txt}"

ADB=(adb)
if [[ -n "$SERIAL" ]]; then
  ADB+=( -s "$SERIAL" )
fi

echo "Clearing logcat. Press Ctrl-C after reproducing the double power gesture."
"${ADB[@]}" logcat -c
echo "Now press the power button twice quickly."
"${ADB[@]}" logcat -v threadtime | grep -iE "OOS16CamRedirect|PhoneWindowManager|GestureLauncher|ActivityTaskManager|ActivityStarter|STILL_IMAGE_CAMERA|com.oplus.camera|com.ss.android.ugc.aweme|Keyguard" | tee "$OUT"
