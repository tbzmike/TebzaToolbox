import subprocess,time,re,xml.etree.ElementTree as ET
def adb(*args):return subprocess.check_output(['adb',*args],text=True,stderr=subprocess.STDOUT)
def ui():
 try:
  adb('shell','uiautomator','dump','/sdcard/toolbox-test.xml')
  return ET.fromstring(adb('shell','cat','/sdcard/toolbox-test.xml'))
 except Exception:return None
def find(predicate):
 root=None
 for _ in range(18):
  root=ui()
  if root is not None:
   for node in root.iter('node'):
    if predicate(node):return node
  time.sleep(.6)
 raise AssertionError('Target UI not found: '+str(root is not None and ET.tostring(root)[:2500]))
def tap(node):
 a=list(map(int,re.findall(r'\d+',node.get('bounds'))));assert len(a)==4
 adb('shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2))
def permission(suffix):return find(lambda n:n.get('resource-id','').endswith(suffix))
def text(value):return find(lambda n:value.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower())
pkg='za.co.tebza.toolbox'
adb('shell','am','start','-W','-n',pkg+'/.Main','-a','android.intent.action.VIEW','-d','tebzatools://open/camera_scanner')
tap(permission('permission_deny_button'));text('Camera access denied');tap(text('Start camera'));tap(permission('permission_allow_foreground_only_button'))
text('Camera active');print('PASS exact signed document scanner denies/remains safe, grant immediately opens camera')
adb('shell','input','keyevent','KEYCODE_HOME');time.sleep(1)
adb('shell','am','start','-W','-n',pkg+'/.Main','-a','android.intent.action.VIEW','-d','tebzatools://open/camera_scanner')
text('Camera active');print('PASS exact signed already-authorized document scanner automatically opens camera from shortcut')
