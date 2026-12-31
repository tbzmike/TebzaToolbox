"""User draws over live app first, then gives or denies Android capture permission."""
import subprocess,time,re,io,xml.etree.ElementTree as ET
from PIL import Image
from collections import Counter
def adb(*a):return subprocess.check_output(['adb',*a],stderr=subprocess.STDOUT,timeout=45)
def sh(*a):return adb('shell',*a).decode(errors='replace')
def ui():
 sh('uiautomator','dump','/sdcard/projection-ui.xml')
 return ET.fromstring(adb('exec-out','cat','/sdcard/projection-ui.xml'))
def find(word,timeout=25,exact=False):
 end=time.monotonic()+timeout
 while time.monotonic()<end:
  root=ui()
  for n in root.iter('node'):
   value=n.get('text','')+' '+n.get('content-desc','')
   if (n.get('text','').strip().lower()==word.lower() if exact else word.lower() in value.lower()):return n
  time.sleep(.4)
 raise AssertionError(word+' missing: '+ET.tostring(root,encoding='unicode')[:3000])
def tap(n):
 a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')));sh('input','tap',str((a+c)//2),str((b+d)//2))
def launch(secure=False):
 sh('settings','delete','secure','enabled_accessibility_services');sh('settings','put','secure','accessibility_enabled','0')
 sh('am','force-stop','za.co.tebza.smartfixture');sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','secure',str(secure).lower());time.sleep(1)
 sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
 time.sleep(4)
def choose():
 tap(find('Capture with Android screen sharing'));tap(find('Continue',exact=True));n=find('Live screen region selector')
 a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
 sh('input','swipe',str(a+int(.15*(c-a))),str(b+int(.51*(d-b))),str(a+int(.86*(c-a))),str(b+int(.88*(d-b))),'500')
 tap(find('Capture selected image'))
def consent(allow):
 end=time.monotonic()+20
 labels=('start now','start','share screen','share','start sharing','start recording') if allow else ('cancel','deny','don’t allow','do not allow')
 while time.monotonic()<end:
  root=ui()
  for n in root.iter('node'):
   if n.get('enabled','')=='true' and n.get('clickable','')=='true' and n.get('text','').strip().lower() in labels:tap(n);return
  time.sleep(.4)
 raise AssertionError('No Android projection consent action')
launch();toggle=find('Allow screenshots of Smart Select results only')
if toggle.get('checked')!='true':tap(toggle)
choose();consent(False);find('Screen sharing permission denied');tap(find('Close',exact=True))
assert 'packageName=za.co.tebza.toolbox' not in sh('dumpsys','media_projection')
print('SELECTION BEFORE CONSENT / DENIAL NO CAPTURE PASS',flush=True)
launch();choose();consent(True);time.sleep(7);n=find('Captured selected region only')
pic=Image.open(io.BytesIO(adb('exec-out','screencap','-p'))).convert('RGB')
a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
colors=Counter(pic.crop((a,b,c,d)).getdata())
assert sum(v for (r,g,b),v in colors.items() if abs(r-22)<=12 and abs(g-161)<=12 and abs(b-104)<=12)>500,'Original selected source green artwork absent'
assert 'packageName=za.co.tebza.toolbox' not in sh('dumpsys','media_projection')
tap(find('Close',exact=True));print('ACTUAL SELECTED SOURCE PIXELS / PROJECTION STOPPED BEFORE RESULT PASS',flush=True)
launch(True);choose();consent(True);time.sleep(7)
root=ui();texts=[n.get('text','') for n in root.iter('node')]
assert not any('Selected region' in t for t in texts),texts
assert any('protect' in t.lower() or 'blank' in t.lower() for t in texts),texts
assert 'packageName=za.co.tebza.toolbox' not in sh('dumpsys','media_projection')
tap(find('Close',exact=True));print('PROTECTED SOURCE NOT CAPTURED PASS',flush=True)
