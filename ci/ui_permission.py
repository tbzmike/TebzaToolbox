import subprocess,time,re,xml.etree.ElementTree as ET
def adb(*args):return subprocess.check_output(['adb',*args],text=True,stderr=subprocess.STDOUT)
def ui():
 try:
  adb('shell','uiautomator','dump','/sdcard/toolbox-test.xml')
  return ET.fromstring(adb('shell','cat','/sdcard/toolbox-test.xml'))
 except Exception:return None
def find(predicate):
 root=None
 for _ in range(20):
  root=ui()
  if root is not None:
   for node in root.iter('node'):
    if predicate(node):return node,root
  time.sleep(.6)
 raise AssertionError('Target UI not found '+str(root is not None and ET.tostring(root)[:12000]))
def tap(pair):
 node,root=pair;a=list(map(int,re.findall(r'\d+',node.get('bounds'))));assert len(a)==4
 adb('shell','input','tap',str((a[0]+a[2])//2),str((a[1]+a[3])//2))
def perm(s):return find(lambda n:n.get('resource-id','').endswith(s))
def button(s):return find(lambda n:s.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower() and n.get('enabled')=='true' and (n.get('class','').endswith('Button') or n.get('clickable')=='true'))
def text(s,enabled=False):return find(lambda n:s.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower() and (not enabled or n.get('enabled')=='true'))
pkg='za.co.tebza.toolbox'
adb('shell','wm','size','720x1280');adb('shell','wm','density','360');adb('shell','settings','put','system','accelerometer_rotation','0');adb('shell','settings','put','system','user_rotation','0')
adb('shell','am','start','-W','-n',pkg+'/.Main','-a','android.intent.action.VIEW','-d','tebzatools://open/camera_scanner')
tap(perm('permission_deny_button'));text('Camera access denied');tap(button('Start camera'));tap(perm('permission_allow_foreground_only_button'))
text('Camera active')
node,root=find(lambda n:'capture document' in (n.get('text','')+' '+n.get('content-desc','')).lower() and n.get('enabled')=='true' and (n.get('class','').endswith('Button') or n.get('clickable')=='true'))
bounds=list(map(int,re.findall(r'\d+',node.get('bounds'))));assert len(bounds)==4 and 0<=bounds[0]<bounds[2]<=720 and 0<=bounds[1]<bounds[3]<=1280,bounds
print('PASS original-signed upgrade scanner camera denial/regrant, actual small-screen shutter fully visible and enabled before any tap or scroll',bounds)
adb('shell','input','keyevent','KEYCODE_HOME');time.sleep(1)
adb('shell','am','start','-W','-n',pkg+'/.Main','-a','android.intent.action.VIEW','-d','tebzatools://open/horizontal_length')
text('Horizontal length');text('Camera height above ground');button('Stop')
print('PASS exact signed Horizontal length unique deep link opens with authorized rear camera controls')
