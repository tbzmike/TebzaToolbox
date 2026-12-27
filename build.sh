#!/bin/bash
set -eu
B=${BUILD_TOOLS:-../sdk/android-15}
J=${ANDROID_JAR:-../sdk/android-35/android.jar}
rm -rf out
mkdir -p out/classes
python3 generate.py
"$B/aapt2" compile --dir res -o out/resources.zip
"$B/aapt2" link -I "$J" --manifest AndroidManifest.xml -A assets -o out/base.apk out/resources.zip
java -jar "${ECJ:-../sdk/ecj.jar}" -proc:none -1.8 -bootclasspath "$J:$B/core-lambda-stubs.jar" -d out/classes Main.java Capture.java
"$B/d8" --min-api 26 --lib "$J" --output out $(find out/classes -name '*.class')
(cd out && zip -q base.apk classes.dex)
"$B/zipalign" -f 4 out/base.apk out/ready.apk
"$B/apksigner" sign --ks "${KEYSTORE:-../toolbox.p12}" --ks-pass env:STOREPASS --out out/TebzaToolbox.apk out/ready.apk
"$B/apksigner" verify --verbose out/TebzaToolbox.apk
