#!/bin/bash
set -euo pipefail
B="$BUILD_TOOLS"
J="$ANDROID_JAR"
mkdir -p fixture/classes fixture/fixture-assets fixture/fixture-files
if [ -f baseline21/out/ready.apk ]; then
 cp baseline21/out/ready.apk fixture/original-baseline.apk
 echo "7571606f6b8bf3bcdfeae9d7b981dfdef48dfd52479193202bb8dde040adfcd4 fixture/original-baseline.apk" | sha256sum -c
else
 curl -fL --retry 3 https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.21/TebzaToolbox-0.2.21.apk -o fixture/original-baseline.apk
 echo "3581c441b921088d81e679e083eb475cdd2653e10ca473c111bee86b1d8b158b fixture/original-baseline.apk" | sha256sum -c
fi
"$B/apksigner" sign --ks /tmp/test.p12 --ks-pass pass:android --out fixture/baseline-test.apk fixture/original-baseline.apk
head -c 262144 /dev/urandom > fixture/fixture-files/random.bin
for name in next wrong-package; do
 package=za.co.tebza.toolbox
 [ "$name" != wrong-package ] || package=za.co.tebza.fake
 printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s" android:versionCode="25" android:versionName="0.2.23"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:label="Verification fixture" android:hasCode="false"/></manifest>' "$package" > fixture/fixture-manifest.xml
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
