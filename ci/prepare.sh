#!/bin/bash
set -euo pipefail
B="$ANDROID_HOME/build-tools/36.0.0"
J="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p runtime/classes
curl --fail --location --retry 2 --max-time 90 https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.3/TebzaToolbox-0.2.3.apk -o runtime/baseline.apk
python3 - <<'PY'
import base64,zlib,json,hashlib
from pathlib import Path
old=Path('runtime/baseline.apk').read_bytes();assert hashlib.sha256(old).hexdigest()=='3ca703325a9ae6ff7aade5647af4596151cfce69e4f499886b718f3722143dc6'
ops=json.loads(zlib.decompress(base64.b64decode(Path('ci/candidate.delta.b64').read_text())))
new=b''.join(old[x[1]:x[1]+x[2]] if x[0]=='c' else base64.b64decode(x[1]) for x in ops)
assert hashlib.sha256(new).hexdigest()=='b285b9f88593b8c5e16b8f25023faedd140a28571630c139acb89597a116ff2f'
Path('runtime/candidate.apk').write_bytes(new);print('PASS exact original-signed candidate bytes')
PY
"$B/apksigner" verify --print-certs runtime/candidate.apk | tee runtime/cert.txt
 grep -q '6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57' runtime/cert.txt
"$B/zipalign" -c 4 runtime/candidate.apk
# The test-only copy is re-signed with a disposable key so instrumentation can reach the package.
keytool -genkeypair -alias ci -keystore runtime/test.p12 -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 1 -dname CN=CI -storetype PKCS12
"$B/apksigner" sign --ks runtime/test.p12 --ks-pass pass:android --out runtime/test-candidate.apk runtime/candidate.apk
python3 - <<'PY'
from zipfile import ZipFile
with ZipFile('runtime/candidate.apk') as a,ZipFile('runtime/test-candidate.apk') as b:
 aentries={n for n in a.namelist() if not n.startswith('META-INF/')};bentries={n for n in b.namelist() if not n.startswith('META-INF/')};assert aentries==bentries
 assert all(a.read(n)==b.read(n) for n in aentries);print('PASS all actual APK code/manifest/resource bytes unchanged by disposable re-signing')
PY
javac -source 8 -target 8 -classpath "$J" -d runtime/classes ci/UpdateWatchInstrumentation.java
"$B/d8" --min-api 26 --lib "$J" --output runtime $(find runtime/classes -name '*.class')
"$B/aapt2" link -I "$J" --manifest ci/instrumentation-manifest.xml -o runtime/instrumentation-unsigned.apk
(cd runtime && zip -q instrumentation-unsigned.apk classes.dex)
"$B/zipalign" -f 4 runtime/instrumentation-unsigned.apk runtime/instrumentation-aligned.apk
"$B/apksigner" sign --ks runtime/test.p12 --ks-pass pass:android --out runtime/instrumentation.apk runtime/instrumentation-aligned.apk
