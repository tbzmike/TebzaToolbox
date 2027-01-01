"""Native secure source refusal for both own screenshot settings."""
import subprocess,time,re,xml.etree.ElementTree as ET
def adb(*a):return subprocess.check_output(['adb',*a],stderr=subprocess.STDOUT,timeout=60)
def sh(*a):return adb('shell',*a).decode(errors='replace')
def ui():
 sh('uiautomator','dump','/sdcard/secure-ui.xml')
 return ET.fromstring(adb('exec-out','cat','/sdcard/secure-ui.xml'))
def find(s,timeout=20):
 end=time.monotonic()+timeout
 while time.monotonic()<end:
  for n in ui().iter('node'):
   if s.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower():return n
  time.sleep(.4)
 raise AssertionError(s)
def tap(n):
 a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')));sh('input','tap',str((a+c)//2),str((b+d)//2))
def grant():
 sh('settings','put','secure','enabled_accessibility_services','za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService')
 sh('settings','put','secure','accessibility_enabled','1')
 for _ in range(25):
  if re.search(r'Bound services:\{[^}]*Toolbox Smart Select',sh('dumpsys','accessibility')):return
  time.sleep(.4)
 raise AssertionError('No native service binding')
def source(secure=False):
 sh('am','force-stop','za.co.tebza.smartfixture');sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','secure',str(secure).lower());time.sleep(1)
def route():
 sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
def revoke():
 sh('settings','delete','secure','enabled_accessibility_services');sh('settings','put','secure','accessibility_enabled','0');time.sleep(1)
def ready():
 end=time.monotonic()+12
 while time.monotonic()<end:
  if 'Smart Select live screen' in sh('dumpsys','window','windows'):
   time.sleep(1.5);return
  time.sleep(.4)
 raise AssertionError('No live overlay on secure source (incomplete test)')
def select(text):
 w,h=map(int,re.findall(r'(\d+)x(\d+)',sh('wm','size'))[-1]);d=int(re.findall(r'(\d+)',sh('wm','density'))[-1])/160
 if text:
  sh('input','tap',str(round(w/2-42*d)),str(round(114*d)));time.sleep(4)
  # Secure source cannot expose word handles or an image/text result.
  assert 'Smart Select live screen' in sh('dumpsys','window','windows')
  sh('input','tap',str(round(w/2+42*d)),str(round(114*d)));time.sleep(1)
 else:
  sh('input','swipe',str(int(.1*w)),str(int(.54*h)),str(int(.9*w)),str(int(.85*h)),'500');time.sleep(.5)
  sh('input','tap',str(round(w/2+8*d)),str(round(114*d)));time.sleep(10)
 # Source remains the top resumed activity, no selected text/image result.
 tasks=sh('dumpsys','activity','activities')
 assert re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture',tasks),tasks[:9000]
 assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
for own in (False,True):
 revoke();source();route();time.sleep(4)
 toggle=find('Allow screenshots of Smart Select results only')
 if (toggle.get('checked')=='true')!=own:tap(toggle)
 assert (find('Allow screenshots of Smart Select results only').get('checked')=='true')==own
 tap(find('Close'));grant()
 for text in (False,True):
  source(True);route();ready();select(text)
  print('SECURE original source refusal: own opt-in',own,'text request',text,flush=True)
print('BOTH IMAGE / LIVE TEXT REQUIRE OS SECURITY PASS',flush=True)
