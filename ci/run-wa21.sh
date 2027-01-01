#!/bin/bash
set -euo pipefail
mkdir -p runtime
adb shell input keyevent 82
if [ "$1" = smart ]; then
  adb install fixture/baseline-test.apk
  adb install -r out/TebzaToolbox.apk
  adb install fixture/smart-fixture.apk
  python ci/no_native_live.py | tee runtime/canvas-chrome.txt
  grep -q 'PASS' runtime/canvas-chrome.txt
  python ci/glyph_native.py | tee runtime/glyph.txt
  bash ci/run-smart-select.sh
  exit
fi
adb install out/TebzaToolbox.apk
adb install fixture/wa-probe.apk
WA_PHASE="$1" python ci/whatsapp_cleaner_native.py | tee runtime/wa-test.txt
if [ "$1" = auto ]; then
  adb shell am force-stop za.co.tebza.toolbox
  adb shell am instrument -w -r -e capture true za.co.tebza.toolbox.wacleanertest/za.co.tebza.toolbox.WaCleanerInstrumentation | tee runtime/wa-capture.txt
  grep -q 'PASS actual synthetic' runtime/wa-capture.txt
  adb pull /sdcard/Android/data/za.co.tebza.toolbox/files/wa-dashboard.png runtime/wa-dashboard.png
  adb pull /sdcard/Android/data/za.co.tebza.toolbox/files/wa-gallery.png runtime/wa-gallery.png
fi
