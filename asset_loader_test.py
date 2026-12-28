from pathlib import Path
import re, zipfile
base=Path("assets")
html=(base/"index.html").read_text()
for asset in base.rglob('*'):
 if asset.is_file(): assert re.fullmatch(r'(vendor/)?[A-Za-z0-9.-]+',str(asset.relative_to(base))),str(asset)
refs=re.findall(r'(?:src|href)="([^"]+)"',html)
for r in refs:
 assert re.fullmatch(r'(vendor/)?[A-Za-z0-9.-]+',r),r
 assert (base/r).is_file(),r
assert "document-geometry.js" in refs and refs.index("document-geometry.js") < refs.index("document.js")
if Path("out/TebzaToolbox.apk").exists():
 with zipfile.ZipFile("out/TebzaToolbox.apk") as apk:
  for r in refs:assert apk.read("assets/"+r)==(base/r).read_bytes(),r
print("PASS production Android asset whitelist and packaged script order")
