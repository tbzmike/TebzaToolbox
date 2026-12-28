#!/bin/bash
set -euo pipefail
PKG=za.co.tebza.toolbox
adb install runtime/baseline.apk
adb shell am start -W -n "$PKG/.Main"
sleep 2
adb install -r runtime/candidate.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$PKG/.Main"
sleep 3
adb shell dumpsys jobscheduler > runtime/jobs-before.txt
grep -qE '624042.*za.co.tebza.toolbox/(\.UpdateWatch|za.co.tebza.toolbox.UpdateWatch)' runtime/jobs-before.txt
echo 'PASS actual signed upgrade and default job scheduled'
# Verify actual persisted scheduler state after reboot without starting Toolbox again.
sleep 5
adb reboot
adb wait-for-device
for i in $(seq 1 100); do if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; then break; fi; sleep 2; done
[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]
sleep 4
adb shell dumpsys jobscheduler > runtime/jobs-after.txt
grep -qE '624042.*za.co.tebza.toolbox/(\.UpdateWatch|za.co.tebza.toolbox.UpdateWatch)' runtime/jobs-after.txt
echo 'PASS job retained after Android reboot'
adb uninstall "$PKG"
adb install runtime/test-candidate.apk
adb install runtime/instrumentation.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.UpdateWatchInstrumentation | tee runtime/instrumentation.txt
grep -q 'PASS: Android scheduler' runtime/instrumentation.txt
grep -q 'INSTRUMENTATION_CODE: -1' runtime/instrumentation.txt
! grep -q 'FAIL:' runtime/instrumentation.txt
