#!/bin/bash
set -euo pipefail
PKG=za.co.tebza.toolbox
adb install runtime/baseline.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb install -r runtime/candidate.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
python3 ci/ui_permission.py | tee runtime/permission.txt
adb shell dumpsys jobscheduler > runtime/jobs-before.txt
grep -qE '624042.*za.co.tebza.toolbox/(\.UpdateWatch|za.co.tebza.toolbox.UpdateWatch)' runtime/jobs-before.txt
echo 'PASS exact signed upgrade and update notification job retained'
adb uninstall "$PKG"
adb install runtime/test-candidate.apk
adb install runtime/instrumentation.apk
for permission in CAMERA RECORD_AUDIO ACCESS_COARSE_LOCATION ACCESS_FINE_LOCATION ACTIVITY_RECOGNITION BODY_SENSORS POST_NOTIFICATIONS BLUETOOTH_CONNECT;do adb shell pm grant "$PKG" "android.permission.$permission";done
adb shell cmd location set-location-enabled true
adb emu geo fix 28.22 -25.74
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.LiveEntryInstrumentation | tee runtime/instrumentation.txt
grep -q 'PASS all live-tool entry' runtime/instrumentation.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/instrumentation.txt
! grep -q 'FAIL:' runtime/instrumentation.txt
