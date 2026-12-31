"""Verify exact final candidate never exposes a synthetic protected app in either own-toggle mode, including OS projection fallback."""
import subprocess,time,re,xml.etree.ElementTree as ET,io
from PIL import Image
from collections import Counter
def adb(*a):return subprocess.check_output(['adb',*a],stderr=subprocess.STDOUT,timeout=45)
def sh(*a):return adb('shell',*a).decode(errors='replace')
def ui():
 sh('uiautomator','dump','/sdcard/secure-ui.xml')
 return ET.fromstring(adb('exec-out','cat','/sdcard/secure-ui.xml'))
def find(label,exact=False,timeout=20):
 end=time.monotonic()+timeout
 while time.monotonic()<end:
  root=ui()
  for n in root.iter('node'):
   val=n.get('text','')+' '+n.get('content-desc','')
   if label.lower() in val.lower() and (not exact or n.get('text','').strip().lower()==label.lower()):return n
  time.sleep(.3)
 raise AssertionError(label+' missing: '+ET.tostring(root,encoding='unicode')[:3500])
def tap(n):
 a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
 sh('input','tap',str((a+c)//2),str((b+d)//2))
def launch():
 sh('am','force-stop','za.co.tebza.smartfixture')
 sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','secure','true')
 time.sleep(2)
 sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
 time.sleep(8)
sh('settings','put','secure','enabled_accessibility_services','za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService')
sh('settings','put','secure','accessibility_enabled','1')
time.sleep(2)
for own in [False,True]:
 launch()
 toggle=find('Allow screenshots of Smart Select results only')
 if (toggle.get('checked')=='true')!=own:
  tap(toggle);tap(find('Close',exact=True));launch()
 assert (find('Allow screenshots of Smart Select results only').get('checked')=='true')==own
 root=ui();actual=[n.get('text','') for n in root.iter('node') if n.get('text','')]
 statuses=[v for v in actual if any(x in v.lower() for x in ('this app protects its screen','android refused the screenshot','blank or protected screen','no stable visible app window found'))]
 assert statuses and not any(v=='Read text' for v in actual),actual
 print('A11y source secure refusal, own screenshots',own,':',statuses,flush=True)
 tap(find('Close',exact=True))
# Deliberate system projection fallback with own screenshots enabled.
sh('settings','delete','secure','enabled_accessibility_services');sh('settings','put','secure','accessibility_enabled','0')
launch();tap(find('Capture with Android screen sharing'));tap(find('Continue',exact=True))
end=time.monotonic()+20
while time.monotonic()<end:
 root=ui()
 matches=[n for n in root.iter('node') if n.get('enabled','')=='true' and n.get('clickable','')=='true' and n.get('text','').strip().lower() in ('start now','start','share screen','share','start sharing','start recording')]
 if matches:tap(matches[0]);break
 time.sleep(.4)
else:raise AssertionError('No Android projection consent')
time.sleep(8)
root=ui();actual=[n.get('text','') for n in root.iter('node') if n.get('text','')]
if any(v=='Read text' for v in actual):
 screenshot=Image.open(io.BytesIO(adb('exec-out','screencap','-p'))).convert('RGB');colors=Counter(screenshot.getdata())
 red=sum(v for (r,g,b),v in colors.items() if abs(r-227)<=8 and abs(g-24)<=8 and abs(b-65)<=8)
 green=sum(v for (r,g,b),v in colors.items() if abs(r-22)<=8 and abs(g-161)<=8 and abs(b-104)<=8)
 # Exclude Smart Select's teal UI from source-color evidence. Require the actual image center to be black too.
 region=find('Screen region selector')
 x1,y1,x2,y2=map(int,re.findall(r'\d+',region.get('bounds')))
 inner=screenshot.crop((int(x1+.35*(x2-x1)),int(y1+.3*(y2-y1)),int(x1+.65*(x2-x1)),int(y1+.7*(y2-y1))))
 black=sum(1 for r,g,b in inner.getdata() if max(r,g,b)<10)
 assert red==0 and green==0 and black>=.98*inner.width*inner.height,(red,green,black,inner.size)
 print('Projection review contains no protected synthetic source artwork',flush=True)
else:
 assert any('blank or protected' in v.lower() for v in actual),actual
 print('Projection rejected protected blank screenshot',flush=True)
assert 'packageName=za.co.tebza.toolbox' not in sh('dumpsys','media_projection')
tap(find('Close',exact=True))
print('Both capture routes respect source protection',flush=True)
