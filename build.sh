#!/bin/bash
set -eu
B=${BUILD_TOOLS:-../sdk/android-15}
J=${ANDROID_JAR:-../sdk/android-35/android.jar}
rm -rf out
mkdir -p out/classes out/gen
python3 generate.py
"$B/aapt2" compile --dir res -o out/resources.zip
"$B/aapt2" link -I "$J" --manifest AndroidManifest.xml -A assets --java out/gen -o out/base.apk out/resources.zip
JAVA_SOURCES=(WaMediaPolicy.java WaMediaStore.java WaMediaPreview.java WhatsAppCleanerActivity.java LiveTextIndex.java LiveOcrSelection.java SmartSelectShape.java LiveSelectOverlay.java SmartSelectActivity.java SmartSelectService.java SmartSelectProjection.java SmartSelectProvider.java SmartSelectGeometry.java Main.java PdfPreview.java TransferController.java LocalTransfer.java Capture.java ReleasePolicy.java ReleaseMetadata.java UpdateWatch.java UpdatesActivity.java UpdateDownload.java UpdateTransfer.java UpdateAction.java UpdateApkProvider.java out/gen/za/co/tebza/toolbox/R.java)
if [ -f "${ECJ:-../sdk/ecj.jar}" ]; then
 java -jar "${ECJ:-../sdk/ecj.jar}" -proc:none -1.8 -bootclasspath "$J:$B/core-lambda-stubs.jar" -d out/classes "${JAVA_SOURCES[@]}"
else
 java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -classpath "$J" -d out/classes "${JAVA_SOURCES[@]}"
fi
"$B/d8" --min-api 26 --lib "$J" --output out $(find out/classes -name '*.class')
(cd out && zip -q base.apk classes.dex)
"$B/zipalign" -f 4 out/base.apk out/ready.apk
"$B/apksigner" sign --ks "${KEYSTORE:-../toolbox.p12}" --ks-pass env:STOREPASS --out out/TebzaToolbox.apk out/ready.apk
"$B/apksigner" verify --verbose out/TebzaToolbox.apk
