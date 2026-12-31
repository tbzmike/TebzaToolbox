#!/bin/bash
set -eu
mkdir -p runtime
adb shell input keyevent 82
adb install fixture/baseline-test.apk
adb install -r out/TebzaToolbox.apk
adb shell dumpsys package za.co.tebza.toolbox | grep -F "versionName=0.2.14"
echo "PASS same-certificate test upgrade from 0.2.13 baseline"
adb install fixture/smart-fixture.apk
set +e
python ci/smart_select_native.py > runtime/test.txt 2>&1
code=$?
cat runtime/test.txt
adb exec-out screencap -p > runtime/final.png
adb logcat -d -t 6000 > runtime/logcat.txt
adb shell dumpsys accessibility > runtime/accessibility.txt
if [ "$code" = 0 ]; then
 adb install fixture/instrumentation.apk
 for p in CAMERA POST_NOTIFICATIONS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm grant za.co.tebza.toolbox "android.permission.$p" || true; done
 adb shell svc wifi enable
 for test in Updater Camera Transfer Everyday Quality; do
  adb shell am force-stop za.co.tebza.toolbox
  adb shell am instrument -w -r za.co.tebza.toolbox.test/za.co.tebza.toolbox.${test}Instrumentation | tee runtime/"$test".txt
  if ! grep -q 'INSTRUMENTATION_CODE: -1' runtime/"$test".txt || grep -q 'FAIL:' runtime/"$test".txt; then code=1; fi
 done
fi
exit "$code"
