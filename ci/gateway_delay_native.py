"""Native live selection: no UiAutomation during service overlay or capture."""
import subprocess,time,re,xml.etree.ElementTree as ET,io
from collections import Counter
from PIL import Image
def adb(*a,check=True):return subprocess.run(['adb',*a],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60).stdout
def sh(*a):return adb('shell',*a).decode(errors='replace')
def tree():
 sh('uiautomator','dump','/sdcard/live-ui.xml')
 try:return ET.fromstring(adb('exec-out','cat','/sdcard/live-ui.xml'))
 except ET.ParseError:return ET.Element('empty')
def find(word,timeout=25,exact=False):
 end=time.monotonic()+timeout
 while time.monotonic()<end:
  root=tree()
  for n in root.iter('node'):
   if (n.get('text','').strip().lower()==word.lower() if exact else word.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower()):return n
  time.sleep(.25)
 raise AssertionError(word+' missing: '+ET.tostring(root,encoding='unicode')[:4000])
def click(word,exact=False):
 n=find(word,exact=exact);x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')));sh('input','tap',str((x1+x2)//2),str((y1+y2)//2))
def screen():
 for _ in range(4):
  try:return Image.open(io.BytesIO(adb('exec-out','screencap','-p'))).convert('RGB')
  except Exception:time.sleep(.5)
 raise AssertionError('No device screenshot after own result opt-in')
def source(secure=False):
 sh('am','force-stop','za.co.tebza.smartfixture');sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','secure',str(secure).lower());time.sleep(1)
def exact():
 out=sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/select_text_on_screen','-n','za.co.tebza.toolbox/.SmartSelectActivity')
 assert 'Error' not in out,out
def grant():
 service='za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService'
 # Package enable publication can be asynchronous on Android 16. Wait
 # for system settings to settle before restoring the already-authorized
 # synthetic fixture, and retry if Android cleared the premature entry.
 time.sleep(2.5)
 for attempt in range(3):
  sh('settings','put','secure','enabled_accessibility_services',service);sh('settings','put','secure','accessibility_enabled','1')
  time.sleep(1.5)
  if service in sh('settings','get','secure','enabled_accessibility_services'):break
  time.sleep(1.5)
 for _ in range(35):
  d=sh('dumpsys','accessibility')
  if re.search(r'Bound services:\{[^}]*Toolbox Smart Select',d):return
  time.sleep(.3)
 raise AssertionError('Service did not bind after native authorization: '+d[:5500])
def revoke():
 sh('settings','delete','secure','enabled_accessibility_services');sh('settings','put','secure','accessibility_enabled','0');time.sleep(1)
def overlay():
 end=time.monotonic()+12
 while time.monotonic()<end:
  w=sh('dumpsys','window','windows')
  if 'Smart Select live screen' in w:
   # The real app must be resumed; no screenshot-result Activity displayed.
   assert re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture',sh('dumpsys','activity','activities')), 'Original app no longer resumed'
   return
  time.sleep(.4)
 raise AssertionError('Live overlay not present: '+sh('dumpsys','accessibility')[:5000])
def display():
 size=sh('wm','size');w,h=map(int,re.findall(r'(\d+)x(\d+)',size)[-1])
 density=int(re.findall(r'(\d+)',sh('wm','density'))[-1])/160
 return w,h,density
def rawtap(x,y):sh('input','tap',str(round(x)),str(round(y)))
def shape(kind):
 w,h,d=display()
 if kind=='oval':rawtap(w/2,76*d)
 elif kind=='lasso':rawtap(w/2+70*d,76*d)
 else:rawtap(w/2-64*d,76*d)
 time.sleep(.3)
def region(kind,text=False):
 w,h,d=display()
 if text:box=(.02*w,.23*h,.98*w,.79*h)
 else:box=(.15*w,.54*h,.85*w,.85*h)
 x1,y1,x2,y2=box
 if kind=='lasso':
  pts=[(w*.5,y1),(x1,y2),(x2,y2),(w*.5,y1)]
  for i,(x,y) in enumerate(pts):sh('input','motionevent','DOWN' if i==0 else 'UP' if i==len(pts)-1 else 'MOVE',str(round(x)),str(round(y)))
 else:sh('input','swipe',str(round(x1)),str(round(y1)),str(round(x2)),str(round(y2)),'500')
 time.sleep(.3)
 if text:rawtap(w/2-42*d,114*d)
 else:rawtap(w/2+8*d,114*d)
 time.sleep(6)
def saved_png():
 click('Save PNG',True);click('Save',True);find('Saved selected image')
 files=adb('shell','find','/storage/emulated/0','-maxdepth','4','-name',"'SmartSelect-*.png'",check=False).decode().splitlines()
 files=sorted(f for f in files if f.startswith('/storage/emulated/0/') and f.endswith('.png'));assert files
 return Image.open(io.BytesIO(adb('exec-out','cat',files[-1]))).convert('RGBA')

# Disposable native emulator only. This is a real Android accessibility
# service and actual package disable/enable. The test owner previously
# authorized it, then intentionally delays restoration of that exact synthetic
# authorization to exercise the gateway's cold reconnect boundary.
import os
baseline=os.environ.get("EXPECT_GATEWAY_BASELINE","0")=="1"
assert sh("getprop","ro.kernel.qemu").strip()=="1" or sh("getprop","ro.boot.qemu").strip()=="1"
service="za.co.tebza.toolbox/za.co.tebza.toolbox.SmartSelectService"
def auth():
 return sh("settings","get","secure","enabled_accessibility_services").strip()
def bound():
 return bool(re.search(r"Bound services:\{[^}]*Toolbox Smart Select \(optional\)",sh("dumpsys","accessibility"),re.DOTALL))
def await_check(what,predicate,seconds=30):
 end=time.monotonic()+seconds
 while time.monotonic()<end:
  if predicate(): return
  time.sleep(.35)
 raise AssertionError(what)
def original():
 return bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",sh("dumpsys","activity","activities")))
def overlay_now():
 return "Smart Select live screen" in sh("dumpsys","window","windows")
def thaw_without_authorization():
 sh("pm","disable-user","--user","0","za.co.tebza.toolbox")
 await_check("Native package did not genuinely freeze",lambda:"package:za.co.tebza.toolbox" in sh("pm","list","packages","-d"),15)
 await_check("Native service did not disconnect during actual freeze",lambda:not bound(),15)
 # Exact fixture authorization is removed only by test owner on disposable
 # emulator; this is not a product write or a first grant. The later re-add
 # simulates an authorized engine restoration that completes after launch.
 revoke()
 assert service not in auth() and not bound()
 sh("pm","enable","--user","0","za.co.tebza.toolbox")
 await_check("Real package did not thaw",lambda:"package:za.co.tebza.toolbox" not in sh("pm","list","packages","-d"),10)
 source();assert original()
def native_restore():
 sh("settings","put","secure","enabled_accessibility_services",service)
 sh("settings","put","secure","accessibility_enabled","1")
 await_check("Previously authorized actual service failed to connect",bound,25)
def first_use():
 revoke();source();exact();time.sleep(5)
 find("Accessibility settings")
 assert service not in auth() and not bound(),"First-use screen mutated native authorization"
 click("Allow screenshots of Smart Select results only");assert find("Allow screenshots of Smart Select results only").get("checked")=="true"
 click("Close",True)
 grant();await_check("Actual first native binding missing",bound,20)
 time.sleep(1.5) # real prior connection and private app preference persisted
 source()
first_use()
thaw_without_authorization()
exact();start=time.monotonic();time.sleep(5.2)
assert service not in auth() and not bound() and not overlay_now(),"Toolbox attempted unauthorized grant/capture"
if baseline:
 find("Accessibility settings",timeout=8)
else:
 find("Waiting for Android to reconnect Smart Select",timeout=8)
# UiAutomation dump has exited before restoration; real native callback follows.
native_restore();elapsed=time.monotonic()-start
assert elapsed>2.2
if baseline:
 time.sleep(3);assert not overlay_now(),"Baseline unexpectedly resumed live selector after late service connection"
 find("Accessibility settings",timeout=8)
 print("EXPECTED BASELINE: actual service connected after %.2fs but setup remained and no live overlay"%elapsed,flush=True)
 click("Close",True)
else:
 await_check("Delayed real native connection did not launch actual overlay",lambda:overlay_now() and original(),12)
 print("PASS delayed actual native callback %.2fs after explicit launch, source resumed"%elapsed,flush=True)
 w,h,d=display();rawtap(w/2-42*d,114*d);time.sleep(4);rawtap(.29*w,.48*h)
 end=time.monotonic()+12
 while time.monotonic()<end:
  pic=screen();center=pic.crop((int(.07*w),int(.35*h),int(.94*w),int(.64*h)))
  n=sum(1 for r,g,b in center.getdata() if 170<r<220 and g>225 and b>215)
  if n>100:break
  time.sleep(.3)
 assert n>100,"Actual native selected highlight missing"
 pic.save("runtime/delayed-live-highlight.png")
 rawtap(w/2-54*d,114*d);time.sleep(8)
 assert not overlay_now() and original()
 rawtap(w*.5,h*.89);find("CLIP: TEBZA",exact=True)
 print("PASS genuine delayed native word highlight and exact clipboard",flush=True)
 # Cancel during known-service wait. Later real Android reconnect must not
 # capture or open a selection once the explicit user launch is abandoned.
 thaw_without_authorization();exact();time.sleep(3.5)
 assert service not in auth() and not bound()
 click("Cancel",True);native_restore();time.sleep(5)
 assert not overlay_now(),"Canceled launch reopened overlay"
 print("PASS canceled waiting entry never opened selection after real service callback",flush=True)
 # Without restoration, known authorization history must not bypass current
 # native off state. Deadline must surface honest setup and no capture.
 thaw_without_authorization();exact();time.sleep(24)
 assert service not in auth() and not bound() and not overlay_now()
 find("Accessibility settings")
 print("PASS absent native authorization stayed absent through bounded wait",flush=True)
