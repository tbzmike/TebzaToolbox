#!/bin/bash
set -euo pipefail
PKG=za.co.tebza.toolbox
adb install runtime/baseline.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb install -r runtime/candidate.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell wm size 720x1280; adb shell wm density 360
adb shell am start -W -n "$PKG/.Main" -a android.intent.action.VIEW -d tebzatools://open/calculator >/dev/null
sleep 1
adb shell dumpsys jobscheduler > runtime/jobs-before.txt
grep -qE '624042.*za.co.tebza.toolbox/(\.UpdateWatch|za.co.tebza.toolbox.UpdateWatch)' runtime/jobs-before.txt
echo "PASS exact signed upgrade and scheduled update job retained"
adb uninstall "$PKG"
adb install runtime/test-candidate.apk
adb install runtime/instrumentation.apk
for p in CAMERA POST_NOTIFICATIONS;do adb shell pm grant "$PKG" "android.permission.$p";done
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.CameraInstrumentation | tee runtime/instrumentation.txt
grep -q 'PASS scanner + horizontal Android runtime' runtime/instrumentation.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/instrumentation.txt
! grep -q 'FAIL:' runtime/instrumentation.txt
