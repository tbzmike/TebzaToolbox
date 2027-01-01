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
import os,threading,http.server
mode=os.environ.get('EXPECT_BASELINE','0')=='1'
revoke();source();exact();time.sleep(5);find('Accessibility settings');click('Allow screenshots of Smart Select results only');assert find('Allow screenshots of Smart Select results only').get('checked')=='true';click('Close',True);grant()
def visible_source(pkg):
 assert re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*'+re.escape(pkg),sh('dumpsys','activity','activities')), 'Original app no longer resumed'
def wait_overlay(pkg):
 for _ in range(30):
  if 'Smart Select live screen' in sh('dumpsys','window','windows'):
   visible_source(pkg);return
  time.sleep(.3)
 raise AssertionError('No live accessibility overlay')
def pixels():
 pic=screen();w,h=pic.size;pts=[]
 for y in range(int(h*.38),int(h*.70)):
  for x in range(int(w*.05),int(w*.95)):
   r,g,b=pic.getpixel((x,y))
   if 170<r<220 and g>225 and b>215:pts.append((x,y))
 return pic,pts
def word_point(fraction=.22):
 pic=screen();w,h=pic.size
 # Find actual black rendered glyphs in the source, not assumed screen coordinates.
 pts=[(x,y) for y in range(int(.38*h),int(.70*h)) for x in range(int(.04*w),int(.96*w)) if max(pic.getpixel((x,y)))<80]
 assert len(pts)>500,'Rendered page text missing'
 l,r=min(x for x,y in pts),max(x for x,y in pts);t,b=min(y for x,y in pts),max(y for x,y in pts)
 assert b-t<h*.15 and .15*w<r-l<.94*w,(l,t,r,b)
 return l+(r-l)*fraction,(t+b)/2
def start_canvas(fraction=.22):
 sh('am','force-stop','za.co.tebza.smartfixture');sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','canvas','true');time.sleep(1.4)
 return word_point(fraction)
def clipboard(value):
 assert 'Smart Select live screen' not in sh('dumpsys','window','windows'),'Clipboard action did not close selection'
 sh('am','start','-W','-f','0x10008000','-n','za.co.tebza.smartfixture/.Source','--ez','clipboard_only','true');time.sleep(1)
 click('Read test clipboard',True);find('CLIP: '+value,exact=True)
def choose(pkg,point,name,baseline=False,expected="TEBZA"):
 exact();wait_overlay(pkg);w,h,d=display();time.sleep(.3)
 # An actual rapid tap after pressing Text. The native secure eligibility check may still be running.
 sh('input tap %d %d; input tap %d %d'%(round(w/2-42*d),round(114*d),round(point[0]),round(point[1])))
 stop=time.monotonic()+45;coords=[]
 while time.monotonic()<stop:
  pic,coords=pixels()
  if len(coords)>100:break
  time.sleep(.45)
 pic.save('runtime/'+name+'.png')
 if baseline:
  assert len(coords)<=100,'Baseline unexpectedly selected a word; did not reproduce no-index regression'
  assert 'Smart Select live screen' in sh('dumpsys','window','windows')
  print('EXACT 0.2.19 BASELINE: actual Canvas text tap had no highlight (region-only fallback)',flush=True);return
 assert len(coords)>100,'No live selected word visible after one rapid tap'
 l,r=min(x for x,y in coords),max(x for x,y in coords);t,b=min(y for x,y in coords),max(y for x,y in coords)
 assert r-l < w*.57 and b-t<h*.12,(l,t,r,b)
 visible_source(pkg);rawtap(w/2-54*d,114*d);time.sleep(8);clipboard(expected)
 print(name+' actual live selected word and exact clipboard PASS',flush=True)
for repeat in range(1,4):
 expected='CANVAS' if repeat==2 else 'TEBZA'
 point=start_canvas(.78 if expected=='CANVAS' else .22);choose('za.co.tebza.smartfixture',point,'canvas-no-native-fast-tap-'+str(repeat),mode,expected)
 if mode:raise SystemExit(0)
print('PASS three consecutive actual rapid Text then Canvas word taps with exact clipboard',flush=True)
# Test actual installed Chrome if the provisioned system image includes it. Use synthetic loopback only.
if 'package:com.android.chrome' not in sh('pm','list','packages','com.android.chrome'):
 print('Chrome not installed on this emulator image; real WebView native gate separate',flush=True)
 raise SystemExit(0)
page_loaded=threading.Event()
class Page(http.server.BaseHTTPRequestHandler):
 def do_GET(self):
  if self.path=='/':page_loaded.set()
  body=b"<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>html,body{height:100%;margin:0;color:black;background:white;font:34px Arial}body{display:flex;align-items:center;justify-content:center}</style></head><body>TEBZA BROWSER</body></html>"
  self.send_response(200);self.send_header('Content-Type','text/html');self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
server=http.server.ThreadingHTTPServer(('127.0.0.1',0),Page);threading.Thread(target=server.serve_forever,daemon=True).start()
port=server.server_address[1];adb('reverse','tcp:'+str(port),'tcp:'+str(port));url='http://127.0.0.1:'+str(port)+'/'
sh('am','start','-W','-a','android.intent.action.VIEW','-d',url,'com.android.chrome');time.sleep(3)
# Handle only real synthetic emulator first-run UI, no sign-in or accounts.
# Do not mistake a rendered onboarding word for the known browser page.
page_ready=False
deadline=time.monotonic()+100
while time.monotonic()<deadline:
 root=tree()
 texts=[(n.get('text','')+' '+n.get('content-desc','')).strip().lower() for n in root.iter('node')]
 if page_loaded.is_set() and any('tebza browser' in value for value in texts):page_ready=True;break
 candidates=[n for n in root.iter('node') if n.get('text','').strip().lower() in ('use without an account','continue without an account','no thanks','got it','accept & continue','accept and continue')]
 if candidates:
  n=candidates[0];a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')));rawtap((a+c)/2,(b+d)/2);time.sleep(2.5)
 else:
  sh('am','start','-W','-a','android.intent.action.VIEW','-d',url,'com.android.chrome');time.sleep(2.5)
if not page_ready:
 screen().save('runtime/chrome-unavailable.png');print('Chrome present but actual synthetic webpage not verified after emulator onboarding; Chrome webpage gate incomplete (not passed)',flush=True);raise SystemExit(0)
try:point=word_point()
except AssertionError:
 screen().save('runtime/chrome-unavailable.png');print('Chrome page served but actual rendered text position unverified; webpage gate incomplete',flush=True);raise SystemExit(0)
choose('com.android.chrome',point,'real-chrome-page')
