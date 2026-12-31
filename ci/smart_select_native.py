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
# No automatic authorization on first use; own result screenshot setting is explicit.
revoke();source();exact();time.sleep(5);find('Accessibility settings');assert sh('settings','get','secure','accessibility_enabled').strip()=='0'
click('Allow screenshots of Smart Select results only');assert find('Allow screenshots of Smart Select results only').get('checked')=='true';click('Close',True)
grant()
# Freeze+revoke selected service before restoring package; explicit synthetic owner consent.
revoke();sh('pm','disable-user','--user','0','za.co.tebza.toolbox');source()
sh('pm','enable','--user','0','za.co.tebza.toolbox');grant();exact();overlay()
seen=set()
for pause in [.17,.29,.37,.11,.43,.23,.31]:
 pic=screen();w,h=pic.size
 # Sample the unobscured left edge of the animated native top art.
 r,g,b=pic.getpixel((int(w*.08),int(h*.15)))
 if abs(r-227)<=10 and abs(g-24)<=10 and abs(b-65)<=10:seen.add('red')
 if abs(r-120)<=10 and abs(g-55)<=10 and abs(b-225)<=10:seen.add('purple')
 if len(seen)==2:break
 time.sleep(pause)
assert seen=={'red','purple'},'Live native source did not show both animation phases: '+str(seen)
print('LIVE SOURCE RESUMED / PIXELS CHANGED / NO CAPTURE BEFORE SELECTION PASS',flush=True)
# The source is visible under our overlay, and user draws then confirms.
shape('rect');region('rect');find('Captured selected region only');r=saved_png();assert r.width>20 and r.height>20 and r.getpixel((2,2))[3]==255,r.size
r.save('runtime/rect-selected.png')
# Confirm default-style own result protection is effective when re-enabled.
click('Allow screenshots of Smart Select results only');assert find('Allow screenshots of Smart Select results only').get('checked')=='false'
raw=adb('exec-out','screencap','-p',check=False)
if raw.startswith(b'\x89PNG'):
 protected=Image.open(io.BytesIO(raw)).convert('RGB')
 assert sum(1 for rr,gg,bb in protected.getdata() if abs(rr-22)<=8 and abs(gg-161)<=8 and abs(bb-104)<=8)<100,'Own protected result disclosed synthetic source pixels'
print('RECT selected PNG, opaque corners + own result protection:',r.size,flush=True);click('Close',True)
# The user default is protected. Native word selection and image capture
# must still work under the own secure overlay without screen screenshots.
time.sleep(2);source();exact();overlay();w,h,d=display()
rawtap(w/2-42*d,114*d);time.sleep(2.5);rawtap(.29*w,.48*h);time.sleep(.3);rawtap(w/2-54*d,114*d);time.sleep(8)
assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
rawtap(.5*w,.89*h);find('CLIP: TEBZA',exact=True)
print('DEFAULT OWN PROTECTION DOES NOT BLOCK NATIVE LIVE TEXT COPY PASS',flush=True)
time.sleep(2);source();exact();overlay();shape('rect');region('rect');find('Captured selected region only')
assert find('Allow screenshots of Smart Select results only').get('checked')=='false'
click('Allow screenshots of Smart Select results only');assert find('Allow screenshots of Smart Select results only').get('checked')=='true'
click('Close',True)
print('DEFAULT OWN PROTECTION DOES NOT BLOCK REGION CAPTURE PASS',flush=True)
time.sleep(2);source();exact();overlay();shape('oval');region('oval');find('Captured selected region only');o=saved_png()
assert o.getpixel((0,0))[3]==0 and o.getpixel((o.width//2,o.height//2))[3]>240,o.size
o.save('runtime/oval-selected.png');print('OVAL selected PNG, transparent corners:',o.size,flush=True);click('Close',True)
time.sleep(2);source();exact();overlay();shape('lasso');region('lasso');find('Captured selected region only');l=saved_png()
assert l.getpixel((0,0))[3]==0 and l.getpixel((l.width//2,l.height//2))[3]>240,l.size
l.save('runtime/lasso-selected.png')
# An actual triangle must preserve lower side pixels that the upper
# outside region does not. This distinguishes arbitrary lasso from oval.
assert l.getpixel((int(l.width*.13),int(l.height*.13)))[3]<10 and l.getpixel((int(l.width*.5),int(l.height*.75)))[3]>240,"Lasso mask did not preserve drawn arbitrary shape"
print('LASSO selected PNG arbitrary region with transparent outside:',l.size,flush=True)
click('Copy image',True);find('Image copied');time.sleep(8);click('Share image',True)
end=time.monotonic()+25
while time.monotonic()<end:
 if re.search(r'(ChooserActivity|ResolverActivity)',sh('dumpsys','activity','activities'),re.I):break
 time.sleep(.4)
else:raise AssertionError('Native image share chooser never opened: '+ET.tostring(tree(),encoding='unicode')[:3000])
print('IMAGE COPY AND NATIVE SHARE CHOOSER PASS',flush=True)
time.sleep(2);sh('input','keyevent','4');time.sleep(1.5)
if re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*com.android.intentresolver',sh('dumpsys','activity','activities')):sh('input','keyevent','4');time.sleep(1)
find('Captured selected region only');click('Close',True)
# True native text selection: no screenshot/result editor, tap actual word
# on the resumed app, see the highlight/handles, then copy a subset.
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
time.sleep(2);source();exact();overlay();w,h,d=live_text_ready()
rawtap(.29*w,.48*h);time.sleep(.3);highlight(w,h)
rawtap(w/2-54*d,114*d);clip_check('TEBZA',w,h)
print('DIRECT LIVE WORD HIGHLIGHT + HANDLES / CLIPBOARD EXACT SUBSET TEBZA PASS',flush=True)
time.sleep(2);source();exact();overlay();w,h,d=live_text_ready()
rawtap(.29*w,.48*h);time.sleep(.3)
# Drag the end handle from end of first word across the next visible word.
sh('input','swipe',str(round(.54*w)),str(round(.53*h)),str(round(.85*w)),str(round(.48*h)),'600');time.sleep(.3);highlight(w,h,'live-text-extended.png')
rawtap(w/2-54*d,114*d);clip_check('TEBZA TEST',w,h)
print('LIVE HANDLE EXTENSION / EXACT NATIVE TEXT SUBSET PASS',flush=True)
# Change actual selected native text while the source stays visible.
# The action must reject stale copy and preserve the prior clipboard.
time.sleep(2);sh('am','force-stop','za.co.tebza.smartfixture')
sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','change_text','true');time.sleep(1);exact();overlay()
w,h,d=live_text_ready();rawtap(.29*w,.48*h);time.sleep(.3);highlight(w,h,'live-text-before-change.png')
time.sleep(11);rawtap(w/2-54*d,114*d);time.sleep(3)
assert 'Smart Select live screen' in sh('dumpsys','window','windows'),'Stale selection unexpectedly copied or closed'
screen().save('runtime/live-text-stale-refused.png')
# After rejection toolbar is back to shape mode with close at center+42dp.
rawtap(w/2+42*d,114*d);time.sleep(1)
assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
rawtap(.5*w,.89*h);find('CLIP: TEBZA TEST',exact=True)
print('ACTUAL SELECTED SOURCE TEXT CHANGED / STALE COPY REFUSED / PRIOR CLIPBOARD RETAINED PASS',flush=True)
time.sleep(2);source();exact();overlay();w,h,d=live_text_ready()
# Verify the *actual* native Text mode/word highlight before Share.
# A freshly shown overlay can render before Text indexing has finished.
for attempt in range(3):
 rawtap(.29*w,.48*h);time.sleep(.6)
 pic=screen();center=pic.crop((int(.07*w),int(.35*h),int(.94*w),int(.64*h)))
 if sum(1 for r,g,b in center.getdata() if 170<r<220 and g>225 and b>215)>100:break
 # Wait for the bounded native text eligibility/index check; do not tap another action.
 time.sleep(1.2)
else:raise AssertionError('Native live text highlight not available for direct Share')
highlight(w,h,'live-text-share-selection.png');rawtap(w/2-11*d,114*d)
deadline=time.monotonic()+20
while time.monotonic()<deadline:
 if re.search(r'(ChooserActivity|ResolverActivity)',sh('dumpsys','activity','activities'),re.I):break
 time.sleep(.4)
else:raise AssertionError('Direct live text share chooser did not open')
time.sleep(2);sh('input','keyevent','4');time.sleep(1)
if re.search(r'(topResumedActivity|ResumedActivity|Resumed:).*com.android.intentresolver',sh('dumpsys','activity','activities')):sh('input','keyevent','4');time.sleep(1)
print('DIRECT LIVE TEXT SHARE CHOOSER PASS',flush=True)
# Real WebView and a deliberately inaccurate accessibility provider:
# repeated paragraph rectangles must not paint a paragraph for a word.
def start_text_fixture(flag):
 time.sleep(2);sh('am','force-stop','za.co.tebza.smartfixture')
 sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez',flag,'true')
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
# An app that draws text on Canvas exposes no native characters; only the
# explicit labelled OCR region operation may recognize it.
time.sleep(2);sh('am','force-stop','za.co.tebza.smartfixture');sh('am','start','-W','-n','za.co.tebza.smartfixture/.Source','--ez','canvas','true');time.sleep(1);exact();overlay()
w,h,d=live_text_ready()
sh('input','swipe',str(round(.04*w)),str(round(.39*h)),str(round(.96*w)),str(round(.70*h)),'500');time.sleep(.3)
rawtap(w/2-42*d,114*d);time.sleep(5)
find('Text is not exposed by the source app.');click('Offline OCR',True);find('Recognized text',60);find('TEBZA CANVAS',20)
click('Copy',True);find('Selected text copied.');click('Close',True)
print('INACCESSIBLE CANVAS EXPLICIT OFFLINE OCR FALLBACK PASS',flush=True)
# Screen-off closes temporary overlay; no service event subscriptions persist.
time.sleep(2);source();exact();overlay();sh('input','keyevent','26');time.sleep(1)
assert 'Smart Select live screen' not in sh('dumpsys','window','windows')
sh('input','keyevent','26');sh('input','keyevent','82')
revoke();source();exact();time.sleep(4);find('Accessibility settings');click('Close',True)
print('SCREEN OFF / INTENTIONAL REVOCATION PASS',flush=True)
