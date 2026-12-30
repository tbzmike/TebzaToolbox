#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import base64,json,zlib
m=json.loads(zlib.decompress(base64.b64decode(Path('verification/source-patch.b64').read_text())))
for name,encoded in m.items():
 p=Path(name)
 assert not p.is_absolute() and '..' not in p.parts and p.parts[0] not in ('.git','verification','.github')
 p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(base64.b64decode(encoded))
print("Applied exact",len(m),"source files")
PY
