#!/bin/bash
set -euo pipefail
PKG=za.co.tebza.toolbox
adb install runtime/baseline.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb install -r runtime/candidate.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
python3 ci/ui_permission.py | tee runtime/ui.txt
adb shell dumpsys jobscheduler > runtime/jobs-before.txt
grep -qE '624042.*za.co.tebza.toolbox/(\.UpdateWatch|za.co.tebza.toolbox.UpdateWatch)' runtime/jobs-before.txt
echo "PASS exact signed upgrade and scheduled update job retained"
adb uninstall "$PKG"
adb install runtime/test-candidate.apk
adb install runtime/instrumentation.apk
for p in CAMERA POST_NOTIFICATIONS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION;do adb shell pm grant "$PKG" "android.permission.$p";done
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.CameraInstrumentation | tee runtime/instrumentation.txt
grep -q 'PASS scanner + horizontal Android runtime' runtime/instrumentation.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/instrumentation.txt
! grep -q 'FAIL:' runtime/instrumentation.txt

adb shell am force-stop "$PKG"
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.TransferInstrumentation | tee runtime/transfer.txt
grep -q 'PASS Android File Transfer' runtime/transfer.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/transfer.txt
! grep -q 'FAIL:' runtime/transfer.txt

adb shell am force-stop "$PKG"
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.EverydayInstrumentation | tee runtime/everyday.txt
grep -q 'PASS Everyday Android WebView' runtime/everyday.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/everyday.txt
! grep -q 'FAIL:' runtime/everyday.txt
