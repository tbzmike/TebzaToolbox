#!/bin/bash
set -euo pipefail
B="$ANDROID_HOME/build-tools/36.0.0"
J="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p runtime/classes
curl --fail --location --retry 2 --max-time 90 https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.11/TebzaToolbox-0.2.11.apk -o runtime/baseline.apk
python3 - <<'PY'
import base64,zlib,json,hashlib
from pathlib import Path
old=Path('runtime/baseline.apk').read_bytes();assert hashlib.sha256(old).hexdigest()=='2806bd8594055c2e304c7b5f7de748a78307dee067f2aa5c4e24037bf923d761'
ops=json.loads(zlib.decompress(base64.b64decode(Path('ci/candidate.delta.b64').read_text())))
new=b''.join(old[x[1]:x[1]+x[2]] if x[0]=='c' else base64.b64decode(x[1]) for x in ops)
assert hashlib.sha256(new).hexdigest()=='4bc90e0c41a50611f526edee129bfe5ca2f880e0ab72696b7d7ca8d3e87edd43'
Path('runtime/candidate.apk').write_bytes(new);print('PASS exact original-signed candidate bytes')
PY
"$B/apksigner" verify --print-certs runtime/candidate.apk | tee runtime/cert.txt
grep -q '6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57' runtime/cert.txt
"$B/zipalign" -c 4 runtime/candidate.apk
keytool -genkeypair -alias ci -keystore runtime/test.p12 -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 1 -dname CN=CI -storetype PKCS12
"$B/apksigner" sign --ks runtime/test.p12 --ks-pass pass:android --out runtime/test-candidate.apk runtime/candidate.apk
python3 - <<'PY'
from zipfile import ZipFile
import pathlib
with ZipFile('runtime/candidate.apk') as a,ZipFile('runtime/test-candidate.apk') as b:
 aentries={n for n in a.namelist() if not n.startswith('META-INF/')};bentries={n for n in b.namelist() if not n.startswith('META-INF/')};assert aentries==bentries
 assert all(a.read(n)==b.read(n) for n in aentries);print('PASS all APK code/manifest/resource bytes unchanged by isolated re-signing');assert all(a.read(str(f))==f.read_bytes() for f in pathlib.Path('assets').rglob('*') if f.is_file());print('PASS every exact signed APK asset matches verified source')
PY
javac -source 8 -target 8 -classpath "$J" -d runtime/classes ci/*Instrumentation.java
"$B/d8" --min-api 26 --lib "$J" --output runtime $(find runtime/classes -name '*.class')
"$B/aapt2" link -I "$J" --manifest ci/instrumentation-manifest.xml -o runtime/instrumentation-unsigned.apk
(cd runtime && zip -q instrumentation-unsigned.apk classes.dex)
"$B/zipalign" -f 4 runtime/instrumentation-unsigned.apk runtime/instrumentation-aligned.apk
"$B/apksigner" sign --ks runtime/test.p12 --ks-pass pass:android --out runtime/instrumentation.apk runtime/instrumentation-aligned.apk
mkdir -p out && cp runtime/candidate.apk out/TebzaToolbox.apk
BUILD_TOOLS="$B" python verify_shortcuts.py
python asset_loader_test.py
