import subprocess,time,re,xml.etree.ElementTree as ET
from pathlib import Path
from PIL import Image, UnidentifiedImageError
from collections import Counter
import io
def adb(*args,check=True):
 return subprocess.run(['adb',*args],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=45).stdout
def sh(*args):return adb('shell',*args).decode(errors='replace')
def tree():
 sh('uiautomator','dump','/sdcard/smartselect-ui.xml')
 try:return ET.fromstring(adb('exec-out','cat','/sdcard/smartselect-ui.xml'))
 except ET.ParseError:return ET.Element('empty')
def find(word,timeout=25):
 start=time.monotonic()
 while time.monotonic()-start<timeout:
  root=tree()
  for n in root.iter('node'):
   if word.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower():return n
  time.sleep(.3)
 raise AssertionError('Missing '+word+' UI: '+ET.tostring(root,encoding='unicode')[:4000])
def find_exact(word,timeout=25):
 start=time.monotonic()
 while time.monotonic()-start<timeout:
  root=tree()
  for n in root.iter('node'):
   if n.get('text','').strip().lower()==word.lower() and n.get('enabled','')=='true':return n
  time.sleep(.3)
 raise AssertionError('Missing exact '+word+' UI: '+ET.tostring(root,encoding='unicode')[:4000])
def center(n):
 x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
 return (x1+x2)//2,(y1+y2)//2
def tap(word,timeout=25):
 x,y=center(find(word,timeout));sh('input','tap',str(x),str(y));time.sleep(.3)
def launch(secure=False):
 sh('am','force-stop','za.co.tebza.smartfixture')
 sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','secure','true' if secure else 'false')
 if not secure:find('TEBZA TEST',25)
 time.sleep(1.7) # UiAutomation temporarily suppresses other accessibility services; let it release.
 result=sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
 assert 'Error' not in result,result
 time.sleep(8) # do NOT run UIAutomator while the one-shot screenshot is pending
def screen():
 for _ in range(5):
  raw=adb('exec-out','screencap','-p',check=False)
  try:return Image.open(io.BytesIO(raw)).convert('RGB')
  except UnidentifiedImageError:time.sleep(.4)
 raise AssertionError('No PNG after explicit screenshot opt-in')
# First use cannot silently grant accessibility. Synthetic OS setup only below.
sh('settings','delete','secure','enabled_accessibility_services')
sh('settings','put','secure','accessibility_enabled','0')
launch()
find('Accessibility settings')
assert '0'==sh('settings','get','secure','accessibility_enabled').strip()
tap('Close')
print('FIRST USE DENIED: no automatic permission',flush=True)
sh('settings','put','secure','enabled_accessibility_services','za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService')
sh('settings','put','secure','accessibility_enabled','1')
time.sleep(2)
# Real process freeze/revoke, then immediate native grant and exact shortcut
# while original synthetic source is visible. No UiAutomation during capture.
sh('pm','disable-user','--user','0','za.co.tebza.toolbox')
sh('settings','delete','secure','enabled_accessibility_services')
sh('settings','put','secure','accessibility_enabled','0')
sh('am','force-stop','za.co.tebza.smartfixture')
sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source')
time.sleep(.8)
sh('pm','enable','--user','0','za.co.tebza.toolbox')
sh('settings','put','secure','enabled_accessibility_services','za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService')
sh('settings','put','secure','accessibility_enabled','1')
result=sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
assert 'Error' not in result,result
time.sleep(8)
n=find('Screen region selector',30)
print('FRESH SERVICE RESTORE AFTER PACKAGE DISABLE AND IMMEDIATE EXACT NATIVE SHORTCUT PASS',flush=True)
find('Read text')
# Own results protected by default. Explicit opt-in makes only this window capturable.
def art_counts(pix):
 colors=Counter(pix.getdata())
 return (sum(v for (r,g,b),v in colors.items() if r>175 and g<60 and 25<b<110),sum(v for (r,g,b),v in colors.items() if r<60 and g>105 and 50<b<160))
toggle=find('Allow screenshots of Smart Select results only')
assert toggle.get('checked')=='false'
protected=adb('exec-out','screencap','-p',check=False)
try:
 protected_image=Image.open(io.BytesIO(protected)).convert('RGB')
 assert max(art_counts(protected_image))<1000,'Result pixels exposed before user opt-in'
 print('Default result screenshot returned no visible source art',flush=True)
except UnidentifiedImageError:
 # Some Android builds refuse screenshot entirely for secure windows.
 assert not protected.startswith(b'\x89PNG') and (not protected or b'fail' in protected.lower() or b'permission' in protected.lower() or b'secure' in protected.lower()),protected[:200]
 print('Android declined screenshot while own result protection was enabled',flush=True)
tap('Allow screenshots of Smart Select results only')
assert find('Allow screenshots of Smart Select results only').get('checked')=='true'
pix=screen()
# Ensure original app really appears in the preview, with both known artwork colors.
colors=Counter(pix.getdata())
assert sum(v for (r,g,b),v in colors.items() if r>175 and g<60 and 25<b<110)>1000
assert sum(v for (r,g,b),v in colors.items() if r<60 and g>105 and 50<b<160)>1000
x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
# Default region spans the center text; use actual drag/resize gestures then OCR.
sh('input','swipe',str(x1+int(.12*(x2-x1))),str(y1+int(.33*(y2-y1))),str(x1+int(.88*(x2-x1))),str(y1+int(.68*(y2-y1))),'500')
tap('Read text')
find('Recognized text',60)
find('TEBZA',10)
tap('Copy')
find('Selected text copied')
print('ORIGINAL APP / CROP / OFFLINE OCR / COPY TEXT PASS',flush=True)
tap('Copy image')
find('Image copied',15)
time.sleep(7) # Android clipboard's image overlay covers bottom actions temporarily.
tap('Share image')
deadline=time.monotonic()+20
while time.monotonic()<deadline:
 if re.search(r'(ChooserActivity|ResolverActivity)',sh('dumpsys','activity','activities'),re.I):break
 time.sleep(.25)
else:raise AssertionError('Android share chooser was not launched: '+ET.tostring(tree(),encoding='unicode')[:3000])
sh('input','keyevent','4')
find('Read text',10)
tap('Save PNG')
# Confirm the native document picker, then verify the actual selected PNG.
save_button=find_exact('Save',20)
x,y=center(save_button);sh('input','tap',str(x),str(y))
find('Saved selected image',20)
files=adb('shell','find','/storage/emulated/0','-maxdepth','4','-name',"'SmartSelect-*.png'",check=False).decode(errors='replace').splitlines()
paths=[p for p in files if p.startswith('/storage/emulated/0/') and p.endswith('.png')]
assert paths,files
crop=Image.open(io.BytesIO(adb('exec-out','cat',paths[-1])))
assert crop.width>10 and crop.height>10,crop.size
print('Actual saved crop PNG:',crop.size,flush=True)
tap('Close');time.sleep(.5)
launch(True)
find('Smart Select',20)
# Secure screen must not reach review. Android 14+ reports secure screenshot error.
root=tree();alltext=' '.join(n.get('text','')+' '+n.get('content-desc','') for n in root.iter('node'))
assert 'Read text' not in alltext and ('protect' in alltext.lower() or 'refused' in alltext.lower() or 'blank' in alltext.lower() or 'no visible app' in alltext.lower()),alltext
# The opt-in setting persists, but never allows another app's secure content.
assert find('Allow screenshots of Smart Select results only').get('checked')=='true'
tap('Allow screenshots of Smart Select results only')
assert find('Allow screenshots of Smart Select results only').get('checked')=='false'
tap('Close')
launch(True);root=tree();alltext=' '.join(n.get('text','')+' '+n.get('content-desc','') for n in root.iter('node'))
assert 'Read text' not in alltext and ('protect' in alltext.lower() or 'refused' in alltext.lower() or 'blank' in alltext.lower() or 'no visible app' in alltext.lower()),alltext
tap('Close')
print('IMAGE COPY / SHARE / SAVED PNG / OWN PROTECTION TOGGLE / SECURE SOURCE REJECTION BOTH MODES PASS',flush=True)
# Intentional service revocation returns to consent prompt.
sh('settings','delete','secure','enabled_accessibility_services');sh('settings','put','secure','accessibility_enabled','0')
launch()
find('Accessibility settings')
tap('Close')
assert '0'==sh('settings','get','secure','accessibility_enabled').strip()
print('SERVICE REVOCATION RESPECTED PASS',flush=True)
