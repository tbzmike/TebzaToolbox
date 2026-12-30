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
echo "PASS exact original signed upgrade and periodic update retained"
adb uninstall "$PKG"
adb install runtime/test-candidate.apk
adb install runtime/instrumentation.apk
for p in CAMERA POST_NOTIFICATIONS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION;do adb shell pm grant "$PKG" "android.permission.$p";done
adb shell svc wifi enable
for test in Updater Camera Transfer Everyday Quality; do
 adb shell am force-stop "$PKG"
 adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.${test}Instrumentation | tee runtime/${test}.txt
 grep -q 'INSTRUMENTATION_CODE: -1' runtime/${test}.txt
 ! grep -q 'FAIL:' runtime/${test}.txt
done
grep -q 'PASS Android scheduled discovery' runtime/Updater.txt
grep -q 'PASS scanner + horizontal Android runtime' runtime/Camera.txt
grep -q 'PASS Android File Transfer' runtime/Transfer.txt
grep -q 'PASS Everyday Android WebView' runtime/Everyday.txt
grep -q 'PASS Toolbox Android PDF preview and Daily persistent workspaces' runtime/Quality.txt
