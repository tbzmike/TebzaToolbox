"""Real Android native UI test. All files are synthetic and created on disposable emulators."""
import os, re, subprocess, time, xml.etree.ElementTree as ET, pathlib, tempfile, hashlib, zipfile, sys
PKG='za.co.tebza.toolbox'
A='/sdcard/Android/media/com.whatsapp/WhatsApp/Media'
B='/sdcard/Android/media/com.whatsapp.w4b/WhatsApp Business/Media'
SAFE='/sdcard/Download/WaCleanerSafe'
phase=os.environ.get('WA_PHASE','scope')
runtime=pathlib.Path('runtime');runtime.mkdir(exist_ok=True)
def adb(*args,check=True,timeout=60):
 r=subprocess.run(['adb',*args],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=timeout)
 if check and r.returncode: raise RuntimeError(str(args)+': '+r.stdout.decode(errors='replace'))
 return r.stdout
def sh(*args,check=True):return adb('shell',*args,check=check).decode(errors='replace')
def tree():
 sh('rm','-f','/data/local/tmp/wa-cleaner.xml',check=False)
 sh('uiautomator','dump','/data/local/tmp/wa-cleaner.xml',check=False)
 try:return ET.fromstring(adb('exec-out','cat','/data/local/tmp/wa-cleaner.xml',check=False))
 except ET.ParseError:return ET.Element('empty')
def dismiss_pixel_launcher_anr(root):
 # Disposable emulator only. Recover precisely the observed system dialog;
 # never dismiss unrelated app/system errors or alter product behavior.
 nodes=list(root.iter('node'))
 title=next((n for n in nodes if n.get('package')=='android' and n.get('text')=="Pixel Launcher isn't responding"),None)
 if title is None:return False
 button=next((n for n in nodes if n.get('package')=='android' and n.get('text')=='Close app' and n.get('enabled')=='true'),None)
 if button is None:raise AssertionError('Pixel Launcher ANR without exact Close app control')
 x,y=pos(button);sh('input','tap',str(x),str(y));time.sleep(.8)
 print('FIXTURE_RECOVERY: closed observed Pixel Launcher ANR on synthetic emulator',flush=True)
 return True
def node(word,timeout=25,contains=False):
 deadline=time.monotonic()+timeout;launcher_recoveries=0
 while True:
  root=tree()
  if dismiss_pixel_launcher_anr(root):
   launcher_recoveries+=1
   if launcher_recoveries>3 or time.monotonic()>deadline:raise AssertionError('Repeated Pixel Launcher ANRs: emulator fixture unavailable')
   if word=='WhatsApp storage cleaner':sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/whatsapp_storage_cleaner','-n',PKG+'/.WhatsAppCleanerActivity')
   continue
  for n in root.iter('node'):
   if n.get('class')=='android.widget.EditText' and word!='Search WhatsApp media':continue
   s=[n.get('text',''),n.get('content-desc','')]
   if any((word.casefold() in x.casefold()) if contains else word.casefold()==x.casefold() for x in s):
    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds','[0,0][0,0]')))
    if x2>x1 and y2>y1 and n.get('enabled','true')=='true':return n
  if time.monotonic()>deadline:raise AssertionError('Missing UI '+word+': '+ET.tostring(root,encoding='unicode')[:15000])
  time.sleep(.25)
def pos(n):x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')));return ((x+r)//2,(y+b)//2)
def tap(word,timeout=25,contains=False):
 x,y=pos(node(word,timeout,contains));sh('input','tap',str(x),str(y));time.sleep(.25)
def wait(word,timeout=25,contains=False):return node(word,timeout,contains)
def launch():
 deadline=time.monotonic()+60
 while sh('getprop','sys.boot_completed').strip()!='1':
  if time.monotonic()>deadline:raise AssertionError('Android boot did not complete')
  time.sleep(1)
 dismiss_pixel_launcher_anr(tree())
 sh('am','start','-W','-a','android.intent.action.VIEW','-d','tebzatools://open/whatsapp_storage_cleaner','-n',PKG+'/.WhatsAppCleanerActivity')
 wait('WhatsApp storage cleaner')
def has(path):return sh('test','-f',repr(path),';','echo','$?',check=False).strip().splitlines()[-1]=='0'
def cat(path):
 with tempfile.TemporaryDirectory() as t:
  dest=pathlib.Path(t)/'exact-bytes';adb('pull',path,str(dest));return dest.read_bytes()
def shell(cmd):return sh(cmd)
def assert_exists(path):assert shell('test -f '+repr(path)+' && echo yes').strip()=='yes',path
def assert_missing(path):assert shell('test ! -e '+repr(path)+' && echo yes').strip()=='yes',path
def push(path,target):adb('push',str(path),target)
def setsearch(text):
 tap('Search WhatsApp media');sh('input','keycombination','113','29');sh('input','keyevent','67')
 if text:sh('input','text',text)
 sh('input','keyevent','4');time.sleep(.5)
def clearsearch():setsearch('')
def add_account(business=False):
 tap('Add account')
 tap('WhatsApp Business · Android/media/com.whatsapp.w4b/WhatsApp Business/Media' if business else 'WhatsApp · Android/media/com.whatsapp/WhatsApp/Media',contains=False)
 # Verify native picker has the exact intended media directory content.
 wait('Use this folder',30,True)
 wait('WhatsApp Documents',20)
 tap('Use this folder',contains=True)
 wait('ALLOW',20);tap('ALLOW')
 wait('Scan complete.',60,True)
def scan():
 wait('Scan complete.',90,True)
 if any(n.get('text')=='WhatsApp storage cleaner' for n in tree().iter('node')):tap('All files')
 wait('All media',30)
def menu(option):
 tap('More options');tap(option)
def clear_filter():
 tap('Time filter · ',contains=True);tap('Any date')
def close_preview():tap('‹ Close')
def tap_tile(name):tap(name+' · ',contains=True)
def mark(name):
 setsearch(name);tap('Select '+name);wait('1 selected',20,True)
def review():tap('Review selected');wait('Selected 1 /',20,True)
def action(which):
 tap('Actions');tap(which)
def clean_confirm(cancel=False):
 wait('Move',20,True)
 if cancel:tap('Cancel');return
 tap('Back up and clean');wait('Cleanup report',90)
def close_report():tap('Close');wait('Scan complete.',90,True)
def safety_picker():
 wait('Use this folder',30,True);tap('WaCleanerSafe',30);tap('Use this folder',30,True);tap('ALLOW',30)
 wait('Destination:',30,True);tap('Confirm')
 wait('Cleanup report',100)
def fixture():
 assert sh('getprop','ro.kernel.qemu').strip()=='1' or sh('getprop','ro.boot.qemu').strip()=='1','Not emulator'
 assert 'package:com.whatsapp\n' not in sh('pm','list','packages') and 'package:com.whatsapp.w4b\n' not in sh('pm','list','packages'),'Refuse on actual WhatsApp install'
 shell("mkdir -p "+' '.join(repr(x) for x in [A+'/WhatsApp Images/Sent',A+'/WhatsApp Video',A+'/WhatsApp Voice Notes/2026',A+'/WhatsApp Documents/Unused/Empty',A+'/Backups',B+'/WhatsApp Documents/Unused/Empty',B+'/WhatsApp Images',SAFE,A.rsplit('/',1)[0]+'/Databases',A.rsplit('/',1)[0]+'/Backups']))
 root=pathlib.Path(tempfile.mkdtemp())
 # Media is generated locally, no private content.
 import struct,zlib
 def png(color):
  def chunk(tag,data):return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data)&0xffffffff)
  w,h=96,80;data=b''.join(b'\0'+bytes(color)*w for _ in range(h))
  return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack(">IIBBBBB",w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(data))+chunk(b'IEND',b'')
 same=png((15,150,65));(root/'same.png').write_bytes(same);(root/'sent.png').write_bytes(png((200,60,140)))
 for name in ['old-duplicate.png','new-duplicate.png','pinned-duplicate.png']:push(root/'same.png',A+'/WhatsApp Images/'+name)
 push(root/'same.png',B+'/WhatsApp Images/business-duplicate.png');push(root/'sent.png',A+'/WhatsApp Images/Sent/sent-photo.png')
 for target,date in [(A+'/WhatsApp Images/old-duplicate.png','202001010101'),(A+'/WhatsApp Images/new-duplicate.png','202101010101'),(A+'/WhatsApp Images/pinned-duplicate.png','202201010101'),(B+'/WhatsApp Images/business-duplicate.png','202301010101')]:
  shell('touch -t '+date+' '+repr(target))
 (root/'sample.txt').write_text('SYNTHETIC receipt text only\n');push(root/'sample.txt',A+'/WhatsApp Documents/sample.txt')
 (root/'business.txt').write_text('BUSINESS SYNTHETIC media');push(root/'business.txt',B+'/WhatsApp Documents/business.txt')
 (root/'outside.txt').write_text('must never touch');push(root/'outside.txt',A+'/Backups/ignore.txt');push(root/'outside.txt',A.rsplit('/',1)[0]+'/Databases/msgstore.db.crypt14');push(root/'outside.txt',A.rsplit('/',1)[0]+'/Backups/keep.txt')
 # A tiny valid PDF with one actual drawing page.
 stream=b"0 0 0 rg\n10 10 40 40 re f\n"
 objs=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 120 120] /Contents 4 0 R /Resources << >> >>",b"<< /Length "+str(len(stream)).encode()+b" >>\nstream\n"+stream+b"endstream"]
 pdf=bytearray(b"%PDF-1.4\n");offset=[]
 for i,o in enumerate(objs,1):offset.append(len(pdf));pdf+=f"{i} 0 obj\n".encode()+o+b"\nendobj\n"
 start=len(pdf);pdf+=b"xref\n0 5\n0000000000 65535 f \n"+b"".join(f"{p:010d} 00000 n \n".encode() for p in offset)+b"trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n"+str(start).encode()+b"\n%%EOF\n"
 (root/'sample.pdf').write_bytes(pdf);push(root/'sample.pdf',A+'/WhatsApp Documents/sample.pdf')
 subprocess.run(['ffmpeg','-loglevel','error','-y','-f','lavfi','-i','color=c=green:s=160x120:r=12:d=18','-c:v','libx264','-pix_fmt','yuv420p','-movflags','+faststart',str(root/'sample.mp4')],check=True)
 subprocess.run(['ffmpeg','-loglevel','error','-y','-f','lavfi','-i','sine=frequency=800:duration=18','-c:a','libopus',str(root/'voice.ogg')],check=True)
 push(root/'sample.mp4',A+'/WhatsApp Video/sample.mp4');push(root/'voice.ogg',A+'/WhatsApp Voice Notes/2026/voice.ogg')
 return root,same
def main():
 root,same=fixture();launch();wait('Grant a media folder once',60,True)
 # Cancellation must not scan or acquire grant.
 tap('Add account');tap('WhatsApp · Android/media/com.whatsapp/WhatsApp/Media');wait('Use this folder',30,True)
 # Some Android picker versions go up a breadcrumb on Back instead of closing.
 for _ in range(10):
  if any(n.get('text')=='WhatsApp storage cleaner' for n in tree().iter('node')):break
  sh('input','keyevent','4');time.sleep(.5)
 wait('WhatsApp storage cleaner')
 add_account();add_account(True);wait('2 granted media folders',20,True)
 if phase=='auto':
  wait('10 files found',20,True)
  sh('am','force-stop',PKG);launch();wait('Scan complete.',60,True);wait('10 files found',20,True)
  tap('Images');wait('5 visible',20,True);tap('Sent');wait('1 visible',20,True);wait('sent-photo.png · ',20,True)
  tap('Received');wait('4 visible',20,True);tap('All');wait('5 visible',20,True)
  tap('Time filter · Any date');tap('Today');wait('1 visible',20,True)
  tap('Time filter · Today');tap('Older than 30 days');wait('4 visible',20,True);clear_filter();wait('5 visible',20,True)
  tap('Size filter · Any size');tap('50 MB and above');wait('0 visible',20,True);tap('Size filter · 50 MB and above');tap('Any size');wait('5 visible',20,True)
  tap('Sort ▾');tap('Oldest');wait('Oldest',20,True)
  marks=[n for n in tree().iter('node') if n.get('content-desc','').startswith('Select ')]
  assert len(marks)>=3 and len(set(pos(n)[0] for n in marks[:3]))==3,'Expected three-column gallery'
  tap('Duplicates');wait('4 visible',60,True);wait('4 exact copies',20,True);wait('Retained duplicate old-duplicate.png',20,True)
  tap('Select visible');wait('3 selected',20,True);tap('Clear selection');tap('Done')
  tap('Back to categories');tap('Documents');wait('3 visible',20,True);wait('sample.pdf · ',20,True)
  tap('Back to categories');tap('Account ▾');tap('WhatsApp Business',contains=True);wait('2 files found',20,True);tap('Account ▾');tap('All accounts',contains=True);wait('10 files found',20,True)
  assert_exists(A+'/Backups/ignore.txt');assert_exists(A.rsplit('/',1)[0]+'/Databases/msgstore.db.crypt14')
  print('PASS_AUTO: real launch-rescan persistence, two exact roots, category counts, account/time/size filters, 3-column grid, verified duplicates and oldest retention, chat boundaries',flush=True);return
 scan()
 if phase in ('scope','clean'):
  setsearch('pinned-duplicate.png');tap_tile('pinned-duplicate.png');wait('Photo preview',30,True);tap('Zoom +');wait('1.3x zoom',20,True);tap('Protect · never delete');wait('Protected · unpin',20,True);close_preview()
  clearsearch();tap('Smart picks ▾');tap('Exact duplicates · keep oldest');wait('2 selected',60,True);review()
  first=wait('Selected 1 / 2').get('text');current=tree()
  assert any(x in ET.tostring(current,encoding='unicode') for x in ['new-duplicate.png','business-duplicate.png'])
  tap('Next ›');wait('Selected 2 / 2')
  assert 'pinned-duplicate.png' not in ET.tostring(tree(),encoding='unicode') and 'old-duplicate.png' not in ET.tostring(tree(),encoding='unicode')
  if phase=='scope':
   close_preview();tap('Clear selection');tap('Drag select: off');wait('Drag select: on');# actual drag between visible checkmarks
   nodes=[n for n in tree().iter('node') if n.get('content-desc','').startswith('Select ') and n.get('bounds') and n.get('content-desc')!='Select visible']
   assert len(nodes)>=2
   p,q=pos(nodes[0]),pos(nodes[1]);sh('input','swipe',str(p[0]),str(p[1]),str(q[0]),str(q[1]),'600');wait('2 selected',20,True)
   tap('Drag select: on');tap('Clear selection')
   assert_exists(A+'/WhatsApp Images/old-duplicate.png');assert_exists(A+'/WhatsApp Images/pinned-duplicate.png')
   print('PASS_SCOPE: actual account grants, distinct roots, protected duplicate skipping, selected-only review and drag selection')
   return
  action('Move to temporary trash · reversible');clean_confirm()
  assert_missing(A+'/WhatsApp Images/new-duplicate.png');assert_missing(B+'/WhatsApp Images/business-duplicate.png')
  assert_exists(A+'/WhatsApp Images/old-duplicate.png');assert_exists(A+'/WhatsApp Images/pinned-duplicate.png')
  assert_exists(A+'/Backups/ignore.txt');assert_exists(A.rsplit('/',1)[0]+'/Databases/msgstore.db.crypt14')
  close_report();menu('Trash / report');tap('Temporary trash / restore');tap('new-duplicate.png',contains=True);tap('business-duplicate.png',contains=True);tap('Restore selected');wait('Cleanup report',60)
  assert cat(A+'/WhatsApp Images/new-duplicate.png')==same;assert cat(B+'/WhatsApp Images/business-duplicate.png')==same
  close_report();scan();mark('sample.txt');review();action('Move to temporary trash · reversible');clean_confirm(True);assert_exists(A+'/WhatsApp Documents/sample.txt')
  print('PASS_CLEAN: exact duplicate removal with backup, pinned/oldest/backup/chat boundaries, exact undo and cancellation')
 elif phase=='preview':
  for name,expect in [('sent-photo.png','Photo preview'),('sample.mp4','Video ready'),('voice.ogg','Audio ready'),('sample.pdf','PDF page 1 / 1'),('sample.txt','SYNTHETIC receipt text only')]:
   setsearch(name);tap_tile(name);wait(expect,40,True)
   if name.endswith('.mp4'):tap('Play');wait('Playing video',20,True)
   if name.endswith('.ogg'):tap('Play');wait('Playing',20,True)
   close_preview()
  print('PASS_PREVIEW: native local photo, playable video/audio, PDF and text previews')
 elif phase=='transfer':
  mark('sample.txt');review();action('Create ZIP backup · keep originals');safety_picker()
  assert_exists(A+'/WhatsApp Documents/sample.txt')
  path=shell("ls "+repr(SAFE)+"/WhatsApp-media-*.zip").strip().splitlines()[0]
  local=root/'backup.zip';adb('pull',path,str(local))
  with zipfile.ZipFile(local) as z:
   assert z.testzip() is None
   assert len(z.namelist())==1 and z.read(z.namelist()[0])==b'SYNTHETIC receipt text only\n'
  close_report();scan();mark('sample.txt');review();action('Copy to safe folder');safety_picker();assert cat(SAFE+'/sample.txt')==b'SYNTHETIC receipt text only\n';assert_exists(A+'/WhatsApp Documents/sample.txt')
  close_report();scan();mark('sample.txt');review();action('Copy to safe folder');safety_picker();assert cat(SAFE+'/sample.txt')==b'SYNTHETIC receipt text only\n';assert_exists(A+'/WhatsApp Documents/sample.txt')
  close_report();scan();mark('business.txt');review();action('Move to safe folder · reversible');safety_picker();assert_missing(B+'/WhatsApp Documents/business.txt');assert cat(SAFE+'/business.txt')==b'BUSINESS SYNTHETIC media'
  print('PASS_TRANSFER: actual verified native ZIP, copy, no overwrite, safe move')
 elif phase=='permissions':
  result=sh('am','instrument','-w','-r','za.co.tebza.toolbox.wacleanertest/za.co.tebza.toolbox.WaCleanerInstrumentation')
  print(result,flush=True)
  assert 'PASS actual SAF read-only denial' in result and 'INSTRUMENTATION_CODE: -1' in result and 'FAIL:' not in result
  print('PASS_PERMISSIONS: native grant read-only/partial/stale and exact undo')
 else:raise AssertionError('Unknown phase')
try:main()
finally:
 try:(runtime/'wa-ui.xml').write_bytes(ET.tostring(tree()))
 except Exception:pass
 (runtime/'wa-logcat.txt').write_bytes(adb('logcat','-d','-s','AndroidRuntime:E',check=False))
