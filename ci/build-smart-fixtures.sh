#!/bin/bash
set -euo pipefail
B="$BUILD_TOOLS"
J="$ANDROID_JAR"
mkdir -p fixture/classes fixture/fixture-assets fixture/fixture-files
curl -fL --retry 2 --max-time 90 https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.13/TebzaToolbox-0.2.13.apk -o fixture/original-baseline.apk
echo "7861ba72222f1bc3c20e7f2c3208190fda97a8b94d88c76581e79e8904fb3bf8 fixture/original-baseline.apk" | sha256sum -c
"$B/apksigner" sign --ks /tmp/test.p12 --ks-pass pass:android --out fixture/baseline-test.apk fixture/original-baseline.apk
head -c 262144 /dev/urandom > fixture/fixture-files/random.bin
for name in next wrong-package; do
 package=za.co.tebza.toolbox
 [ "$name" != wrong-package ] || package=za.co.tebza.fake
 printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s" android:versionCode="17" android:versionName="0.2.15"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:label="Verification fixture" android:hasCode="false"/></manifest>' "$package" > fixture/fixture-manifest.xml
 "$B/aapt2" link -I "$J" --manifest fixture/fixture-manifest.xml -A fixture/fixture-files -o fixture/fixture-unsigned.apk
 "$B/zipalign" -f 4 fixture/fixture-unsigned.apk fixture/fixture-aligned.apk
 "$B/apksigner" sign --ks /tmp/test.p12 --ks-pass pass:android --out fixture/fixture-assets/"$name".apk fixture/fixture-aligned.apk
done
keytool -genkeypair -alias wrong -keystore /tmp/wrong.p12 -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 5 -dname CN=Wrong -storetype PKCS12
"$B/apksigner" sign --ks /tmp/wrong.p12 --ks-pass pass:android --out fixture/fixture-assets/wrong.apk fixture/fixture-assets/next.apk
mkdir -p fixture/instrument-classes
javac -source 8 -target 8 -classpath "$J" -d fixture/instrument-classes ci/*Instrumentation.java
mkdir -p fixture/instrument-dex
"$B/d8" --min-api 26 --lib "$J" --output fixture/instrument-dex $(find fixture/instrument-classes -name '*.class')
"$B/aapt2" link -I "$J" --manifest ci/instrumentation-manifest.xml -A fixture/fixture-assets -o fixture/instrumentation-unsigned.apk
(cd fixture/instrument-dex && zip -q ../instrumentation-unsigned.apk classes.dex)
"$B/zipalign" -f 4 fixture/instrumentation-unsigned.apk fixture/instrumentation-aligned.apk
"$B/apksigner" sign --ks /tmp/test.p12 --ks-pass pass:android --out fixture/instrumentation.apk fixture/instrumentation-aligned.apk
