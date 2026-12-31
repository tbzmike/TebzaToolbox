"""Explicit Android consent fallback on a synthetic app, no A11y grant."""
import io,re,subprocess,time,xml.etree.ElementTree as ET
from PIL import Image
from collections import Counter

def adb(*a,check=True):return subprocess.run(['adb',*a],check=check,timeout=45,stdout=subprocess.PIPE,stderr=subprocess.STDOUT).stdout
def sh(*a):return adb('shell',*a).decode(errors='replace')
def ui():
 sh('uiautomator','dump','/sdcard/smart-select-projection.xml')
 return ET.fromstring(adb('exec-out','cat','/sdcard/smart-select-projection.xml'))
def find(label,timeout=20,exact=False):
 deadline=time.monotonic()+timeout
 while time.monotonic()<deadline:
  root=ui()
  for n in root.iter('node'):
   text=n.get('text','')+' '+n.get('content-desc','')
   if label.lower() in text.lower() and (not exact or n.get('text','').strip().lower()==label.lower()):return n
  time.sleep(.3)
 raise AssertionError('Missing '+label+': '+ET.tostring(root,encoding='unicode')[:4000])
def tap(n):
 x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
 sh('input','tap',str((x1+x2)//2),str((y1+y2)//2))
def open_prompt():
 tap(find('Capture with Android screen sharing'));tap(find('Continue',exact=True))
def launch():
 sh('am','force-stop','za.co.tebza.smartfixture')
 sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source')
 find('TEBZA TEST')
 sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
 time.sleep(3)
sh('settings','delete','secure','enabled_accessibility_services')
sh('settings','put','secure','accessibility_enabled','0')
launch();find('Accessibility settings');open_prompt()
tap(find('Cancel',exact=True))
find('Screen sharing permission denied')
assert '0'==sh('settings','get','secure','accessibility_enabled').strip()
print('Explicit OS screen capture denial respected',flush=True)
open_prompt()
deadline=time.monotonic()+20
while time.monotonic()<deadline:
 root=ui()
 nodes=[n for n in root.iter('node') if n.get('enabled','')=='true' and n.get('clickable','')=='true']
 matches=[n for n in nodes if n.get('text','').strip().lower() in ('start now','start','share screen','share','start sharing','start recording')]
 if matches:
  tap(matches[0]);break
 time.sleep(.4)
else:raise AssertionError('No explicit Android screen consent button: '+ET.tostring(root,encoding='unicode')[:5000])
time.sleep(8)
find('Screen region selector',20)
find('Read text')
toggle=find('Allow screenshots of Smart Select results only')
assert toggle.get('checked')=='false'
tap(toggle)
assert find('Allow screenshots of Smart Select results only').get('checked')=='true'
screenshot=Image.open(io.BytesIO(adb('exec-out','screencap','-p'))).convert('RGB')
colors=Counter(screenshot.getdata())
assert sum(v for (r,g,b),v in colors.items() if r>175 and g<60 and 25<b<110)>1000
assert sum(v for (r,g,b),v in colors.items() if r<60 and g>105 and 50<b<160)>1000
active_projection=sh('dumpsys','media_projection')
assert not re.search(r'packageName=za\.co\.tebza\.toolbox',active_projection),active_projection
tap(find('Close',exact=True))
print('OS-consented one-shot screenshot of original app; projection stopped before selection',flush=True)
