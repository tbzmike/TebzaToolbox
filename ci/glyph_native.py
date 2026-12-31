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
revoke();source();exact();time.sleep(5);find('Accessibility settings')
click('Allow screenshots of Smart Select results only');assert find('Allow screenshots of Smart Select results only').get('checked')=='true';click('Close',True);grant()
def live_text_ready():
 w,h,d=display();time.sleep(.9);rawtap(w/2-42*d,114*d);time.sleep(4.8)
 assert 'Smart Select live screen' in sh('dumpsys','window','windows')
 return w,h,d
def highlight(w,h,name='live-text-highlight.png'):
 end=time.monotonic()+10
 while time.monotonic()<end:
  pic=screen();center=pic.crop((int(.07*w),int(.35*h),int(.94*w),int(.64*h)))
  n=sum(1 for r,g,b in center.getdata() if 170<r<220 and g>225 and b>215)
  if n>100:break
  time.sleep(.35)
 assert n>100,'Actual source word highlight not visible: '+str(n)
 pic.save('runtime/'+name)
def clip_check(value,w,h):
 time.sleep(8);assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
 assert re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture',sh('dumpsys','activity','activities'))
 rawtap(w*.5,h*.89);find('CLIP: '+value,exact=True)
# Real WebView and a deliberately inaccurate accessibility provider:
# repeated paragraph rectangles must not paint a paragraph for a word.
def start_text_fixture(flag,change=False):
 time.sleep(2);sh('am','force-stop','za.co.tebza.smartfixture')
 args=['am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez',flag,'true']
 if change:args+=['--ez','change_text','true','--ei','change_after','30000']
 sh(*args)
 time.sleep(2);exact();overlay();return live_text_ready()
def selected_pixels(w,h):
 pic=screen(); im=pic.crop((int(.05*w),int(.34*h),int(.95*w),int(.72*h)));pts=[]
 for y in range(im.height):
  for x in range(im.width):
   r,g,b=im.getpixel((x,y))
   if 170<r<220 and g>225 and b>215:pts.append((x+int(.05*w),y+int(.34*h)))
 return pic,pts
def one_word(w,h,allowed=35):
 deadline=time.monotonic()+allowed;pts=[]
 while time.monotonic()<deadline:
  pic,pts=selected_pixels(w,h)
  if len(pts)>100:break
  time.sleep(.5)
 assert len(pts)>100,'No precise selected word visible'
 left,right=min(x for x,y in pts),max(x for x,y in pts);top,bottom=min(y for x,y in pts),max(y for x,y in pts)
 assert right-left<w*.57 and bottom-top<h*.13,('Whole paragraph painted for one word',left,right,top,bottom)
 return pic,(left,top,right,bottom)
for fixture in ['coarse','web']:
 w,h,d=start_text_fixture(fixture);rawtap(.29*w,.48*h)
 pic,box=one_word(w,h,45);pic.save('runtime/'+fixture+'-word.png')
 rawtap(w/2-54*d,114*d);clip_check('TEBZA',w,h)
 print(fixture.upper()+' PRECISE WORD HIGHLIGHT AND EXACT CLIPBOARD PASS',flush=True)
# Narrow a word to a letter by dragging its measured visible end handle.
w,h,d=start_text_fixture('coarse');rawtap(.29*w,.48*h);pic,(l,t,r,b)=one_word(w,h,45)
# At the right handle, choose a point on the first symbol.
sh('input','swipe',str(round(r)),str(round(b+5*d)),str(round(l+(r-l)*.10)),str(round((t+b)/2)),'700')
time.sleep(.5);pic,box=one_word(w,h,8);pic.save('runtime/coarse-letter.png')
assert box[2]-box[0]<(r-l)*.5,'Handle did not narrow highlighted word to a letter'
rawtap(w/2-54*d,114*d);clip_check('T',w,h)
print('COARSE PROVIDER LIVE OCR LETTER HANDLE AND EXACT CLIPBOARD PASS',flush=True)
# Select the complete two-line paragraph from first word to final visible letter.
w,h,d=start_text_fixture('coarse');rawtap(.29*w,.48*h);pic,(l,t,r,b)=one_word(w,h,45)
sh('input','swipe',str(round(r)),str(round(b+5*d)),str(round(.91*w)),str(round(.56*h)),'900')
time.sleep(.5);pic,pts=selected_pixels(w,h);pic.save('runtime/coarse-paragraph.png')
assert len(pts)>200 and max(y for x,y in pts)-min(y for x,y in pts)>50*d,'Did not highlight separately on two lines'
rawtap(w/2-54*d,114*d);clip_check('TEBZA TEST\nSCREEN TEXT',w,h)
print('COARSE PROVIDER TWO-LINE PARAGRAPH AND MATCHING CLIPBOARD PASS',flush=True)

# Verify actual displayed text can change underneath the overlay, but a stale
# optical selection is not copied and the previous selected paragraph survives.
w,h,d=start_text_fixture('coarse',True);rawtap(.29*w,.48*h);pic,box=one_word(w,h,30);pic.save('runtime/coarse-before-change.png')
time.sleep(28)
rawtap(w/2-54*d,114*d);time.sleep(3)
assert 'Smart Select live screen' in sh('dumpsys','window','windows'),'Changed OCR selection copied instead of refusing stale pixels'
pic=screen();pic.save('runtime/coarse-stale-refusal.png')
rawtap(w/2+42*d,114*d);time.sleep(1)
assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
rawtap(.5*w,.89*h);find('CLIP: TEBZA TEST\nSCREEN TEXT',exact=True)
print('OPTICAL SOURCE CONTENT CHANGE / STALE COPY REFUSED / PREVIOUS CLIPBOARD UNCHANGED PASS',flush=True)
